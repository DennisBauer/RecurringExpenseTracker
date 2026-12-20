package de.dbauer.expensetracker.shared.model.backup

import de.dbauer.expensetracker.shared.getAppVersion
import de.dbauer.expensetracker.shared.getDefaultCurrencyCode
import de.dbauer.expensetracker.shared.ioDispatcher
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDao
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.getSystemCurrencyCode
import de.dbauer.expensetracker.shared.ui.UpcomingHorizon
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

sealed interface BackupCreation {
    class Success(val bytes: ByteArray) : BackupCreation

    /** Encryption is enabled, but the saved password can't be read. It has to be set again. */
    data object PasswordUnavailable : BackupCreation
}

sealed interface BackupInspection {
    data class Ready(val backup: RestorableBackup) : BackupInspection

    data object PasswordRequired : BackupInspection

    data object WrongPassword : BackupInspection

    data object TooNew : BackupInspection

    data object Invalid : BackupInspection

    /** A backup in the old format, which can only be restored on Android. */
    data object LegacyNotSupported : BackupInspection
}

/** A backup that was read and validated completely. Nothing has been changed yet. */
class RestorableBackup internal constructor(
    internal val content: BackupContent,
) {
    /** Null if unknown or too far away to be shown as a date, which would crash. */
    val createdAt: Instant? =
        content.createdAt?.takeIf {
            it > Instant.DISTANT_PAST && it < Instant.DISTANT_FUTURE
        }
    val expenseCount: Int = content.expenses.size

    /** Backups in the old format only contain expenses and tags. */
    val includesSettings: Boolean = content.settings != BackupSettings()
}

enum class RestoreResult {
    Success,

    /** Expenses and tags were restored, but not all settings. */
    SettingsFailed,
}

/**
 * Creates and restores backups. Independent of the UI and of where the files are stored, so it can
 * also be used from the background.
 */
interface IBackupService {
    /** Emits after data was restored, even if the screen that started it is gone. */
    val restored: Flow<Unit>

    fun createFileName(): String

    /** False if encryption is enabled, but the saved password can't be read. */
    suspend fun canCreate(): Boolean

    suspend fun create(): BackupCreation

    /** Reads a backup without changing anything. Without a [password] the saved one is tried. */
    suspend fun inspect(
        bytes: ByteArray,
        password: String? = null,
    ): BackupInspection

    /**
     * Replaces all expenses, tags and settings. If replacing the expenses fails, an exception is
     * thrown and nothing has changed.
     */
    suspend fun restore(backup: RestorableBackup): RestoreResult
}

