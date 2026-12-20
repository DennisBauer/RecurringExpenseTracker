package de.dbauer.expensetracker.shared.model.backup

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDao
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDatabase
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import eu.anifantakis.lib.ksafe.KSafe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class BackupServiceTest {
    private class FakePasswordStore : BackupPasswordStore {
        override val isEncryptionEnabled = MutableStateFlow(false)
        var savedPassword: String? = null

        override suspend fun getPassword(): String? = savedPassword

        override suspend fun setPassword(password: String) {
            savedPassword = password
            isEncryptionEnabled.value = true
        }

        override suspend fun removePassword() {
            savedPassword = null
            isEncryptionEnabled.value = false
        }
    }

    private class Device(
        defaultCurrency: String = "EUR",
        preferences: IUserPreferencesRepository? = null,
    ) {
        private val dbFile = File.createTempFile("backup-test", ".db").apply { delete() }
        private val database =
            RecurringExpenseDatabase.getRecurringExpenseDatabase(
                Room
                    .databaseBuilder<RecurringExpenseDatabase>(name = dbFile.absolutePath)
                    .setDriver(BundledSQLiteDriver()),
            )
        val preferences = preferences ?: FakeUserPreferencesRepository()
        val passwordStore = FakePasswordStore()
        val dao: RecurringExpenseDao = database.recurringExpenseDao()
        val service = BackupService(dao, this.preferences, passwordStore, legacyBackupReader = null)
        private val initialCurrency = defaultCurrency

        suspend fun init() = apply { preferences.defaultCurrency.save(initialCurrency) }

        suspend fun restore(text: String) = restore(text.encodeToByteArray())

        suspend fun restore(bytes: ByteArray) =
            service.restore(assertIs<BackupInspection.Ready>(service.inspect(bytes)).backup)

        suspend fun backup() = assertIs<BackupCreation.Success>(service.create()).bytes

        suspend fun backupContent() =
            assertIs<DecodedBackup.Content>(BackupCodec.decode(backup().decodeToString(), null)).content

        fun close() {
            database.close()
            listOf("", "-wal", "-shm").forEach { File(dbFile.path + it).delete() }
        }
    }

    private val devices = mutableListOf<Device>()

    private suspend fun device(
        defaultCurrency: String = "EUR",
        preferences: IUserPreferencesRepository? = null,
    ) = Device(defaultCurrency, preferences).init().also { devices += it }

    @AfterTest
    fun tearDown() = devices.forEach { it.close() }

    private val sampleContent: BackupContent
        get() =
            kotlinx.coroutines.runBlocking {
                (BackupCodec.decode(BackupSamples.V1_PLAIN, null) as DecodedBackup.Content).content
            }

    @Test
    fun restoredDataIsPartOfTheNextBackupUnchanged() =
        runTest {
            val device = device()
            assertEquals(RestoreResult.Success, device.restore(BackupSamples.V1_PLAIN))

            val exported = device.backupContent()
            assertEquals(sampleContent.expenses, exported.expenses)
            assertEquals(sampleContent.tags, exported.tags)
            assertEquals(sampleContent.settings, exported.settings)

            // And once more on another device.
            val other = device()
            other.restore(device.backup())
            assertEquals(exported.copy(createdAt = null), other.backupContent().copy(createdAt = null))
        }

    @Test
    fun restoreReplacesExistingData() =
        runTest {
            val device = device()
            device.restore(BackupSamples.V1_PLAIN)
            device.restore(BackupSamples.V1_PLAIN)
            val snapshot = device.dao.getBackupSnapshot()
            assertEquals(listOf("Miete 🏠", "Gym"), snapshot.expenses.map { it.expense.name })
            assertEquals(1, snapshot.tags.size)
            assertEquals(2, snapshot.payments.size)
            assertEquals(2, snapshot.expenses.sumOf { it.reminders.size })
        }

    @Test
    fun amountsKeepTheirCurrencyAcrossDifferentDefaults() =
        runTest {
            val content =
                sampleContent.copy(
                    settings = BackupSettings(),
                )
            val text = BackupCodec.encode(content, null)

            val euroDevice = device(defaultCurrency = "EUR")
            euroDevice.restore(text)
            assertEquals(
                listOf("", "USD"),
                euroDevice.dao
                    .getBackupSnapshot()
                    .expenses
                    .map { it.expense.currencyCode },
            )
            assertEquals(listOf("EUR", "USD"), euroDevice.backupContent().expenses.map { it.currency })

            val dollarDevice = device(defaultCurrency = "USD")
            dollarDevice.restore(text)
            assertEquals(
                listOf("EUR", ""),
                dollarDevice.dao
                    .getBackupSnapshot()
                    .expenses
                    .map { it.expense.currencyCode },
            )
            assertEquals(listOf("EUR", "USD"), dollarDevice.backupContent().expenses.map { it.currency })
        }

    @Test
    fun unknownOrInvalidSettingsKeepTheCurrentOnes() =
        runTest {
            val device = device()
            device.preferences.themeMode.save(2)
            device.preferences.upcomingPaymentNotificationTime.save(100)
            val settings =
                BackupSettings(
                    themeMode = "neon",
                    defaultTab = "statistics",
                    defaultCurrency = "not a currency",
                    upcomingHorizonMonths = 7,
                    notificationTimeMinutes = 5000,
                    notificationDaysAdvance = -1,
                    gridMode = true,
                )
            device.restore(BackupCodec.encode(sampleContent.copy(settings = settings), null))
            with(device.preferences) {
                assertEquals(2, themeMode.get().first())
                assertEquals("EUR", defaultCurrency.get().first())
                assertEquals(120, upcomingPaymentHorizonMonths.get().first())
                assertEquals(100, upcomingPaymentNotificationTime.get().first())
                assertEquals(3, upcomingPaymentNotificationDaysAdvance.get().first())
                assertEquals(true, gridMode.get().first())
            }
        }

    @Test
    fun biometricLockIsNeitherSavedNorChanged() =
        runTest {
            val device = device()
            device.preferences.biometricSecurity.save(false)
            assertFalse("biometric" in device.backup().decodeToString().lowercase())
            device.restore(BackupSamples.V1_PLAIN)
            assertFalse(
                device.preferences.biometricSecurity
                    .get()
                    .first(),
            )
        }

    @Test
    fun failedRestoreKeepsExistingData() =
        runTest {
            val device = device()
            device.restore(BackupSamples.V1_PLAIN)
            val before = device.dao.getBackupSnapshot()

            val expense = sampleContent.toExpensesToRestore(now = 0).first()
            // The same UUID twice violates the unique index after the old data was deleted.
            assertFails { device.dao.replaceAll(emptyList(), listOf(expense, expense)) }

            assertEquals(before, device.dao.getBackupSnapshot())
        }

    @Test
    fun failingSettingsAreReportedButExpensesAreRestored() =
        runTest {
            val fake = FakeUserPreferencesRepository()
            val device =
                device(
                    preferences =
                        object : IUserPreferencesRepository by fake {
                            override val gridMode =
                                object : IUserPreferencesRepository.IPreference<Boolean> by fake.gridMode {
                                    override suspend fun save(value: Boolean): Unit = error("disk full")
                                }
                        },
                )
            assertEquals(RestoreResult.SettingsFailed, device.restore(BackupSamples.V1_PLAIN))
            assertEquals(
                2,
                device.dao
                    .getBackupSnapshot()
                    .expenses.size,
            )
        }

    @Test
    fun failingSettingsNeverChangeTheCurrencyOfAmounts() =
        runTest {
            val fake = FakeUserPreferencesRepository()
            fake.defaultCurrency.save("USD")
            val failingGridMode =
                object : IUserPreferencesRepository.IPreference<Boolean> by fake.gridMode {
                    override suspend fun save(value: Boolean): Unit = error("disk full")
                }
            val device =
                device(
                    defaultCurrency = "USD",
                    preferences =
                        object : IUserPreferencesRepository by fake {
                            override val gridMode = failingGridMode
                        },
                )
            assertEquals(RestoreResult.SettingsFailed, device.restore(BackupSamples.V1_PLAIN))
            assertEquals("USD", fake.defaultCurrency.get().first())
            val expenses = device.dao.getBackupSnapshot().expenses
            assertEquals(listOf("EUR", "USD"), expenses.map { it.expense.currencyCode })
        }

    @Test
    fun finishedRestoreIsAnnounced() =
        runTest {
            val device = device()
            val restored = async(start = CoroutineStart.UNDISPATCHED) { device.service.restored.first() }
            device.restore(BackupSamples.V1_PLAIN)
            restored.await()
        }

    @Test
    fun creationDateThatCannotBeShownIsIgnored() =
        runTest {
            val service = device().service

            suspend fun createdAt(date: String): Instant? {
                val text = BackupSamples.V1_PLAIN.replace("2026-12-20T10:00:00Z", date)
                return assertIs<BackupInspection.Ready>(service.inspect(text.encodeToByteArray())).backup.createdAt
            }
            assertEquals(Instant.parse("2026-12-20T10:00:00Z"), createdAt("2026-12-20T10:00:00Z"))
            assertNull(createdAt("+1000000000-01-01T00:00:00Z"))
            assertNull(createdAt("-1000000000-01-01T00:00:00Z"))
        }

    @Test
    fun savedPasswordIsUsedForCreatingAndReading() =
        runTest(timeout = 2.minutes) {
            val device = device()
            device.restore(BackupSamples.V1_PLAIN)
            device.passwordStore.setPassword("secret")
            val encrypted = device.backup()
            // With quotes, because random Base64 text can contain the name itself.
            assertFalse("\"Gym\"" in encrypted.decodeToString())
            assertIs<BackupInspection.Ready>(device.service.inspect(encrypted))

            val other = device()
            assertEquals(BackupInspection.PasswordRequired, other.service.inspect(encrypted))
            assertEquals(BackupInspection.WrongPassword, other.service.inspect(encrypted, "wrong"))
            val ready = assertIs<BackupInspection.Ready>(other.service.inspect(encrypted, "secret"))
            assertEquals(2, ready.backup.expenseCount)

            other.passwordStore.setPassword("different")
            assertEquals(BackupInspection.PasswordRequired, other.service.inspect(encrypted))
        }

    @Test
    fun unreadablePasswordNeverLeadsToAnUnencryptedBackup() =
        runTest {
            val device = device()
            device.passwordStore.setPassword("secret")
            device.passwordStore.savedPassword = null
            assertFalse(device.service.canCreate())
            assertEquals(BackupCreation.PasswordUnavailable, device.service.create())
        }

    @Test
    fun wrongFilesAreRejected() =
        runTest {
            val service = device().service
            assertEquals(BackupInspection.Invalid, service.inspect(ByteArray(0)))
            assertEquals(BackupInspection.Invalid, service.inspect(ByteArray(100) { it.toByte() }))
            assertEquals(
                BackupInspection.LegacyNotSupported,
                service.inspect(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0)),
            )
            assertIs<BackupInspection.Ready>(
                service.inspect(("\uFEFF" + BackupSamples.V1_PLAIN.trim()).encodeToByteArray()),
            )
        }

    @Test
    fun fileNameContainsTheDate() =
        runTest {
            val fileName = device().service.createFileName()
            assertTrue(fileName.matches(Regex("recurring-expenses-\\d{4}-\\d{2}-\\d{2}\\.json")))
        }

    @Test
    fun kSafeStoreKeepsPasswordEncrypted() =
        runTest {
            val directory = File.createTempFile("ksafe-password", "").apply { delete() }
            directory.mkdirs()
            try {
                val store = KSafeBackupPasswordStore(KSafe(fileName = "password_test", baseDir = directory))
                val enabled: Flow<Boolean> = store.isEncryptionEnabled
                assertFalse(enabled.first())
                assertNull(store.getPassword())

                store.setPassword("Pässwörd-🔑")
                assertTrue(enabled.first { it })
                assertEquals("Pässwörd-🔑", store.getPassword())
                directory.walk().filter { it.isFile }.forEach {
                    assertFalse("Pässwörd" in it.readText(), "Plain password in ${it.name}")
                }

                store.removePassword()
                assertFalse(enabled.first { !it })
                assertNull(store.getPassword())
            } finally {
                directory.deleteRecursively()
            }
        }
}
