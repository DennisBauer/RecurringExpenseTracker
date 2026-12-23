package de.dbauer.expensetracker.shared.viewmodel

import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.model.backup.BackupContent
import de.dbauer.expensetracker.shared.model.backup.BackupInspection
import de.dbauer.expensetracker.shared.model.backup.BackupSource
import de.dbauer.expensetracker.shared.model.backup.IBackupService
import de.dbauer.expensetracker.shared.model.backup.RestorableBackup
import de.dbauer.expensetracker.shared.model.backup.RestoreResult
import de.dbauer.expensetracker.shared.model.sync.FakeSyncService
import de.dbauer.expensetracker.shared.model.sync.ISyncService
import de.dbauer.expensetracker.shared.model.sync.SyncState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.settings_backup_created_toast
import recurringexpensetracker.shared.generated.resources.settings_backup_error_invalid
import recurringexpensetracker.shared.generated.resources.settings_backup_not_created_toast
import recurringexpensetracker.shared.generated.resources.settings_backup_not_restored_toast
import recurringexpensetracker.shared.generated.resources.settings_backup_restored_toast
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class BackupViewModelTest {
    /** Accepts files containing "valid" and encrypted ones containing "locked" with "secret". */
    private class FakeService : IBackupService {
        val createdWith = mutableListOf<String?>()
        var restoreCount = 0
        var failRestore = false
        var passwordCheck: CompletableDeferred<Unit>? = null
        override val restored: Flow<Unit> = emptyFlow()

        override fun createFileName() = "backup.json"

        override suspend fun create(password: String?): ByteArray {
            createdWith += password
            return "valid".encodeToByteArray()
        }

        override suspend fun inspect(
            bytes: ByteArray,
            password: String?,
        ): BackupInspection {
            // Like the real check, which finishes even if it was cancelled.
            withContext(NonCancellable) { passwordCheck?.await() }
            val ready = BackupInspection.Ready(RestorableBackup(BackupContent(expenses = emptyList())))
            return when (bytes.decodeToString()) {
                "valid" -> {
                    ready
                }

                "locked" -> {
                    when (password) {
                        null -> BackupInspection.PasswordRequired
                        "secret" -> ready
                        else -> BackupInspection.WrongPassword
                    }
                }

                else -> {
                    BackupInspection.Invalid
                }
            }
        }

        override suspend fun restore(backup: RestorableBackup): RestoreResult {
            if (failRestore) error("failed")
            restoreCount++
            return RestoreResult.Success
        }
    }

    private class FakeSource(
        private val text: String,
        private val size: Long = text.length.toLong(),
    ) : BackupSource {
        override fun size() = size

        override suspend fun read() = text.encodeToByteArray()
    }

    private class RecordingSyncService(
        private val restoreCount: () -> Int,
    ) : ISyncService by FakeSyncService(isSupported = true) {
        override val state = MutableStateFlow<SyncState>(SyncState.Active("sync.json", null, isEncrypted = false))
        var restoresBeforeTurnOff: Int? = null

        /** Like a sync that is still running. */
        var runningSync: CompletableDeferred<Unit>? = null

        override suspend fun turnOff() {
            runningSync?.await()
            restoresBeforeTurnOff = restoreCount()
            state.value = SyncState.Off
        }
    }

    private val service = FakeService()
    private val syncService = RecordingSyncService { service.restoreCount }
    private lateinit var viewModel: BackupViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = BackupViewModel(service, syncService)
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun nextEvent() = viewModel.events.first()

    @Test
    fun createAsksForPasswordAndTargetAndWritesBackup() =
        runTest {
            viewModel.onClickCreate()
            assertEquals(BackupDialog.CreateBackup(), viewModel.dialog)
            viewModel.onCreateConfirmed("secret")
            assertNull(viewModel.dialog)
            assertEquals(BackupEvent.PickTarget("backup.json"), nextEvent())
            var written = ""
            viewModel.onTargetPicked { written = it.decodeToString() }
            assertEquals("valid", written)
            assertEquals(listOf<String?>("secret"), service.createdWith)
            assertEquals(BackupEvent.ShowMessage(Res.string.settings_backup_created_toast), nextEvent())
        }

    @Test
    fun emptyPasswordCreatesAnUnencryptedBackup() =
        runTest {
            viewModel.onCreateConfirmed("")
            viewModel.onTargetPicked {}
            assertEquals(listOf<String?>(null), service.createdWith)
        }

    @Test
    fun cancellingTheTargetReturnsToTheDialogWithThePassword() =
        runTest {
            viewModel.onCreateConfirmed("secret")
            viewModel.onTargetPicked(null)
            assertEquals(BackupDialog.CreateBackup("secret"), viewModel.dialog)

            viewModel.onDismissDialog()
            viewModel.onClickCreate()
            assertEquals(BackupDialog.CreateBackup(), viewModel.dialog)
            assertEquals(emptyList(), service.createdWith)
        }

    @Test
    fun failedWriteIsReportedAndDropsThePassword() =
        runTest {
            viewModel.onCreateConfirmed("secret")
            assertIs<BackupEvent.PickTarget>(nextEvent())
            viewModel.onTargetPicked { error("disk full") }
            assertEquals(BackupEvent.ShowMessage(Res.string.settings_backup_not_created_toast), nextEvent())
            assertNull(viewModel.dialog)
            assertEquals(false, viewModel.isBusy)

            viewModel.onClickCreate()
            assertEquals(BackupDialog.CreateBackup(), viewModel.dialog)
        }

    /** The system can recreate the app while the target is picked, which loses the password. */
    @Test
    fun targetWithoutKnownPasswordIsNeverWritten() =
        runTest {
            var isWritten = false
            viewModel.onTargetPicked { isWritten = true }
            assertEquals(false, isWritten)
            assertEquals(emptyList(), service.createdWith)
            assertEquals(BackupEvent.ShowMessage(Res.string.settings_backup_not_created_toast), nextEvent())

            viewModel.onTargetPicked(null)
            assertNull(viewModel.dialog)
        }

    @Test
    fun restoreNeedsConfirmation() =
        runTest {
            viewModel.onSourcePicked(FakeSource("valid"))
            val dialog = assertIs<BackupDialog.ConfirmRestore>(viewModel.dialog)
            assertEquals(0, service.restoreCount)

            viewModel.onConfirmRestore(dialog.backup)
            assertEquals(1, service.restoreCount)
            assertNull(viewModel.dialog)
            assertEquals(BackupEvent.ShowMessage(Res.string.settings_backup_restored_toast), nextEvent())
        }

    @Test
    fun restoreTurnsSyncOffBeforeReplacingTheData() =
        runTest {
            assertEquals(true, viewModel.restoreTurnsSyncOff)
            viewModel.onSourcePicked(FakeSource("valid"))
            viewModel.onConfirmRestore(assertIs<BackupDialog.ConfirmRestore>(viewModel.dialog).backup)
            assertEquals(1, service.restoreCount)
            // Syncing would otherwise merge the restored data with the file, which undoes the restore.
            assertEquals(0, syncService.restoresBeforeTurnOff)
            assertEquals(false, viewModel.restoreTurnsSyncOff)
        }

    @Test
    fun restoreAlsoStopsAConnectionThatIsStillBeingSetUp() =
        runTest {
            // Sync only counts as on once the file was read for the first time.
            syncService.state.value = SyncState.Off
            viewModel.onSourcePicked(FakeSource("valid"))
            viewModel.onConfirmRestore(assertIs<BackupDialog.ConfirmRestore>(viewModel.dialog).backup)
            assertEquals(0, syncService.restoresBeforeTurnOff)
            assertEquals(1, service.restoreCount)
        }

    @Test
    fun leavingTheScreenWhileSyncIsTurnedOffDoesNotLoseTheRestore() =
        runTest {
            val runningSync = CompletableDeferred<Unit>()
            syncService.runningSync = runningSync
            viewModel.onSourcePicked(FakeSource("valid"))
            viewModel.onConfirmRestore(assertIs<BackupDialog.ConfirmRestore>(viewModel.dialog).backup)
            assertEquals(0, service.restoreCount)

            viewModel.viewModelScope.cancel()
            runningSync.complete(Unit)
            assertEquals(SyncState.Off, syncService.state.value)
            assertEquals(1, service.restoreCount)
        }

    @Test
    fun restoreGivesUpIfTheSyncFileDoesNotRespond() =
        runTest {
            val runningSync = CompletableDeferred<Unit>()
            syncService.runningSync = runningSync
            viewModel.onSourcePicked(FakeSource("valid"))
            viewModel.onConfirmRestore(assertIs<BackupDialog.ConfirmRestore>(viewModel.dialog).backup)
            val event = withTimeoutOrNull(1.minutes) { nextEvent() }
            assertEquals(BackupEvent.ShowMessage(Res.string.settings_backup_not_restored_toast), event)

            // Nothing may change later without the user knowing.
            runningSync.complete(Unit)
            assertEquals(0, service.restoreCount)
            assertNull(syncService.restoresBeforeTurnOff)
        }

    @Test
    fun failedRestoreIsReported() =
        runTest {
            service.failRestore = true
            viewModel.onSourcePicked(FakeSource("valid"))
            viewModel.onConfirmRestore(assertIs<BackupDialog.ConfirmRestore>(viewModel.dialog).backup)
            assertEquals(BackupEvent.ShowMessage(Res.string.settings_backup_not_restored_toast), nextEvent())
        }

    @Test
    fun encryptedBackupNeedsTheCorrectPassword() =
        runTest {
            viewModel.onSourcePicked(FakeSource("locked"))
            assertEquals(BackupDialog.EnterPassword(), viewModel.dialog)

            viewModel.onPasswordEntered("wrong")
            assertEquals(BackupDialog.EnterPassword(isWrong = true), viewModel.dialog)

            viewModel.onPasswordEntered("secret")
            assertIs<BackupDialog.ConfirmRestore>(viewModel.dialog)
            assertEquals(0, service.restoreCount)
        }

    @Test
    fun cancellingWhileThePasswordIsCheckedStopsTheRestore() =
        runTest {
            viewModel.onSourcePicked(FakeSource("locked"))
            val check = CompletableDeferred<Unit>()
            service.passwordCheck = check
            viewModel.onPasswordEntered("secret")
            viewModel.onDismissDialog()
            check.complete(Unit)
            assertNull(viewModel.dialog)
            assertEquals(false, viewModel.isBusy)

            service.passwordCheck = null
            viewModel.onSourcePicked(FakeSource("valid"))
            assertIs<BackupDialog.ConfirmRestore>(viewModel.dialog)
        }

    @Test
    fun wrongAndHugeFilesAreRejected() =
        runTest {
            viewModel.onSourcePicked(FakeSource("something"))
            assertEquals(BackupEvent.ShowMessage(Res.string.settings_backup_error_invalid), nextEvent())
            viewModel.onSourcePicked(FakeSource("valid", size = Long.MAX_VALUE))
            assertEquals(BackupEvent.ShowMessage(Res.string.settings_backup_error_invalid), nextEvent())
            assertNull(viewModel.dialog)
        }
}
