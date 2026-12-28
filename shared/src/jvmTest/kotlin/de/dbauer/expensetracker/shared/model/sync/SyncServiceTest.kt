package de.dbauer.expensetracker.shared.model.sync

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.DateTimeCalculator
import de.dbauer.expensetracker.shared.model.backup.BackupCodec
import de.dbauer.expensetracker.shared.model.backup.DecodedBackup
import de.dbauer.expensetracker.shared.model.database.BackupSnapshot
import de.dbauer.expensetracker.shared.model.database.ExpenseRepository
import de.dbauer.expensetracker.shared.model.database.ExpenseToRestore
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDao
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDatabase
import de.dbauer.expensetracker.shared.model.database.SafetyCopyReason
import de.dbauer.expensetracker.shared.model.database.TagEntry
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class SyncServiceTest {
    private class SharedFile {
        var bytes = ByteArray(0)
        var missing = false
        var denied = false
        var failWrite = false
        var failReference = false
        var writes = 0
    }

    private class FakeFile(private val shared: SharedFile) : SyncFile {
        override suspend fun read(): ByteArray {
            if (shared.denied) throw SyncFileException(SyncError.AccessDenied)
            if (shared.missing) throw SyncFileException(SyncError.FileMissing)
            return shared.bytes
        }

        override suspend fun write(bytes: ByteArray) {
            if (shared.failWrite) throw SyncFileException(SyncError.WriteFailed)
            shared.bytes = bytes
            shared.writes++
        }
    }

    private class FakeResolver(private val shared: SharedFile) : SyncFileResolver {
        override suspend fun toReference(file: PlatformFile): SyncFileReference {
            if (shared.failReference) throw SyncFileException(SyncError.AccessDenied)
            return SyncFileReference("shared", "sync.json")
        }

        override fun resolve(reference: String): SyncFile = FakeFile(shared)
    }

    private class MemoryConfigStore : SyncConfigStore {
        private val current = MutableStateFlow(SyncConfig())
        private var password: String? = null
        override val config = current

        override suspend fun get() = current.value

        override suspend fun set(config: SyncConfig) {
            current.value = config
        }

        override suspend fun getPassword() = password

        override suspend fun setPassword(password: String?) {
            this.password = password
        }

        override suspend fun clear() {
            current.value = SyncConfig()
            password = null
        }
    }

    /** Not an [Exception], so that nothing handles it, as if the process was gone. */
    private class AppKilled : Error()

    /** Runs [afterSnapshot] once, right after sync has read the data of the device. */
    private class HookedDao(
        private val dao: RecurringExpenseDao,
    ) : RecurringExpenseDao by dao {
        var afterSnapshot: (suspend () -> Unit)? = null
        var failReplace = false
        var dieAfterReplace = false
        var failCleanup = false

        override suspend fun replaceAll(
            tags: List<TagEntry>,
            expenses: List<ExpenseToRestore>,
        ) {
            if (failReplace) error("database or disk is full")
            dao.replaceAll(tags, expenses)
            if (dieAfterReplace) throw AppKilled()
        }

        override suspend fun deleteSafetyCopiesBeyond(
            keepChanges: Int,
            keepOthers: Int,
        ) {
            if (failCleanup) error("disk I/O error")
            dao.deleteSafetyCopiesBeyond(keepChanges, keepOthers)
        }

        override suspend fun getBackupSnapshot(): BackupSnapshot {
            val snapshot = dao.getBackupSnapshot()
            val hook = afterSnapshot
            afterSnapshot = null
            hook?.invoke()
            return snapshot
        }
    }

    private class Device(private val shared: SharedFile) {
        private val dbFile = File.createTempFile("sync-test", ".db").apply { delete() }
        private val database =
            RecurringExpenseDatabase.getRecurringExpenseDatabase(
                Room
                    .databaseBuilder<RecurringExpenseDatabase>(name = dbFile.absolutePath)
                    .setDriver(BundledSQLiteDriver()),
            )
        val dao: RecurringExpenseDao = database.recurringExpenseDao()
        val preferences = FakeUserPreferencesRepository()
        val configStore = MemoryConfigStore()
        val repository = ExpenseRepository(dao, preferences)
        val syncDao = HookedDao(dao)
        var clock: () -> Instant = { Clock.System.now() }
        var service = newService()
            private set

        private fun newService() = SyncService(syncDao, preferences, configStore, FakeResolver(shared)) { clock() }

        suspend fun restartApp() {
            service = newService()
            service.refresh()
        }

        suspend fun init() = apply { preferences.defaultCurrency.save("EUR") }

        suspend fun add(
            name: String,
            price: Float = 1f,
        ): Int {
            pause()
            repository.insert(
                RecurringExpenseData(
                    id = 0,
                    name = name,
                    description = "",
                    price = CurrencyValue(price, "EUR"),
                    monthlyPrice = CurrencyValue(price, "EUR"),
                    everyXRecurrence = 1,
                    recurrence = Recurrence.Monthly,
                    tags = emptyList(),
                    firstPayment = null,
                    notifyForExpense = true,
                ),
            )
            return dao
                .getActiveAndArchivedExpenses()
                .first { it.expense.name == name }
                .expense.id
        }

        suspend fun defaultCurrency() = preferences.defaultCurrency.get().first()

        suspend fun names() = dao.getActiveAndArchivedExpenses().map { it.expense.name.orEmpty() }.sorted()

        suspend fun expense(name: String) = dao.getActiveAndArchivedExpenses().first { it.expense.name == name }

        suspend fun shown(name: String) = repository.getRecurringExpenseById(expense(name).expense.id)!!

        suspend fun create(password: String?) = service.create(PlatformFile("/sync.json"), password)

        suspend fun enable() = service.enable(PlatformFile("/sync.json"))

        suspend fun enableAndJoin(choice: JoinChoice) {
            val asks = names().isNotEmpty()
            enable()
            // Without any data on the device there is nothing to choose.
            if (asks) {
                assertIs<SyncState.NeedsJoinChoice>(service.state.value)
                service.join(choice)
            }
        }

        fun close() {
            database.close()
            listOf("", "-wal", "-shm").forEach { File(dbFile.path + it).delete() }
        }
    }

    private val devices = mutableListOf<Device>()
    private val file = SharedFile()

    private suspend fun device() = Device(file).init().also { devices += it }

    @AfterTest
    fun tearDown() = devices.forEach { it.close() }

    private fun assertActive(device: Device) = assertIs<SyncState.Active>(device.service.state.value)

    @Test
    fun priceChangesTravelInBothDirections() =
        runTest {
            val first = PriceChange(LocalDate(2026, 2, 1), 6f)
            val second = PriceChange(LocalDate(2030, 2, 1), 7f)
            val phone = device()
            val id = phone.add("Netflix", price = 5f)
            phone.repository.updatePriceHistory(id) { it.withChange(first) }
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)
            assertEquals(PriceHistory(5f, listOf(first)), desktop.shown("Netflix").priceHistory)

            pause()
            desktop.repository.updatePriceHistory(desktop.expense("Netflix").expense.id) {
                it.withoutChange(first.startDate).withChange(second)
            }
            desktop.service.sync()
            phone.service.sync()
            assertEquals(PriceHistory(5f, listOf(second)), phone.shown("Netflix").priceHistory)

            val writes = file.writes
            phone.service.sync()
            desktop.service.sync()
            assertEquals(writes, file.writes)
        }

    @Test
    fun priceChangesInAnotherOrderAreTheSame() =
        runTest {
            val changes =
                PriceHistory(
                    1f,
                    listOf(PriceChange(LocalDate(2026, 2, 1), 6f), PriceChange(LocalDate(2027, 2, 1), 7f)),
                )
            val phone = device()
            phone.repository.updatePriceHistory(phone.add("Netflix")) { changes }
            phone.enable()
            val content =
                assertIs<DecodedBackup.Content>(BackupCodec.decode(file.bytes.decodeToString(), null)).content
            val reversed =
                content
                    .copy(expenses = content.expenses.map { it.copy(priceChanges = it.priceChanges.reversed()) })
            file.bytes = BackupCodec.encode(reversed, null).encodeToByteArray()

            val desktop = device()
            desktop.repository.updatePriceHistory(desktop.add("Netflix")) { changes }
            desktop.enableAndJoin(JoinChoice.Merge)
            assertEquals(listOf("Netflix"), desktop.names())
        }

    @Test
    fun expensesWithDifferentPriceChangesAreNotTakenForTheSame() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            val id = desktop.add("Netflix")
            desktop.repository.updatePriceHistory(id) { it.withChange(PriceChange(LocalDate(2026, 2, 1), 6f)) }
            desktop.enableAndJoin(JoinChoice.Merge)
            assertEquals(listOf("Netflix", "Netflix"), desktop.names())
        }

    @Test
    fun anEmptyFileStartsWithTheDataOfThisDevice() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            assertActive(phone)
            assertEquals(1, file.writes)

            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)
            assertActive(desktop)
            assertEquals(listOf("Netflix"), desktop.names())
        }

    @Test
    fun changesTravelBetweenDevicesInBothDirections() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)

            desktop.add("Spotify")
            desktop.service.sync()
            phone.add("Gym")
            phone.service.sync()
            desktop.service.sync()

            assertEquals(listOf("Gym", "Netflix", "Spotify"), phone.names())
            assertEquals(listOf("Gym", "Netflix", "Spotify"), desktop.names())
        }

    @Test
    fun syncingAgainChangesNothing() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)
            desktop.add("Spotify")
            desktop.service.sync()
            phone.service.sync()

            val writes = file.writes
            val before = phone.dao.getBackupSnapshot()
            repeat(3) {
                phone.service.sync()
                desktop.service.sync()
            }
            assertEquals(writes, file.writes)
            // The ids stay, so notifications and the widget are not affected.
            assertEquals(before.expenses, phone.dao.getBackupSnapshot().expenses)
        }

    @Test
    fun deletionsTravelAndStay() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.add("Spotify")
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)

            pause()
            phone.repository
                .delete(phone.repository.getRecurringExpenseById(phone.expense("Netflix").expense.id)!!)
            phone.service.sync()
            desktop.service.sync()
            assertEquals(listOf("Spotify"), desktop.names())

            // Syncing the device that deleted it does not bring it back.
            phone.service.sync()
            assertEquals(listOf("Spotify"), phone.names())
        }

    @Test
    fun aPaidMarkDoesNotOverrideAnEditOfAnotherDevice() =
        runTest {
            val phone = device()
            val id = phone.add("Netflix", price = 5f)
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)

            pause()
            val edited = phone.repository.getRecurringExpenseById(id)!!
            phone.repository.update(edited.withPrice(9f))
            pause()
            val desktopId = desktop.expense("Netflix").expense.id
            desktop.repository.markAsPaid(desktopId, 1_000)

            phone.service.sync()
            desktop.service.sync()
            phone.service.sync()

            val onDesktop = desktop.expense("Netflix")
            assertEquals(9f, onDesktop.expense.price)
            assertEquals(
                listOf(1_000L),
                desktop.dao.getPaymentRecordsForExpense(onDesktop.expense.id).map { it.paymentDate },
            )
            assertEquals(
                listOf(1_000L),
                phone.dao.getPaymentRecordsForExpense(phone.expense("Netflix").expense.id).map { it.paymentDate },
            )
        }

    @Test
    fun unmarkingAPaymentTravels() =
        runTest {
            val phone = device()
            val id = phone.add("Netflix")
            phone.repository.markAsPaid(id, 1_000)
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)
            assertEquals(1, desktop.dao.getPaymentRecords().size)

            pause()
            phone.repository.markAsUnpaid(id, 1_000)
            phone.service.sync()
            desktop.service.sync()
            assertEquals(0, desktop.dao.getPaymentRecords().size)
        }

    @Test
    fun tagsAndTheirAssignmentTravel() =
        runTest {
            val phone = device()
            phone.repository.insert(Tag("Home", 5))
            val tag = phone.dao.getTags().single()
            phone.repository.insert(
                RecurringExpenseData(
                    id = 0,
                    name = "Rent",
                    description = "",
                    price = CurrencyValue(1f, "EUR"),
                    monthlyPrice = CurrencyValue(1f, "EUR"),
                    everyXRecurrence = 1,
                    recurrence = Recurrence.Monthly,
                    tags = listOf(Tag(tag.title, tag.color, tag.id)),
                    firstPayment = null,
                    notifyForExpense = true,
                ),
            )
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)

            assertEquals(listOf("Home"), desktop.expense("Rent").tags.map { it.title })
        }

    @Test
    fun identicalExpensesOnBothDevicesAreNotDuplicatedWhenCombining() =
        runTest {
            val phone = device()
            phone.add("Netflix", price = 5f)
            phone.enable()
            val desktop = device()
            desktop.add("Netflix", price = 5f)
            desktop.add("Only on desktop")
            desktop.enableAndJoin(JoinChoice.Merge)

            assertEquals(listOf("Netflix", "Only on desktop"), desktop.names())
            phone.service.sync()
            assertEquals(listOf("Netflix", "Only on desktop"), phone.names())
        }

    @Test
    fun replacingThisDeviceUsesTheFileAndKeepsASafetyCopy() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.add("Old local")
            desktop.enableAndJoin(JoinChoice.ReplaceThisDevice)

            assertEquals(listOf("Netflix"), desktop.names())
            val copy = desktop.service.safetyCopies().single()
            assertEquals(SafetyCopyReason.JOIN to 1, copy.reason to copy.expenseCount)

            // Only here: sync is off and nobody else is affected.
            val writes = file.writes
            assertTrue(desktop.service.restoreSafetyCopy(copy.id, everywhere = false))
            assertEquals(listOf("Old local"), desktop.names())
            assertEquals(SyncState.Off, desktop.service.state.value)
            assertEquals(writes, file.writes)
            // The restore can be undone as well.
            assertEquals(
                listOf(SafetyCopyReason.RESTORE, SafetyCopyReason.JOIN),
                desktop.service.safetyCopies().map { it.reason },
            )
        }

    @Test
    fun overwritingTheFileMakesOtherDevicesFollow() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.add("Spotify")
            phone.enable()
            val desktop = device()
            desktop.add("Fresh start")
            desktop.enableAndJoin(JoinChoice.OverwriteFile)
            assertEquals(listOf("Fresh start"), desktop.names())

            phone.service.sync()
            assertEquals(listOf("Fresh start"), phone.names())
        }

    @Test
    fun removingManyExpensesAsksFirst() =
        runTest {
            val phone = device()
            val ids = (1..8).map { phone.add("Expense $it") }
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)

            pause()
            ids.take(5).forEach { phone.repository.delete(phone.repository.getRecurringExpenseById(it)!!) }
            phone.service.sync()

            desktop.service.sync()
            val state = assertIs<SyncState.NeedsConfirmation>(desktop.service.state.value)
            assertEquals(5, state.removedExpenseCount)
            assertEquals(8, desktop.names().size)

            // Nothing happens until the user decides.
            desktop.service.sync()
            desktop.service.sync(userInitiated = true)
            assertIs<SyncState.NeedsConfirmation>(desktop.service.state.value)
            assertEquals(8, desktop.names().size)
            desktop.service.confirmRemovals()
            assertActive(desktop)
            assertEquals(3, desktop.names().size)
            assertTrue(desktop.service.safetyCopies().isNotEmpty())
        }

    @Test
    fun confirmingOnlyRemovesWhatTheUserWasAskedAbout() =
        runTest {
            val phone = device()
            val ids = (1..8).map { phone.add("Expense $it") }
            phone.enable()
            val desktop = device()
            desktop.enable()

            suspend fun deleteOnPhone(ids: List<Int>) {
                pause()
                ids.forEach { phone.repository.delete(phone.repository.getRecurringExpenseById(it)!!) }
                phone.service.sync()
            }
            deleteOnPhone(ids.take(4))
            desktop.service.sync()
            assertEquals(SyncState.NeedsConfirmation(4, 8), desktop.service.state.value)

            // The prompt on the other device still shows the previous number.
            deleteOnPhone(ids.drop(4))
            desktop.service.confirmRemovals()
            assertEquals(SyncState.NeedsConfirmation(8, 8), desktop.service.state.value)
            assertEquals(8, desktop.names().size)

            desktop.service.confirmRemovals()
            assertActive(desktop)
            assertEquals(emptyList(), desktop.names())
        }

    @Test
    fun anAutomaticSyncUpdatesTheQuestionAboutRemovals() =
        runTest {
            val phone = device()
            val ids = (1..8).map { phone.add("Expense $it") }
            phone.enable()
            val desktop = device()
            desktop.enable()
            val beforeDeleting = file.bytes

            pause()
            ids.take(4).forEach { phone.repository.delete(phone.repository.getRecurringExpenseById(it)!!) }
            phone.service.sync()
            desktop.service.sync()
            assertEquals(SyncState.NeedsConfirmation(4, 8), desktop.service.state.value)

            pause()
            phone.repository.delete(phone.repository.getRecurringExpenseById(ids[4])!!)
            phone.service.sync()
            desktop.service.sync()
            assertEquals(SyncState.NeedsConfirmation(5, 8), desktop.service.state.value)
            assertEquals(8, desktop.names().size)

            // The deletions are gone from the file, so there is nothing left to ask.
            file.bytes = beforeDeleting
            desktop.service.sync()
            assertActive(desktop)
            assertEquals(8, desktop.names().size)
        }

    @Test
    fun anAutomaticSyncNoticesThatThePasswordIsNoLongerNeeded() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enable()
            assertTrue(phone.service.changePassword("secret"))
            desktop.service.sync()
            assertEquals(SyncState.NeedsPassword(wasWrong = false), desktop.service.state.value)

            // The message about a wrong password stays until another one is entered.
            desktop.service.submitPassword("nope")
            desktop.service.sync()
            assertEquals(SyncState.NeedsPassword(wasWrong = true), desktop.service.state.value)

            assertTrue(phone.service.changePassword(null))
            desktop.service.sync()
            assertFalse(assertIs<SyncState.Active>(desktop.service.state.value).isEncrypted)
        }

    @Test
    fun removedExpensesCanBeKeptOnAllDevices() =
        runTest {
            val phone = device()
            phone.repository.insert(Tag("Home", 5))
            val tag = phone.dao.getTags().single()
            val ids = (1..8).map { phone.add("Expense $it") }
            val tagged = phone.repository.getRecurringExpenseById(ids.first())!!
            phone.repository.update(tagged.copy(tags = listOf(Tag(tag.title, tag.color, tag.id))))
            phone.enable()
            val desktop = device()
            desktop.enable()

            pause()
            ids.take(5).forEach { phone.repository.delete(phone.repository.getRecurringExpenseById(it)!!) }
            phone.repository.delete(Tag(tag.title, tag.color, tag.id))
            phone.add("New on phone")
            phone.service.sync()
            desktop.service.sync()
            assertIs<SyncState.NeedsConfirmation>(desktop.service.state.value)

            desktop.service.undoRemovals()
            assertActive(desktop)
            phone.service.sync()
            assertActive(phone)
            assertEquals(9, desktop.names().size)
            assertEquals(desktop.names(), phone.names())
            assertEquals(listOf("Home"), phone.expense("Expense 1").tags.map { it.title })
        }

    @Test
    fun savingAnExpenseThatWasSyncedMeanwhileKeepsItsReminders() =
        runTest {
            val phone = device()
            val id = phone.add("Netflix")
            val original = phone.repository.getRecurringExpenseById(id)!!
            phone.repository.update(original.copy(reminders = listOf(Reminder(0, 3), Reminder(0, 7))))
            phone.enable()
            val desktop = device()
            desktop.enable()

            // The edit screen is open on the desktop while the phone changes the same expense.
            val shown = desktop.shown("Netflix")
            pause()
            val edited = phone.shown("Netflix")
            phone.repository.update(edited.copy(description = "From phone"))
            phone.service.sync()
            desktop.service.sync()
            pause()
            desktop.repository.update(shown.withPrice(9f))
            val saved = desktop.shown("Netflix")
            assertEquals("From phone", phone.shown("Netflix").description)
            assertEquals(setOf(3, 7), saved.reminders.map { it.daysBeforePayment }.toSet())
            assertEquals(2, saved.reminders.size)
        }

    @Test
    fun savingAnExpenseThatWasDeletedMeanwhileBringsItBack() =
        runTest {
            val phone = device()
            val id = phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enable()

            val shown = desktop.shown("Netflix")
            pause()
            phone.repository.delete(phone.repository.getRecurringExpenseById(id)!!)
            phone.service.sync()
            desktop.service.sync()
            assertEquals(emptyList(), desktop.names())

            desktop.repository.update(shown.withPrice(9f))
            desktop.service.sync()
            phone.service.sync()
            assertEquals(listOf("Netflix"), phone.names())
            assertEquals(9f, phone.shown("Netflix").price.value)
        }

    @Test
    fun savingATagThatWasDeletedMeanwhileBringsItBack() =
        runTest {
            val phone = device()
            phone.repository.insert(Tag("Home", 5))
            phone.enable()
            val desktop = device()
            desktop.enable()

            val shown = desktop.dao.getTags().single()
            pause()
            val deleted = phone.dao.getTags().single()
            phone.repository.delete(Tag(deleted.title, deleted.color, deleted.id))
            phone.service.sync()
            desktop.service.sync()
            assertEquals(emptyList(), desktop.dao.getTags())

            desktop.repository.update(Tag("House", shown.color, shown.id))
            desktop.service.sync()
            phone.service.sync()
            assertEquals(listOf("House"), desktop.dao.getTags().map { it.title })
            assertEquals(listOf("House"), phone.dao.getTags().map { it.title })
        }

    @Test
    fun aDismissedNotificationDoesNotUndoSyncedReminders() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            val original = phone.shown("Netflix")
            phone.repository.update(original.copy(reminders = listOf(Reminder(0, 3), Reminder(0, 5))))
            phone.enable()
            val desktop = device()
            desktop.enable()

            // Read before the sync, saved after it.
            val shown = desktop.shown("Netflix")
            pause()
            val edited = phone.shown("Netflix")
            phone.repository.update(edited.copy(reminders = listOf(Reminder(0, 5), Reminder(0, 7))))
            phone.service.sync()
            desktop.service.sync()
            val shownAt = Instant.fromEpochMilliseconds(9)
            desktop.repository.updateNotificationState(
                shown.id,
                shown.reminders.map { it.copy(lastNotificationDate = shownAt) },
            )

            assertEquals(
                mapOf(5 to shownAt, 7 to null),
                desktop.shown("Netflix").reminders.associate { it.daysBeforePayment to it.lastNotificationDate },
            )
        }

    @Test
    fun aSafetyCopyCanBeRestoredOnAllDevices() =
        runTest {
            val phone = device()
            val ids = (1..3).map { phone.add("Expense $it") }
            phone.repository.markAsPaid(ids.first(), 1_000)
            phone.enable()
            val desktop = device()
            desktop.enable()

            pause()
            ids.forEach { phone.repository.delete(phone.repository.getRecurringExpenseById(it)!!) }
            phone.add("Mistake")
            phone.service.sync()
            desktop.service.sync()
            assertEquals(listOf("Mistake"), desktop.names())

            val copy = desktop.service.safetyCopies().single()
            assertTrue(desktop.service.restoreSafetyCopy(copy.id, everywhere = true))
            assertActive(desktop)
            phone.service.sync()
            assertEquals(listOf("Expense 1", "Expense 2", "Expense 3"), desktop.names())
            assertEquals(listOf("Expense 1", "Expense 2", "Expense 3"), phone.names())
            assertEquals(listOf(1_000L), phone.dao.getPaymentRecords().map { it.paymentDate })

            // It stays that way.
            desktop.service.sync()
            assertEquals(3, desktop.names().size)
        }

    @Test
    fun aSafetyCopyCanBeRestoredOnThisDeviceOnly() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.add("Spotify")
            desktop.enableAndJoin(JoinChoice.ReplaceThisDevice)
            val copy = desktop.service.safetyCopies().single()

            desktop.syncDao.failReplace = true
            assertFalse(desktop.service.restoreSafetyCopy(copy.id, everywhere = false))
            assertActive(desktop)
            assertTrue(desktop.service.hasFile())
            assertEquals(listOf("Netflix"), desktop.names())

            desktop.syncDao.failReplace = false
            assertTrue(desktop.service.restoreSafetyCopy(copy.id, everywhere = false))
            assertEquals(SyncState.Off, desktop.service.state.value)
            assertFalse(desktop.service.hasFile())
            assertEquals(listOf("Spotify"), desktop.names())
            // Follows the default currency again, as without sync.
            assertEquals("", desktop.expense("Spotify").expense.currencyCode)
        }

    @Test
    fun aRestoreOnThisDeviceOnlyIsNotSharedIfTheAppIsKilled() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.add("Spotify")
            desktop.enableAndJoin(JoinChoice.ReplaceThisDevice)
            val copy = desktop.service.safetyCopies().single()
            val writes = file.writes

            desktop.syncDao.dieAfterReplace = true
            assertFailsWith<AppKilled> { desktop.service.restoreSafetyCopy(copy.id, everywhere = false) }
            desktop.syncDao.dieAfterReplace = false
            desktop.restartApp()
            desktop.service.sync()

            assertEquals(writes, file.writes)
            assertIs<SyncState.NeedsJoinChoice>(desktop.service.state.value)
            assertEquals(listOf("Spotify"), desktop.names())
            phone.service.sync()
            assertEquals(listOf("Netflix"), phone.names())
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aFailedCleanupOfSafetyCopiesDoesNotFailTheSyncOrTheRestore() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.add("Spotify")
            desktop.syncDao.failCleanup = true
            var changes = 0
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                desktop.service.changesApplied.collect { changes++ }
            }

            desktop.enableAndJoin(JoinChoice.ReplaceThisDevice)
            assertActive(desktop)
            assertEquals(1, changes)

            val copy = desktop.service.safetyCopies().single()
            assertTrue(desktop.service.restoreSafetyCopy(copy.id, everywhere = false))
            assertEquals(SyncState.Off, desktop.service.state.value)
            assertEquals(listOf("Spotify"), desktop.names())
            assertEquals(2, changes)
        }

    @Test
    fun markingADeletedExpenseAsPaidDoesNothing() =
        runTest {
            val phone = device()
            val id = phone.add("Netflix")
            phone.repository.delete(phone.shown("Netflix"))
            phone.repository.markAsPaid(id, 1_000)
            assertTrue(phone.dao.getPaymentRecords().isEmpty())
        }

    @Test
    fun aRestoreOnAllDevicesChangesNothingWithoutTheFile() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.add("Spotify")
            desktop.enableAndJoin(JoinChoice.ReplaceThisDevice)
            val copy = desktop.service.safetyCopies().single()

            file.missing = true
            assertFalse(desktop.service.restoreSafetyCopy(copy.id, everywhere = true))
            assertFalse(desktop.service.restoreSafetyCopy(id = 999, everywhere = false))
            file.missing = false
            desktop.service.sync()
            assertEquals(listOf("Netflix"), desktop.names())
        }

    @Test
    fun ordinaryChangesNeverPushOutImportantSafetyCopies() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.add("Old local")
            desktop.enableAndJoin(JoinChoice.ReplaceThisDevice)

            val start = Clock.System.now()
            repeat(7) { day ->
                desktop.clock = { start + day.days }
                repeat(2) {
                    phone.add("Expense $day $it")
                    phone.service.sync()
                    desktop.service.sync()
                }
            }
            val copies = desktop.service.safetyCopies()
            assertEquals(5, copies.count { it.reason == SafetyCopyReason.CHANGES })
            assertEquals(1, copies.count { it.reason == SafetyCopyReason.JOIN })
            // The first one of each day: before anything of the last day arrived.
            assertEquals(1 + 6 * 2, copies.first().expenseCount)
        }

    @Test
    fun aMovedFileCanBeChosenAgain() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("secret")
            val desktop = device()
            desktop.enable()
            desktop.service.submitPassword("secret")
            phone.add("Spotify")
            phone.service.sync()
            file.missing = true
            desktop.service.sync()
            desktop.add("Gym")
            file.missing = false

            // Neither the password nor how to start is asked for again.
            desktop.service.relink(PlatformFile("/moved.json"))
            assertActive(desktop)
            assertEquals(listOf("Gym", "Netflix", "Spotify"), desktop.names())
        }

    @Test
    fun aLostFileCanBeReplacedWithANewOne() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("secret")
            file.bytes = ByteArray(0)
            phone.service.relink(PlatformFile("/new.json"))
            assertTrue(assertIs<SyncState.Active>(phone.service.state.value).isEncrypted)
            assertFalse(file.bytes.decodeToString().contains("Netflix"))
            assertTrue(file.bytes.isNotEmpty())
        }

    @Test
    fun choosingAWrongFileAgainNeverOverwritesIt() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val other = "a photo".encodeToByteArray()
            file.bytes = other
            phone.service.relink(PlatformFile("/photo.jpg"))
            phone.service.sync()
            assertEquals(SyncError.Invalid, assertIs<SyncState.Failed>(phone.service.state.value).error)
            assertTrue(other.contentEquals(file.bytes))
        }

    @Test
    fun fewRemovalsAreAppliedWithoutAsking() =
        runTest {
            val phone = device()
            val ids = (1..8).map { phone.add("Expense $it") }
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)

            pause()
            ids.take(3).forEach { phone.repository.delete(phone.repository.getRecurringExpenseById(it)!!) }
            phone.service.sync()
            desktop.service.sync()
            assertActive(desktop)
            assertEquals(5, desktop.names().size)
        }

    @Test
    fun anEncryptedFileNeedsItsPassword() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("secret")
            assertTrue(assertIs<SyncState.Active>(phone.service.state.value).isEncrypted)
            assertFalse(file.bytes.decodeToString().contains("Netflix"))

            val desktop = device()
            desktop.add("Spotify")
            desktop.enable()
            assertEquals(SyncState.NeedsPassword(wasWrong = false), desktop.service.state.value)

            desktop.service.submitPassword("nope")
            assertEquals(SyncState.NeedsPassword(wasWrong = true), desktop.service.state.value)
            assertNull(desktop.configStore.getPassword())

            desktop.service.submitPassword("secret")
            assertIs<SyncState.NeedsJoinChoice>(desktop.service.state.value)
            desktop.service.join(JoinChoice.Merge)
            assertTrue(assertIs<SyncState.Active>(desktop.service.state.value).isEncrypted)
            assertEquals(listOf("Netflix", "Spotify"), desktop.names())
        }

    @Test
    fun aDeviceWithoutDataJoinsWithoutAsking() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enable()
            assertActive(desktop)
            assertEquals(listOf("Netflix"), desktop.names())
            assertTrue(desktop.service.safetyCopies().isEmpty())
        }

    @Test
    fun aFileWithoutDataIsJoinedWithoutAsking() =
        runTest {
            val phone = device()
            phone.enable()
            val desktop = device()
            desktop.add("Netflix")
            desktop.enable()
            assertActive(desktop)
            assertEquals(listOf("Netflix"), desktop.names())
            phone.service.sync()
            assertEquals(listOf("Netflix"), phone.names())
        }

    @Test
    fun changingThePasswordAsksOtherDevicesForIt() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("old")
            val desktop = device()
            desktop.enable()
            desktop.service.submitPassword("old")
            assertActive(desktop)

            // Changes of the other device that are still encrypted with the old password are kept.
            desktop.add("Spotify")
            desktop.service.sync()
            assertTrue(phone.service.changePassword("new"))
            assertEquals(listOf("Netflix", "Spotify"), phone.names())

            desktop.service.sync()
            assertEquals(SyncState.NeedsPassword(wasWrong = false), desktop.service.state.value)
            desktop.service.submitPassword("new")
            assertActive(desktop)
            desktop.add("Gym")
            desktop.service.sync()
            phone.service.sync()
            assertActive(phone)
            assertEquals(listOf("Gym", "Netflix", "Spotify"), phone.names())
        }

    @Test
    fun addingAPasswordLaterEncryptsTheFile() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enable()

            assertTrue(phone.service.changePassword("secret"))
            assertFalse(file.bytes.decodeToString().contains("Netflix"))
            desktop.service.sync()
            assertEquals(SyncState.NeedsPassword(wasWrong = false), desktop.service.state.value)
        }

    @Test
    fun aPasswordThatWasNotWrittenIsNotKept() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("old")
            file.failWrite = true
            assertFalse(phone.service.changePassword("new"))
            assertFalse(phone.service.changePassword(null))
            assertEquals("old", phone.configStore.getPassword())

            file.failWrite = false
            phone.add("Spotify")
            phone.service.sync()
            assertActive(phone)
            val desktop = device()
            desktop.enable()
            desktop.service.submitPassword("old")
            assertEquals(listOf("Netflix", "Spotify"), desktop.names())
        }

    @Test
    fun aFailedPasswordRemovalIsNotAppliedLater() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("old")
            val desktop = device()
            desktop.enable()
            desktop.service.submitPassword("old")
            assertTrue(desktop.service.changePassword("new"))

            assertFalse(phone.service.changePassword(null))
            assertEquals(SyncState.NeedsPassword(wasWrong = false), phone.service.state.value)
            phone.service.submitPassword("new")
            assertTrue(assertIs<SyncState.Active>(phone.service.state.value).isEncrypted)
            assertEquals("new", phone.configStore.getPassword())
            assertFalse(file.bytes.decodeToString().contains("Netflix"))
        }

    @Test
    fun aFailedSetUpDoesNotLoseThePassword() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            file.failReference = true
            phone.create("secret")
            assertIs<SyncState.Failed>(phone.service.state.value)
            assertFalse(phone.service.hasFile())
            phone.service.relink(PlatformFile("/sync.json"))
            assertIs<SyncState.Failed>(phone.service.state.value)

            file.failReference = false
            phone.service.relink(PlatformFile("/sync.json"))
            assertTrue(phone.service.hasFile())
            assertTrue(assertIs<SyncState.Active>(phone.service.state.value).isEncrypted)
            assertFalse(file.bytes.decodeToString().contains("Netflix"))
        }

    @Test
    fun combiningKeepsWhatWasDeletedWhileSyncWasOff() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.add("Spotify")
            phone.enable()
            val desktop = device()
            desktop.enable()

            phone.service.turnOff()
            pause()
            phone.repository.delete(phone.shown("Netflix"))
            phone.enableAndJoin(JoinChoice.Merge)
            assertActive(phone)
            assertEquals(listOf("Netflix", "Spotify"), phone.names())

            phone.service.sync()
            desktop.service.sync()
            phone.service.sync()
            assertEquals(listOf("Netflix", "Spotify"), desktop.names())
            assertEquals(listOf("Netflix", "Spotify"), phone.names())
        }

    @Test
    fun combiningAppliesWhatOtherDevicesDeletedWhileSyncWasOff() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.add("Spotify")
            phone.enable()
            val desktop = device()
            desktop.enable()

            desktop.service.turnOff()
            pause()
            phone.repository.delete(phone.shown("Netflix"))
            phone.service.sync()
            desktop.enableAndJoin(JoinChoice.Merge)
            assertActive(desktop)
            assertEquals(listOf("Spotify"), desktop.names())
        }

    @Test
    fun choosingTheMovedFileAgainStillAppliesDeletions() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.add("Spotify")
            phone.enable()
            val desktop = device()
            desktop.enable()

            pause()
            phone.repository.delete(phone.shown("Netflix"))
            phone.service.relink(PlatformFile("/moved.json"))
            assertActive(phone)
            desktop.service.sync()
            assertEquals(listOf("Spotify"), phone.names())
            assertEquals(listOf("Spotify"), desktop.names())
        }

    @Test
    fun aRemovedPasswordHasToBeConfirmedOnOtherDevices() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("secret")
            val desktop = device()
            desktop.enable()
            desktop.service.submitPassword("secret")

            assertTrue(phone.service.changePassword(null))
            assertTrue(file.bytes.decodeToString().contains("Netflix"))
            desktop.service.sync()
            assertEquals(SyncState.EncryptionRemoved, desktop.service.state.value)

            val writes = file.writes
            desktop.service.resolveEncryptionRemoved(keepPassword = false)
            assertFalse(assertIs<SyncState.Active>(desktop.service.state.value).isEncrypted)
            assertEquals(writes, file.writes)
            assertNull(desktop.configStore.getPassword())
        }

    @Test
    fun aRemovedPasswordCanBeKept() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("secret")
            val desktop = device()
            desktop.enable()
            desktop.service.submitPassword("secret")
            phone.service.changePassword(null)
            desktop.service.sync()

            desktop.service.resolveEncryptionRemoved(keepPassword = true)
            assertTrue(assertIs<SyncState.Active>(desktop.service.state.value).isEncrypted)
            assertFalse(file.bytes.decodeToString().contains("Netflix"))
            phone.service.sync()
            assertEquals(SyncState.NeedsPassword(wasWrong = false), phone.service.state.value)
        }

    @Test
    fun aLostPasswordIsAskedForInsteadOfWritingWithoutIt() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("secret")
            phone.configStore.setPassword(null)
            phone.add("Spotify")
            val writes = file.writes
            phone.service.sync()
            assertEquals(SyncState.NeedsPassword(wasWrong = false), phone.service.state.value)
            assertEquals(writes, file.writes)

            phone.service.submitPassword("secret")
            assertActive(phone)
            assertFalse(file.bytes.decodeToString().contains("Spotify"))
        }

    @Test
    fun aLostPasswordCanBeEnteredForANewFile() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("secret")
            phone.configStore.setPassword(null)
            file.bytes = ByteArray(0)
            phone.service.relink(PlatformFile("/new.json"))
            assertEquals(SyncState.NeedsPassword(wasWrong = false), phone.service.state.value)

            file.failWrite = true
            phone.service.submitPassword("again")
            assertNull(phone.configStore.getPassword())
            file.failWrite = false
            phone.service.sync()
            assertEquals(SyncState.NeedsPassword(wasWrong = false), phone.service.state.value)

            phone.service.submitPassword("again")
            assertTrue(assertIs<SyncState.Active>(phone.service.state.value).isEncrypted)
            assertEquals("again", phone.configStore.getPassword())
            assertFalse(file.bytes.decodeToString().contains("Netflix"))
        }

    @Test
    fun aLostPasswordCanBeEnteredToProtectTheFileAgain() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.create("secret")
            val desktop = device()
            desktop.enable()
            desktop.service.submitPassword("secret")
            phone.service.changePassword(null)
            desktop.configStore.setPassword(null)
            desktop.service.sync()
            desktop.service.resolveEncryptionRemoved(keepPassword = true)
            assertEquals(SyncState.NeedsPassword(wasWrong = false), desktop.service.state.value)

            desktop.service.submitPassword("again")
            assertTrue(assertIs<SyncState.Active>(desktop.service.state.value).isEncrypted)
            assertEquals("again", desktop.configStore.getPassword())
            assertFalse(file.bytes.decodeToString().contains("Netflix"))
        }

    @Test
    fun aDamagedEncryptedFileIsNotReplacedWithAnUnencryptedOne() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enable()
            desktop.service.changePassword("secret")
            file.bytes = file.bytes.copyOf(file.bytes.size / 2)
            val writes = file.writes
            phone.service.sync()
            assertEquals(SyncError.Invalid, assertIs<SyncState.Failed>(phone.service.state.value).error)
            assertEquals(writes, file.writes)

            desktop.service.sync()
            assertActive(desktop)
            assertFalse(file.bytes.decodeToString().contains("Netflix"))
        }

    @Test
    fun aMissingFilePausesAndIsNeverRecreated() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val writes = file.writes

            file.missing = true
            phone.service.sync()
            assertEquals(SyncError.FileMissing, assertIs<SyncState.Failed>(phone.service.state.value).error)
            assertEquals(writes, file.writes)
            assertEquals(listOf("Netflix"), phone.names())

            file.missing = false
            phone.service.sync()
            assertActive(phone)
        }

    @Test
    fun lostAccessIsReported() =
        runTest {
            val phone = device()
            phone.enable()
            file.denied = true
            phone.service.sync()
            assertEquals(SyncError.AccessDenied, assertIs<SyncState.Failed>(phone.service.state.value).error)
        }

    @Test
    fun aFileThatIsNotABackupIsNotOverwritten() =
        runTest {
            file.bytes = "hello".encodeToByteArray()
            val phone = device()
            phone.enable()
            assertEquals(SyncError.Invalid, assertIs<SyncState.Failed>(phone.service.state.value).error)
            assertEquals("hello", file.bytes.decodeToString())
            assertEquals(0, file.writes)
        }

    @Test
    fun aFileOfANewerVersionIsNotOverwritten() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            file.bytes =
                file.bytes
                    .decodeToString()
                    .replace("\"syncVersion\": 2", "\"syncVersion\": 99")
                    .encodeToByteArray()
            val writes = file.writes
            phone.service.sync()
            assertEquals(SyncError.TooNew, assertIs<SyncState.Failed>(phone.service.state.value).error)
            assertEquals(writes, file.writes)
        }

    @Test
    fun aFailedWriteKeepsTheDataAndRetriesLater() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            phone.add("Spotify")
            file.failWrite = true
            phone.service.sync()
            assertEquals(SyncError.WriteFailed, assertIs<SyncState.Failed>(phone.service.state.value).error)
            assertEquals(listOf("Netflix", "Spotify"), phone.names())

            file.failWrite = false
            phone.service.sync()
            assertActive(phone)
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)
            assertEquals(listOf("Netflix", "Spotify"), desktop.names())
        }

    @Test
    fun eachDeviceHasItsOwnCurrencySettings() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.preferences.defaultCurrency.save("USD")
            desktop.enableAndJoin(JoinChoice.ReplaceThisDevice)
            assertEquals("USD", desktop.defaultCurrency())
            assertEquals("EUR", desktop.expense("Netflix").expense.currencyCode)

            // Different settings must not make the devices write the file over and over.
            val writes = file.writes
            repeat(3) {
                phone.service.sync()
                desktop.service.sync()
            }
            assertEquals(writes, file.writes)
            assertEquals("EUR", phone.defaultCurrency())
        }

    @Test
    fun changingTheDefaultCurrencyWhileSyncingKeepsTheCurrencyOfExpenses() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            // Added after the last sync, so it still follows the default currency.
            phone.add("Spotify")
            assertEquals("", phone.expense("Spotify").expense.currencyCode)

            phone.service.beforeDefaultCurrencyChange()
            phone.preferences.defaultCurrency.save("USD")
            phone.service.sync()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)
            listOf(phone, desktop).forEach { device ->
                assertEquals("EUR", device.expense("Netflix").expense.currencyCode)
                assertEquals("EUR", device.expense("Spotify").expense.currencyCode)
            }
        }

    @Test
    fun withoutSyncExpensesFollowTheDefaultCurrencyAgain() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.service.beforeDefaultCurrencyChange()
            assertEquals("", phone.expense("Netflix").expense.currencyCode)

            phone.enable()
            assertEquals("EUR", phone.expense("Netflix").expense.currencyCode)
            phone.service.turnOff()
            assertEquals("", phone.expense("Netflix").expense.currencyCode)
        }

    @Test
    fun changesWinOverTheVersionTheyReplaceEvenIfTheClockIsBehind() =
        runTest {
            val future = System.currentTimeMillis() + 3_600_000
            val phone = device()
            val id = phone.add("Netflix", price = 5f)
            val other = phone.add("Spotify")
            phone.repository.markAsPaid(id, 1_000)
            phone.enable()
            // As if the phone, whose clock is an hour ahead, had changed everything.
            phone.dao.setModifiedAt(id, future)
            phone.dao.setModifiedAt(other, future)
            val mark = phone.dao.getPaymentRecord(id, 1_000)!!
            phone.dao.deletePaymentRecord(mark)
            phone.dao.insertPaymentRecord(mark.copy(id = 0, markedAt = future))
            phone.service.sync()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)

            val netflix = desktop.expense("Netflix").expense.id
            val shown = desktop.repository.getRecurringExpenseById(netflix)!!
            desktop.repository.update(shown.withPrice(9f))
            desktop.repository.archive(netflix, 5_000)
            desktop.repository.markAsUnpaid(netflix, 1_000)
            desktop.repository.delete(
                desktop.repository.getRecurringExpenseById(desktop.expense("Spotify").expense.id)!!,
            )
            desktop.service.sync()
            phone.service.sync()

            assertEquals(listOf("Netflix"), phone.names())
            assertEquals(9f, phone.expense("Netflix").expense.price)
            assertEquals(5_000L, phone.expense("Netflix").expense.archivedDate)
            assertEquals(0, phone.dao.getPaymentRecords().size)

            // Marking it again also has to win over the unmarking.
            desktop.repository.markAsPaid(netflix, 1_000)
            desktop.service.sync()
            phone.service.sync()
            assertEquals(1, phone.dao.getPaymentRecords().size)
        }

    @Test
    fun deletingAnExpenseWinsOverUnmarkingItsPaymentEvenIfTheClockIsBehind() =
        runTest {
            val phone = device()
            val id = phone.add("Netflix")
            phone.repository.markAsPaid(id, 1_000)
            // As if the phone, whose clock is an hour ahead, had marked it.
            val mark = phone.dao.getPaymentRecord(id, 1_000)!!
            phone.dao.deletePaymentRecord(mark)
            phone.dao.insertPaymentRecord(mark.copy(id = 0, markedAt = System.currentTimeMillis() + 3_600_000))
            phone.enable()
            val desktop = device()
            desktop.enable()

            desktop.repository.markAsUnpaid(desktop.expense("Netflix").expense.id, 1_000)
            desktop.repository.delete(desktop.shown("Netflix"))
            desktop.service.sync()
            phone.service.sync()
            assertEquals(emptyList(), desktop.names())
            assertEquals(emptyList(), phone.names())
        }

    @Test
    fun anEditMadeWhileSyncingIsKept() =
        runTest {
            val phone = device()
            val id = phone.add("Netflix", price = 5f)
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)
            pause()
            phone.repository.update(
                phone.repository.getRecurringExpenseById(id)!!.withPrice(9f),
            )
            phone.service.sync()
            pause()

            var hookRan = false
            desktop.syncDao.afterSnapshot = {
                hookRan = true
                val expense = desktop.repository.getRecurringExpenseById(desktop.expense("Netflix").expense.id)!!
                desktop.repository.update(expense.withPrice(20f))
            }
            desktop.service.sync()
            phone.service.sync()
            assertTrue(hookRan)
            assertEquals(20f, desktop.expense("Netflix").expense.price)
            assertEquals(20f, phone.expense("Netflix").expense.price)
            // The outdated attempt changed nothing, so it leaves no copy either.
            assertEquals(emptyList(), desktop.service.safetyCopies())
            assertEquals(1, phone.service.safetyCopies().size)
        }

    @Test
    fun aDeletionMadeWhileSyncingIsKept() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)
            phone.add("Spotify")
            phone.service.sync()

            desktop.syncDao.afterSnapshot = {
                desktop.repository.delete(
                    desktop.repository.getRecurringExpenseById(desktop.expense("Netflix").expense.id)!!,
                )
            }
            desktop.service.sync()
            assertEquals(1, desktop.dao.getDeletions().size)
            phone.service.sync()
            desktop.service.sync()
            assertEquals(listOf("Spotify"), phone.names())
            assertEquals(listOf("Spotify"), desktop.names())
        }

    @Test
    fun automaticArchivingTravelsAndStays() =
        runTest {
            val phone = device()
            val id = phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)

            phone.dao.autoArchive(id, 5_000)
            phone.service.sync()
            desktop.service.sync()
            phone.service.sync()
            assertEquals(5_000L, phone.expense("Netflix").expense.archivedDate)
            assertEquals(5_000L, desktop.expense("Netflix").expense.archivedDate)

            pause()
            desktop.repository.unarchive(desktop.expense("Netflix").expense.id)
            desktop.service.sync()
            phone.service.sync()
            assertNull(phone.expense("Netflix").expense.archivedDate)
        }

    @Test
    fun aHalfWrittenFileIsWrittenAgain() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val desktop = device()
            desktop.enableAndJoin(JoinChoice.Merge)
            desktop.add("Spotify")
            desktop.service.sync()

            file.bytes = file.bytes.copyOf(file.bytes.size / 2)
            phone.service.sync()
            assertActive(phone)
            // What only the other device has comes back with its next sync.
            desktop.service.sync()
            phone.service.sync()
            assertEquals(listOf("Netflix", "Spotify"), phone.names())
        }

    @Test
    fun aHalfWrittenFileOfANewerVersionIsNotOverwritten() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val text = file.bytes.decodeToString().replace("\"formatVersion\": 2", "\"formatVersion\": 3")
            file.bytes = text.take(text.length / 2).encodeToByteArray()
            val writes = file.writes
            phone.service.sync()
            assertEquals(SyncError.TooNew, assertIs<SyncState.Failed>(phone.service.state.value).error)
            assertEquals(writes, file.writes)
        }

    @Test
    fun aNewFileOnDesktopStartsEmpty() =
        runTest {
            val folder = Files.createTempDirectory("sync-file").toFile()
            try {
                val path = File(folder, "sync.json")
                val resolver = JvmSyncFileResolver()
                val syncFile = resolver.resolve(resolver.toReference(PlatformFile(path)).reference)
                assertEquals(0, syncFile.read().size)
                syncFile.write("content".encodeToByteArray())
                // Picking a file that exists keeps its content.
                resolver.toReference(PlatformFile(path))
                assertEquals("content", syncFile.read().decodeToString())

                path.delete()
                assertEquals(
                    SyncError.FileMissing,
                    assertFailsWith<SyncFileException> { syncFile.read() }.error,
                )
            } finally {
                folder.deleteRecursively()
            }
        }

    @Test
    fun stoppingKeepsTheDataAndTheFile() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val bytes = file.bytes
            phone.service.turnOff()
            assertEquals(SyncState.Off, phone.service.state.value)
            assertEquals(listOf("Netflix"), phone.names())
            assertTrue(bytes.contentEquals(file.bytes))

            phone.add("Spotify")
            phone.service.sync()
            assertEquals(SyncState.Off, phone.service.state.value)
            assertEquals(0, file.writes - 1)
        }

    @Test
    fun theFileCanBeRestoredAsAnOrdinaryBackup() =
        runTest {
            val phone = device()
            phone.add("Netflix")
            phone.enable()
            val decoded =
                assertIs<de.dbauer.expensetracker.shared.model.backup.DecodedBackup.Content>(
                    de.dbauer.expensetracker.shared.model.backup.BackupCodec.decode(
                        file.bytes.decodeToString(),
                        null,
                    ),
                )
            assertEquals(listOf("Netflix"), decoded.content.expenses.map { it.name })
        }
}

private fun pause() = Thread.sleep(3)

private fun RecurringExpenseData.withPrice(price: Float) =
    withPriceHistory(PriceHistory(price), DateTimeCalculator.getCurrentLocalDate())