class BackupService(
    private val recurringExpenseDao: RecurringExpenseDao,
    private val userPreferencesRepository: IUserPreferencesRepository,
    private val passwordStore: BackupPasswordStore,
    private val legacyBackupReader: LegacyBackupReader?,
) : IBackupService {
    private val _restored = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val restored: Flow<Unit> = _restored.asSharedFlow()

    override fun createFileName(): String {
        val today =
            Clock.System
                .now()
                .toLocalDateTime(TimeZone.currentSystemDefault())
                .date
        return "$FILE_NAME_PREFIX-$today.json"
    }

    override suspend fun canCreate(): Boolean =
        !passwordStore.isEncryptionEnabled.first() || passwordStore.getPassword() != null

    override suspend fun create(): BackupCreation =
        withContext(ioDispatcher) {
            val password = passwordStore.getPassword()
            val encrypt = passwordStore.isEncryptionEnabled.first()
            if (encrypt && password == null) return@withContext BackupCreation.PasswordUnavailable

            val snapshot = recurringExpenseDao.getBackupSnapshot()
            val content =
                BackupContent(
                    createdAt = Clock.System.now(),
                    appVersion = getAppVersion(),
                    expenses =
                        snapshot.toBackupExpenses(
                            userPreferencesRepository.defaultCurrency.get().getDefaultCurrencyCode(),
                        ),
                    tags = snapshot.toBackupTags(),
                    settings = readSettings(),
                )
            BackupCreation.Success(
                BackupCodec.encode(content, password.takeIf { encrypt }).encodeToByteArray(),
            )
        }

    override suspend fun inspect(
        bytes: ByteArray,
        password: String?,
    ): BackupInspection =
        withContext(ioDispatcher) {
            if (bytes.isLegacyBackup()) return@withContext inspectLegacyBackup(bytes)

            val text = bytes.decodeToString().removePrefix(BYTE_ORDER_MARK)
            val decoded =
                if (password != null) {
                    BackupCodec.decode(text, password)
                } else {
                    when (val result = BackupCodec.decode(text, passwordStore.getPassword())) {
                        DecodedBackup.WrongPassword -> DecodedBackup.PasswordRequired
                        else -> result
                    }
                }
            when (decoded) {
                is DecodedBackup.Content -> validate(decoded.content)
                DecodedBackup.PasswordRequired -> BackupInspection.PasswordRequired
                DecodedBackup.WrongPassword -> BackupInspection.WrongPassword
                DecodedBackup.TooNew -> BackupInspection.TooNew
                DecodedBackup.Invalid -> BackupInspection.Invalid
            }
        }

    override suspend fun restore(backup: RestorableBackup): RestoreResult =
        // Leaving the screen must not stop between the expenses and the settings.
        withContext(ioDispatcher + NonCancellable) {
            val content = backup.content
            val now = Clock.System.now().toEpochMilliseconds()
            val defaultCurrency =
                content.settings.validDefaultCurrency()
                    ?: userPreferencesRepository.defaultCurrency.get().first()
            val defaultCurrencyCode = defaultCurrency.ifBlank { getSystemCurrencyCode() }
            recurringExpenseDao.replaceAll(
                tags = content.toTagsToRestore(now),
                expenses = content.toExpensesToRestore(now),
            )
            val result =
                try {
                    writeSettings(content.settings)
                    // Only now the default currency is certain. Before, amounts could end up in another
                    // currency if saving it fails.
                    recurringExpenseDao.followDefaultCurrency(defaultCurrencyCode)
                    RestoreResult.Success
                } catch (_: Exception) {
                    RestoreResult.SettingsFailed
                }
            _restored.tryEmit(Unit)
            result
        }

    private suspend fun inspectLegacyBackup(bytes: ByteArray): BackupInspection {
        val reader = legacyBackupReader ?: return BackupInspection.LegacyNotSupported
        return when (val result = reader.read(bytes)) {
            is LegacyBackup.Content -> validate(result.content)
            LegacyBackup.TooNew -> BackupInspection.TooNew
            LegacyBackup.Invalid -> BackupInspection.Invalid
        }
    }

    private fun validate(content: BackupContent): BackupInspection =
        if (content.isValid()) BackupInspection.Ready(RestorableBackup(content)) else BackupInspection.Invalid

    private suspend fun readSettings(): BackupSettings =
        with(userPreferencesRepository) {
            BackupSettings(
                themeMode = themeModeToName(themeMode.get().first()),
                defaultTab = defaultTabToName(defaultTab.get().first()),
                gridMode = gridMode.get().first(),
                defaultCurrency = defaultCurrency.get().first(),
                showConvertedCurrency = showConvertedCurrency.get().first(),
                upcomingHorizonMonths = upcomingPaymentHorizonMonths.get().first(),
                notificationsEnabled = upcomingPaymentNotification.get().first(),
                notificationTimeMinutes = upcomingPaymentNotificationTime.get().first(),
                notificationDaysAdvance = upcomingPaymentNotificationDaysAdvance.get().first(),
                widgetBackgroundTransparent = widgetBackgroundTransparent.get().first(),
            )
        }

    /** Skips missing and unknown values, which keeps the current setting. */
    private suspend fun writeSettings(settings: BackupSettings) {
        with(userPreferencesRepository) {
            themeModeFromName(settings.themeMode)?.let { themeMode.save(it) }
            defaultTabFromName(settings.defaultTab)?.let { defaultTab.save(it) }
            settings.gridMode?.let { gridMode.save(it) }
            settings.validDefaultCurrency()?.let { defaultCurrency.save(it) }
            settings.showConvertedCurrency?.let { showConvertedCurrency.save(it) }
            settings.upcomingHorizonMonths
                ?.takeIf { months -> UpcomingHorizon.entries.any { it.months == months } }
                ?.let { upcomingPaymentHorizonMonths.save(it) }
            settings.notificationTimeMinutes
                ?.takeIf { it in 0 until MINUTES_PER_DAY }
                ?.let { upcomingPaymentNotificationTime.save(it) }
            settings.notificationDaysAdvance
                ?.takeIf { it in 0..MAX_DAYS_ADVANCE }
                ?.let { upcomingPaymentNotificationDaysAdvance.save(it) }
            settings.notificationsEnabled?.let { upcomingPaymentNotification.save(it) }
            settings.widgetBackgroundTransparent?.let { widgetBackgroundTransparent.save(it) }
        }
    }

    private fun BackupSettings.validDefaultCurrency(): String? =
        defaultCurrency?.takeIf { it.isEmpty() || it.matches(currencyCodePattern) }

    private companion object {
        const val FILE_NAME_PREFIX = "recurring-expenses"
        const val BYTE_ORDER_MARK = "\uFEFF"
        const val MINUTES_PER_DAY = 24 * 60
        const val MAX_DAYS_ADVANCE = 99
        val currencyCodePattern = Regex("[A-Za-z0-9]{2,10}")
    }
}
