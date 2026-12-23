package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.model.backup.BackupCreation
import de.dbauer.expensetracker.shared.model.backup.BackupInspection
import de.dbauer.expensetracker.shared.model.backup.BackupPasswordStore
import de.dbauer.expensetracker.shared.model.backup.BackupSource
import de.dbauer.expensetracker.shared.model.backup.BackupTarget
import de.dbauer.expensetracker.shared.model.backup.IBackupService
import de.dbauer.expensetracker.shared.model.backup.MAX_BACKUP_SIZE
import de.dbauer.expensetracker.shared.model.backup.RestorableBackup
import de.dbauer.expensetracker.shared.model.backup.RestoreResult
import de.dbauer.expensetracker.shared.model.sync.ISyncService
import de.dbauer.expensetracker.shared.model.sync.SyncState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.StringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.settings_backup_created_toast
import recurringexpensetracker.shared.generated.resources.settings_backup_error_invalid
import recurringexpensetracker.shared.generated.resources.settings_backup_error_legacy
import recurringexpensetracker.shared.generated.resources.settings_backup_error_settings
import recurringexpensetracker.shared.generated.resources.settings_backup_error_too_new
import recurringexpensetracker.shared.generated.resources.settings_backup_not_created_toast
import recurringexpensetracker.shared.generated.resources.settings_backup_not_restored_toast
import recurringexpensetracker.shared.generated.resources.settings_backup_password_not_changed
import recurringexpensetracker.shared.generated.resources.settings_backup_restored_toast
import kotlin.time.Duration.Companion.seconds

sealed interface BackupDialog {
    /** Asks for the password of new backups. */
    data class SetPassword(
        val savedPasswordLost: Boolean = false,
        val saveFailed: Boolean = false,
    ) : BackupDialog

    /** Asks for the password of the backup to restore. */
    data class EnterPassword(
        val isWrong: Boolean = false,
        val savePasswordByDefault: Boolean,
    ) : BackupDialog

    data class ConfirmRestore(val backup: RestorableBackup) : BackupDialog
}

sealed interface BackupEvent {
    data class PickTarget(val fileName: String) : BackupEvent

    data class ShowMessage(val message: StringResource) : BackupEvent
}

