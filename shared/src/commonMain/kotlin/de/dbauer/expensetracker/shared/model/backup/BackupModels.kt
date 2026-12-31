package de.dbauer.expensetracker.shared.model.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlin.time.Instant

/** Far more than any backup needs. Avoids loading a video picked by accident into memory. */
internal const val MAX_BACKUP_SIZE = 50 * 1024 * 1024

/*
 * The backup file format. Files written today have to stay readable by every future version:
 *
 * - Adding an optional field (one with a default value) does not change the format version. Older
 *   apps ignore fields they don't know, newer apps use the default when it is missing.
 * - Renaming, removing or reinterpreting a field does. Raise BackupCodec.FORMAT_VERSION and add a
 *   step to BackupCodec.migrations that converts the previous version. Never remove a step.
 * - Enums are stored as fixed names (see BackupMapper), not as ordinals or Kotlin identifiers.
 * - These classes are separate from the database entities on purpose, so that changing the
 *   database does not silently change the file format.
 */

/** The outer, always readable part of a backup file. */
@Serializable
internal data class BackupFile(
    val format: String,
    val formatVersion: Int,
    val encryption: BackupEncryption? = null,
    /** A [BackupContent] object, or the Base64 encoded ciphertext of one if [encryption] is set. */
    val content: JsonElement,
)

@Serializable
internal data class BackupEncryption(
    val cipher: String,
    val kdf: String,
    val iterations: Int,
    val salt: String,
    val nonce: String,
)

@Serializable
data class BackupContent(
    val createdAt: Instant? = null,
    val appVersion: String? = null,
    val expenses: List<BackupExpense>,
    val tags: List<BackupTag> = emptyList(),
    val settings: BackupSettings = BackupSettings(),
    /** Only in the file used for syncing. Older apps and manual restores ignore it. */
    val sync: BackupSyncInfo? = null,
)

/** What syncing needs besides the data itself. */
@Serializable
data class BackupSyncInfo(
    /** Raised when sync changes in a way that older versions would damage. */
    val syncVersion: Int = 1,
    val deletions: List<BackupDeletion> = emptyList(),
)

@Serializable
data class BackupDeletion(
    /** One of the values of DeletionKind. */
    val kind: String,
    val key: String,
    val deletedAt: Instant,
)

@Serializable
data class BackupPaymentMark(
    val date: Instant,
    val markedAt: Instant,
)

@Serializable
data class BackupExpense(
    val uuid: String,
    val modifiedAt: Instant? = null,
    val name: String,
    val description: String = "",
    /** The first price. It applies until the first of the [priceChanges]. */
    val price: Float,
    val priceChanges: List<BackupPriceChange> = emptyList(),
    /** Always the actual currency, also for expenses using the default currency of the device. */
    val currency: String,
    val every: Int = 1,
    val recurrence: String,
    val firstPayment: Instant? = null,
    val endDate: Instant? = null,
    val archivedDate: Instant? = null,
    val notify: Boolean = true,
    val requireManualConfirmation: Boolean = false,
    val tagUuids: List<String> = emptyList(),
    val reminders: List<BackupReminder> = emptyList(),
    /** Payment dates the user marked as paid. */
    val payments: List<Instant> = emptyList(),
    /** When each of the [payments] was marked as paid. Only in the file used for syncing. */
    val paymentMarks: List<BackupPaymentMark> = emptyList(),
)

@Serializable
data class BackupPriceChange(
    /** The first day with this price, as the start of that day in UTC. */
    val startDate: Instant,
    val price: Float,
)

@Serializable
data class BackupReminder(
    val daysBefore: Int,
    val lastNotification: Instant? = null,
)

@Serializable
data class BackupTag(
    val uuid: String,
    val modifiedAt: Instant? = null,
    val title: String,
    val color: Long,
)

/**
 * User settings. A missing value leaves the current setting untouched on restore. The biometric
 * lock is left out deliberately: restoring it on a device without biometrics locks the user out.
 */
@Serializable
data class BackupSettings(
    val themeMode: String? = null,
    val defaultTab: String? = null,
    val gridMode: Boolean? = null,
    val showTagAmounts: Boolean? = null,
    /** Empty if the app follows the currency of the system. */
    val defaultCurrency: String? = null,
    val showConvertedCurrency: Boolean? = null,
    val upcomingHorizonMonths: Int? = null,
    val notificationsEnabled: Boolean? = null,
    val notificationTimeMinutes: Int? = null,
    val notificationDaysAdvance: Int? = null,
    val widgetBackgroundTransparent: Boolean? = null,
)
