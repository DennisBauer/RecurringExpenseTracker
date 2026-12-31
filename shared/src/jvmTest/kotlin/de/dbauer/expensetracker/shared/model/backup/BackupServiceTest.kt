package de.dbauer.expensetracker.shared.model.backup

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDao
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDatabase
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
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
        val dao: RecurringExpenseDao = database.recurringExpenseDao()
        val service = BackupService(dao, this.preferences, legacyBackupReader = null)
        private val initialCurrency = defaultCurrency

        suspend fun init() = apply { preferences.defaultCurrency.save(initialCurrency) }

        suspend fun restore(text: String) = restore(text.encodeToByteArray())

        suspend fun restore(bytes: ByteArray) =
            service.restore(assertIs<BackupInspection.Ready>(service.inspect(bytes)).backup)

        suspend fun backup(password: String? = null) = service.create(password)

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
    fun priceChangesAreRestored() =
        runTest {
            val changes =
                listOf(
                    BackupPriceChange(Instant.parse("2026-02-01T00:00:00Z"), 12f),
                    BackupPriceChange(Instant.parse("2027-02-01T00:00:00Z"), 13f),
                )
            val expenses = sampleContent.expenses.map { it.copy(priceChanges = changes) }
            val device = device()
            // Twice, because the second time has to replace the changes of the first one.
            repeat(2) { device.restore(BackupCodec.encode(sampleContent.copy(expenses = expenses), null)) }
            assertEquals(expenses, device.backupContent().expenses)
        }

    @Test
    fun restoredDataIsPartOfTheNextBackupUnchanged() =
        runTest {
            val device = device()
            assertEquals(RestoreResult.Success, device.restore(BackupSamples.V1_PLAIN))

            val exported = device.backupContent()
            assertEquals(sampleContent.expenses, exported.expenses)
            assertEquals(sampleContent.tags, exported.tags)
            // The sample is older than this setting.
            assertEquals(sampleContent.settings.copy(showTagAmounts = false), exported.settings)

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
    fun tagAmountsAreRestoredButKeptIfTheBackupIsOlder() =
        runTest {
            val device = device()
            device.preferences.showTagAmounts.save(true)
            val backup = device.backup()

            device.restore(BackupSamples.V1_PLAIN)
            assertTrue(
                device.preferences.showTagAmounts
                    .get()
                    .first(),
            )

            device.preferences.showTagAmounts.save(false)
            device.restore(backup)
            assertTrue(
                device.preferences.showTagAmounts
                    .get()
                    .first(),
            )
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
    fun encryptedBackupNeedsItsPassword() =
        runTest(timeout = 2.minutes) {
            val device = device()
            device.restore(BackupSamples.V1_PLAIN)
            val encrypted = device.backup("Pässwörd-🔑")
            // With quotes, because random Base64 text can contain the name itself.
            assertFalse("\"Gym\"" in encrypted.decodeToString())

            // Also on the device that created it, because the password is not saved.
            assertEquals(BackupInspection.PasswordRequired, device.service.inspect(encrypted))
            assertEquals(BackupInspection.WrongPassword, device.service.inspect(encrypted, "wrong"))
            val ready =
                assertIs<BackupInspection.Ready>(device().service.inspect(encrypted, "Pässwörd-🔑"))
            assertEquals(2, ready.backup.expenseCount)
        }

    @Test
    fun backupWithoutPasswordIsNotEncrypted() =
        runTest {
            val device = device()
            device.restore(BackupSamples.V1_PLAIN)
            val plain = device.backup()
            assertTrue("\"Gym\"" in plain.decodeToString())
            assertIs<BackupInspection.Ready>(device().service.inspect(plain))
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
}
