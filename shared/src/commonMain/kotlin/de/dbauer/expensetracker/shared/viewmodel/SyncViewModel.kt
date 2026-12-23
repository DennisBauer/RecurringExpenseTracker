package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.model.sync.ISyncService
import de.dbauer.expensetracker.shared.model.sync.JoinChoice
import de.dbauer.expensetracker.shared.model.sync.SafetyCopyInfo
import de.dbauer.expensetracker.shared.model.sync.SyncState
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.sync_copy_not_restored
import recurringexpensetracker.shared.generated.resources.sync_copy_restored
import recurringexpensetracker.shared.generated.resources.sync_password_not_changed

sealed interface SyncDialog {
    /** Before a new file is created. */
    data object SetUpPassword : SyncDialog

    data class ChangePassword(val isEncrypted: Boolean) : SyncDialog

    /** What to do on the other devices. */
    data class Guide(
        val fileName: String,
        val isEncrypted: Boolean,
    ) : SyncDialog

    data class SafetyCopies(val copies: List<SafetyCopyInfo>) : SyncDialog

    data class RestoreCopy(
        val copy: SafetyCopyInfo,
        val syncIsOn: Boolean,
        /** False while syncing is paused. */
        val canRestoreEverywhere: Boolean,
    ) : SyncDialog

    data object Stop : SyncDialog
}

sealed interface SyncEvent {
    data object PickNewFile : SyncEvent

    data class ShowMessage(val message: StringResource) : SyncEvent
}

class SyncViewModel(
    private val syncService: ISyncService,
) : ViewModel() {
    private class NewFile(
        val password: String?,
        /** Replaces the previous file, which is gone, and keeps its password. */
        val isReplacement: Boolean = false,
    )

    val isSupported: Boolean = syncService.isSupported
    val state = syncService.state
    val isSyncing = syncService.isSyncing

    var dialog: SyncDialog? by mutableStateOf(null)
        private set

    private val _events = Channel<SyncEvent>(Channel.BUFFERED)
    val events: Flow<SyncEvent> = _events.receiveAsFlow()

    private var newFile: NewFile? = null

    init {
        launchSync { syncService.refresh() }
    }

    fun onClickSetUp() {
        dialog = SyncDialog.SetUpPassword
    }

    /** Null to create the file without a password. */
    fun onSetUpPassword(password: String?) {
        dialog = null
        newFile = NewFile(password)
        _events.trySend(SyncEvent.PickNewFile)
    }

    fun onNewFilePicked(file: PlatformFile?) {
        // Missing if the system closed the app meanwhile. The file must not end up without the password then.
        val request = newFile ?: return
        newFile = null
        if (file == null) return
        launchSync {
            if (request.isReplacement) {
                syncService.relink(file)
            } else {
                syncService.create(file, request.password)
            }
            onClickGuide()
        }
    }

    fun onExistingFilePicked(file: PlatformFile?) {
        if (file == null) return
        launchSync {
            if (state.value == SyncState.Off) syncService.enable(file) else syncService.relink(file)
        }
    }

    fun onClickCreateReplacement() {
        viewModelScope.launch {
            if (syncService.hasFile()) {
                newFile = NewFile(password = null, isReplacement = true)
                _events.trySend(SyncEvent.PickNewFile)
            } else {
                // Setting up failed, so there is no previous password to keep.
                onClickSetUp()
            }
        }
    }

    fun onClickSyncNow() = launchSync { syncService.sync(userInitiated = true) }

    fun onJoin(choice: JoinChoice) = launchSync { syncService.join(choice) }

    fun onConfirmRemovals() = launchSync { syncService.confirmRemovals() }

    fun onUndoRemovals() = launchSync { syncService.undoRemovals() }

    fun onPasswordEntered(password: String) = launchSync { syncService.submitPassword(password) }

    fun onResolveEncryptionRemoved(keepPassword: Boolean) =
        launchSync { syncService.resolveEncryptionRemoved(keepPassword) }

    fun onClickPassword() {
        val active = state.value as? SyncState.Active ?: return
        dialog = SyncDialog.ChangePassword(active.isEncrypted)
    }

    /** Null to remove the password. */
    fun onChangePassword(password: String?) {
        dialog = null
        launchSync {
            if (!syncService.changePassword(password)) {
                _events.trySend(SyncEvent.ShowMessage(Res.string.sync_password_not_changed))
            }
        }
    }

    fun onClickGuide() {
        val active = state.value as? SyncState.Active ?: return
        dialog = SyncDialog.Guide(active.fileName, active.isEncrypted)
    }

    fun onClickStop() {
        dialog = SyncDialog.Stop
    }

    fun onConfirmStop() {
        dialog = null
        launchSync { syncService.turnOff() }
    }

    fun onClickSafetyCopies() {
        viewModelScope.launch { dialog = SyncDialog.SafetyCopies(syncService.safetyCopies()) }
    }

    fun onClickSafetyCopy(copy: SafetyCopyInfo) {
        dialog =
            SyncDialog.RestoreCopy(
                copy = copy,
                syncIsOn = state.value != SyncState.Off,
                canRestoreEverywhere = state.value is SyncState.Active,
            )
    }

    fun onRestoreSafetyCopy(
        id: Int,
        everywhere: Boolean,
    ) {
        dialog = null
        launchSync {
            val restored = syncService.restoreSafetyCopy(id, everywhere)
            _events.trySend(
                SyncEvent.ShowMessage(
                    if (restored) Res.string.sync_copy_restored else Res.string.sync_copy_not_restored,
                ),
            )
        }
    }

    fun onDismissDialog() {
        dialog = null
    }

    // Leaving the screen must not stop a sync halfway.
    private fun launchSync(block: suspend () -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { block() } }
    }
}