class BackupViewModel(
    private val backupService: IBackupService,
    private val passwordStore: BackupPasswordStore,
    private val syncService: ISyncService,
) : ViewModel() {
    /** A restore starts over, so syncing would bring back what was just replaced. */
    val restoreTurnsSyncOff: Boolean get() = syncService.state.value != SyncState.Off

    val isEncryptionEnabled: Flow<Boolean> = passwordStore.isEncryptionEnabled

    var dialog: BackupDialog? by mutableStateOf(null)
        private set
    var isBusy by mutableStateOf(false)
        private set

    private val _events = Channel<BackupEvent>(Channel.UNLIMITED)
    val events: Flow<BackupEvent> = _events.receiveAsFlow()

    private var encryptedBackup: ByteArray? = null
    private var passwordCheck: Job? = null

    fun onClickCreate() =
        launchExclusive(onErrorMessage = Res.string.settings_backup_not_created_toast) {
            if (backupService.canCreate()) {
                _events.send(BackupEvent.PickTarget(backupService.createFileName()))
            } else {
                dialog = BackupDialog.SetPassword(savedPasswordLost = true)
            }
        }

    fun onTargetPicked(target: BackupTarget?) {
        if (target == null) return
        launchExclusive(onErrorMessage = Res.string.settings_backup_not_created_toast) {
            when (val backup = backupService.create()) {
                is BackupCreation.Success -> {
                    target.write(backup.bytes)
                    showMessage(Res.string.settings_backup_created_toast)
                }

                BackupCreation.PasswordUnavailable -> {
                    dialog = BackupDialog.SetPassword(savedPasswordLost = true)
                }
            }
        }
    }

    fun onEncryptionChange(enabled: Boolean) {
        if (enabled) {
            dialog = BackupDialog.SetPassword()
        } else {
            launchExclusive(onErrorMessage = Res.string.settings_backup_password_not_changed) {
                passwordStore.removePassword()
            }
        }
    }

    fun onClickChangePassword() {
        dialog = BackupDialog.SetPassword()
    }

    fun onPasswordSet(password: String) =
        launchExclusive {
            try {
                passwordStore.setPassword(password)
                dialog = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                // Shown in the dialog, which stays open to try again.
                (dialog as? BackupDialog.SetPassword)?.let { dialog = it.copy(saveFailed = true) }
            }
        }

    fun onSourcePicked(source: BackupSource?) {
        if (source == null) return
        launchExclusive(onErrorMessage = Res.string.settings_backup_not_restored_toast) {
            if (source.size() > MAX_BACKUP_SIZE) {
                showMessage(Res.string.settings_backup_error_invalid)
            } else {
                val bytes = source.read()
                onInspected(bytes, backupService.inspect(bytes))
            }
        }
    }

    fun onPasswordEntered(
        password: String,
        useForNewBackups: Boolean,
    ) {
        val bytes = encryptedBackup ?: return
        passwordCheck =
            launchExclusive(onErrorMessage = Res.string.settings_backup_not_restored_toast) {
                val inspection = backupService.inspect(bytes, password)
                // Checking a password can't be interrupted, so it may have been cancelled meanwhile.
                currentCoroutineContext().ensureActive()
                if (inspection is BackupInspection.Ready && useForNewBackups) {
                    passwordStore.setPassword(password)
                }
                onInspected(bytes, inspection, savePasswordByDefault = useForNewBackups)
            } ?: return
    }

    fun onConfirmRestore(backup: RestorableBackup) {
        dialog = null
        launchExclusive(onErrorMessage = Res.string.settings_backup_not_restored_toast) {
            // Leaving the screen must not stop between turning sync off and the restore.
            val result =
                withContext(NonCancellable) {
                    // Before the restore: the changes it makes would otherwise be merged with the sync
                    // file. Also if sync looks off, because it may just be connecting to a file.
                    // A sync that reads or writes a file that doesn't respond may never end.
                    val isOff =
                        !syncService.isSupported ||
                            withTimeoutOrNull(TURN_OFF_LIMIT) { syncService.turnOff() } != null
                    if (isOff) backupService.restore(backup) else null
                }
            showMessage(
                when (result) {
                    null -> Res.string.settings_backup_not_restored_toast
                    RestoreResult.Success -> Res.string.settings_backup_restored_toast
                    RestoreResult.SettingsFailed -> Res.string.settings_backup_error_settings
                },
            )
        }
    }

    fun onDismissDialog() {
        passwordCheck?.cancel()
        dialog = null
        encryptedBackup = null
    }

    private suspend fun onInspected(
        bytes: ByteArray,
        inspection: BackupInspection,
        savePasswordByDefault: Boolean? = null,
    ) {
        dialog = null
        encryptedBackup = null
        when (inspection) {
            is BackupInspection.Ready -> {
                dialog = BackupDialog.ConfirmRestore(inspection.backup)
            }

            BackupInspection.PasswordRequired, BackupInspection.WrongPassword -> {
                encryptedBackup = bytes
                dialog =
                    BackupDialog.EnterPassword(
                        isWrong = inspection == BackupInspection.WrongPassword,
                        savePasswordByDefault =
                            savePasswordByDefault ?: !passwordStore.isEncryptionEnabled.first(),
                    )
            }

            BackupInspection.TooNew -> {
                showMessage(Res.string.settings_backup_error_too_new)
            }

            BackupInspection.Invalid -> {
                showMessage(Res.string.settings_backup_error_invalid)
            }

            BackupInspection.LegacyNotSupported -> {
                showMessage(Res.string.settings_backup_error_legacy)
            }
        }
    }

    private suspend fun showMessage(message: StringResource) = _events.send(BackupEvent.ShowMessage(message))

    /** Runs one operation at a time. Returns null and does nothing while another one is running. */
    private fun launchExclusive(
        onErrorMessage: StringResource? = null,
        block: suspend () -> Unit,
    ): Job? {
        if (isBusy) return null
        isBusy = true
        return viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                onErrorMessage?.let { showMessage(it) }
            } finally {
                isBusy = false
            }
        }
    }

    private companion object {
        val TURN_OFF_LIMIT = 30.seconds
    }
}
