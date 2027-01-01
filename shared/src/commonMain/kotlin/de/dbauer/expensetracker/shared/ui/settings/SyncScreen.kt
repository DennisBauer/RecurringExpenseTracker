package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dbauer.expensetracker.shared.asString
import de.dbauer.expensetracker.shared.model.database.SafetyCopyReason
import de.dbauer.expensetracker.shared.model.sync.SafetyCopyInfo
import de.dbauer.expensetracker.shared.model.sync.SyncState
import de.dbauer.expensetracker.shared.model.sync.rememberSyncFilePicker
import de.dbauer.expensetracker.shared.ui.elements.centeredContent
import de.dbauer.expensetracker.shared.viewmodel.SyncDialog
import de.dbauer.expensetracker.shared.viewmodel.SyncEvent
import de.dbauer.expensetracker.shared.viewmodel.SyncViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.dialog_ok
import recurringexpensetracker.shared.generated.resources.ic_add
import recurringexpensetracker.shared.generated.resources.ic_devices
import recurringexpensetracker.shared.generated.resources.ic_folder_open
import recurringexpensetracker.shared.generated.resources.ic_history
import recurringexpensetracker.shared.generated.resources.ic_password
import recurringexpensetracker.shared.generated.resources.ic_stop_circle
import recurringexpensetracker.shared.generated.resources.save
import recurringexpensetracker.shared.generated.resources.settings_backup_password
import recurringexpensetracker.shared.generated.resources.settings_backup_password_empty
import recurringexpensetracker.shared.generated.resources.settings_backup_password_mismatch
import recurringexpensetracker.shared.generated.resources.settings_backup_password_repeat
import recurringexpensetracker.shared.generated.resources.settings_backup_restore_confirm
import recurringexpensetracker.shared.generated.resources.sync_change_password_text
import recurringexpensetracker.shared.generated.resources.sync_close
import recurringexpensetracker.shared.generated.resources.sync_connect
import recurringexpensetracker.shared.generated.resources.sync_connect_subtitle
import recurringexpensetracker.shared.generated.resources.sync_continue
import recurringexpensetracker.shared.generated.resources.sync_copy_everywhere
import recurringexpensetracker.shared.generated.resources.sync_copy_everywhere_subtitle
import recurringexpensetracker.shared.generated.resources.sync_copy_info
import recurringexpensetracker.shared.generated.resources.sync_copy_only_here
import recurringexpensetracker.shared.generated.resources.sync_copy_only_here_subtitle
import recurringexpensetracker.shared.generated.resources.sync_copy_reason_changes
import recurringexpensetracker.shared.generated.resources.sync_copy_reason_join
import recurringexpensetracker.shared.generated.resources.sync_copy_reason_removal
import recurringexpensetracker.shared.generated.resources.sync_copy_reason_restore
import recurringexpensetracker.shared.generated.resources.sync_copy_restore_text
import recurringexpensetracker.shared.generated.resources.sync_copy_restore_title
import recurringexpensetracker.shared.generated.resources.sync_copy_turns_off
import recurringexpensetracker.shared.generated.resources.sync_guide
import recurringexpensetracker.shared.generated.resources.sync_guide_password
import recurringexpensetracker.shared.generated.resources.sync_guide_subtitle
import recurringexpensetracker.shared.generated.resources.sync_guide_text
import recurringexpensetracker.shared.generated.resources.sync_intro
import recurringexpensetracker.shared.generated.resources.sync_password
import recurringexpensetracker.shared.generated.resources.sync_password_off
import recurringexpensetracker.shared.generated.resources.sync_password_on
import recurringexpensetracker.shared.generated.resources.sync_remove_password
import recurringexpensetracker.shared.generated.resources.sync_safety_copies
import recurringexpensetracker.shared.generated.resources.sync_safety_copies_empty
import recurringexpensetracker.shared.generated.resources.sync_safety_copies_subtitle
import recurringexpensetracker.shared.generated.resources.sync_safety_copy_title
import recurringexpensetracker.shared.generated.resources.sync_set_password_text
import recurringexpensetracker.shared.generated.resources.sync_set_password_title
import recurringexpensetracker.shared.generated.resources.sync_set_up
import recurringexpensetracker.shared.generated.resources.sync_set_up_subtitle
import recurringexpensetracker.shared.generated.resources.sync_stop
import recurringexpensetracker.shared.generated.resources.sync_stop_text
import recurringexpensetracker.shared.generated.resources.sync_without_password

private const val SYNC_FILE_NAME = "recurring-expenses-sync.json"

@Composable
fun SyncScreen(
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    viewModel: SyncViewModel = koinViewModel<SyncViewModel>(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val picker =
        rememberSyncFilePicker(
            onPickExisting = viewModel::onExistingFilePicked,
            onCreateNew = viewModel::onNewFilePicked,
        )
    val currentPicker by rememberUpdatedState(picker)
    val snackbarScope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SyncEvent.PickNewFile -> {
                    currentPicker.createNew(SYNC_FILE_NAME)
                }

                is SyncEvent.ShowMessage -> {
                    val message = event.message.asString()
                    snackbarScope.launch { snackbarHostState.showSnackbar(message) }
                }
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .centeredContent()
                .padding(top = 8.dp, bottom = 16.dp),
    ) {
        if (state == SyncState.Off) {
            SettingsInfoCard {
                Text(text = stringResource(Res.string.sync_intro), style = MaterialTheme.typography.bodyMedium)
            }
            SettingsGroup {
                SettingsClickableElement(
                    title = stringResource(Res.string.sync_set_up),
                    subtitle = stringResource(Res.string.sync_set_up_subtitle),
                    onClick = viewModel::onClickSetUp,
                    icon = Res.drawable.ic_add,
                )
                SettingsClickableElement(
                    title = stringResource(Res.string.sync_connect),
                    subtitle = stringResource(Res.string.sync_connect_subtitle),
                    onClick = picker::chooseExisting,
                    icon = Res.drawable.ic_folder_open,
                )
            }
        } else {
            SyncStatusCard(
                state = state,
                isSyncing = isSyncing,
                onSyncNow = viewModel::onClickSyncNow,
                onJoin = viewModel::onJoin,
                onConfirmRemovals = viewModel::onConfirmRemovals,
                onUndoRemovals = viewModel::onUndoRemovals,
                onChooseFileAgain = picker::chooseExisting,
                onCreateNewFile = viewModel::onClickCreateReplacement,
                onEnterPassword = viewModel::onPasswordEntered,
                onResolveEncryptionRemoved = viewModel::onResolveEncryptionRemoved,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        SettingsGroup {
            (state as? SyncState.Active)?.let { active ->
                SettingsClickableElement(
                    title = stringResource(Res.string.sync_password),
                    // The text for "off" is an explanation, too long for the end of the row.
                    subtitle = if (active.isEncrypted) "" else stringResource(Res.string.sync_password_off),
                    value = if (active.isEncrypted) stringResource(Res.string.sync_password_on) else "",
                    onClick = viewModel::onClickPassword,
                    icon = Res.drawable.ic_password,
                )
                SettingsClickableElement(
                    title = stringResource(Res.string.sync_guide),
                    subtitle = stringResource(Res.string.sync_guide_subtitle),
                    onClick = viewModel::onClickGuide,
                    icon = Res.drawable.ic_devices,
                )
            }
            SettingsClickableElement(
                title = stringResource(Res.string.sync_safety_copies),
                subtitle = stringResource(Res.string.sync_safety_copies_subtitle),
                onClick = viewModel::onClickSafetyCopies,
                icon = Res.drawable.ic_history,
            )
        }
        if (state != SyncState.Off) {
            SettingsGroup {
                SettingsClickableElement(
                    title = stringResource(Res.string.sync_stop),
                    onClick = viewModel::onClickStop,
                    icon = Res.drawable.ic_stop_circle,
                )
            }
        }
    }

    SyncDialogs()
}

@Composable
private fun SyncDialogs(viewModel: SyncViewModel = koinViewModel<SyncViewModel>()) {
    when (val dialog = viewModel.dialog) {
        SyncDialog.SetUpPassword -> {
            NewPasswordDialog(
                title = stringResource(Res.string.sync_set_password_title),
                text = stringResource(Res.string.sync_set_password_text),
                confirmText = stringResource(Res.string.sync_continue),
                withoutText = stringResource(Res.string.sync_without_password),
                onConfirm = viewModel::onSetUpPassword,
                onDismiss = viewModel::onDismissDialog,
            )
        }

        is SyncDialog.ChangePassword -> {
            NewPasswordDialog(
                title = stringResource(Res.string.sync_password),
                text = stringResource(Res.string.sync_change_password_text),
                confirmText = stringResource(Res.string.save),
                withoutText =
                    if (dialog.isEncrypted) stringResource(Res.string.sync_remove_password) else null,
                onConfirm = viewModel::onChangePassword,
                onDismiss = viewModel::onDismissDialog,
            )
        }

        is SyncDialog.Guide -> {
            BackupAlertDialog(
                title = stringResource(Res.string.sync_guide),
                confirmText = stringResource(Res.string.dialog_ok),
                confirmEnabled = true,
                onConfirm = viewModel::onDismissDialog,
                onDismiss = viewModel::onDismissDialog,
                showDismiss = false,
            ) {
                Text(text = stringResource(Res.string.sync_guide_text, dialog.fileName))
                if (dialog.isEncrypted) Text(text = stringResource(Res.string.sync_guide_password))
            }
        }

        is SyncDialog.SafetyCopies -> {
            SafetyCopiesDialog(
                copies = dialog.copies,
                onPick = viewModel::onClickSafetyCopy,
                onDismiss = viewModel::onDismissDialog,
            )
        }

        is SyncDialog.RestoreCopy -> {
            RestoreCopyDialog(
                dialog = dialog,
                onConfirm = { everywhere -> viewModel.onRestoreSafetyCopy(dialog.copy.id, everywhere) },
                onDismiss = viewModel::onDismissDialog,
            )
        }

        SyncDialog.Stop -> {
            BackupAlertDialog(
                title = stringResource(Res.string.sync_stop),
                confirmText = stringResource(Res.string.sync_stop),
                confirmEnabled = true,
                onConfirm = viewModel::onConfirmStop,
                onDismiss = viewModel::onDismissDialog,
            ) {
                Text(text = stringResource(Res.string.sync_stop_text))
            }
        }

        null -> {}
    }
}

/** [onConfirm] receives null if the user chose [withoutText]. */
@Composable
private fun NewPasswordDialog(
    title: String,
    text: String,
    confirmText: String,
    withoutText: String?,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    // Not saveable on purpose, the password would end up in the saved state of the system.
    val passwordState = remember { TextFieldState() }
    val repeatedPasswordState = remember { TextFieldState() }
    var showErrors by remember { mutableStateOf(false) }
    val password = passwordState.text.toString()
    val isEmpty = password.isEmpty()
    val isMismatch = password != repeatedPasswordState.text.toString()

    BackupAlertDialog(
        title = title,
        confirmText = confirmText,
        confirmEnabled = true,
        onConfirm = {
            showErrors = true
            if (!isEmpty && !isMismatch) onConfirm(password)
        },
        onDismiss = onDismiss,
        dismissOnOutside = false,
        extraButton = {
            if (withoutText != null) {
                TextButton(onClick = { onConfirm(null) }) { Text(text = withoutText) }
            }
        },
    ) {
        Text(text = text)
        PasswordField(
            state = passwordState,
            label = stringResource(Res.string.settings_backup_password),
            error =
                if (showErrors && isEmpty) stringResource(Res.string.settings_backup_password_empty) else null,
            imeAction = ImeAction.Next,
        )
        PasswordField(
            state = repeatedPasswordState,
            label = stringResource(Res.string.settings_backup_password_repeat),
            error =
                if (showErrors && isMismatch) {
                    stringResource(Res.string.settings_backup_password_mismatch)
                } else {
                    null
                },
        )
    }
}

@Composable
private fun SafetyCopiesDialog(
    copies: List<SafetyCopyInfo>,
    onPick: (SafetyCopyInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    BackupAlertDialog(
        title = stringResource(Res.string.sync_safety_copy_title),
        confirmText = stringResource(Res.string.sync_close),
        confirmEnabled = true,
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        showDismiss = false,
    ) {
        if (copies.isEmpty()) {
            Text(text = stringResource(Res.string.sync_safety_copies_empty))
        }
        copies.forEach { copy ->
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPick(copy) }
                        .padding(vertical = 8.dp),
            ) {
                Text(text = copy.createdAt.toDisplayString(), style = MaterialTheme.typography.titleSmall)
                Text(text = copyInfoText(copy), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun copyInfoText(copy: SafetyCopyInfo): String {
    val reason =
        when (copy.reason) {
            SafetyCopyReason.JOIN -> Res.string.sync_copy_reason_join
            SafetyCopyReason.REMOVAL -> Res.string.sync_copy_reason_removal
            SafetyCopyReason.RESTORE -> Res.string.sync_copy_reason_restore
            else -> Res.string.sync_copy_reason_changes
        }
    return stringResource(Res.string.sync_copy_info, stringResource(reason), copy.expenseCount)
}

@Composable
private fun RestoreCopyDialog(
    dialog: SyncDialog.RestoreCopy,
    onConfirm: (everywhere: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var everywhere by remember { mutableStateOf(dialog.canRestoreEverywhere) }
    BackupAlertDialog(
        title = stringResource(Res.string.sync_copy_restore_title),
        confirmText = stringResource(Res.string.settings_backup_restore_confirm),
        confirmEnabled = true,
        onConfirm = { onConfirm(everywhere) },
        onDismiss = onDismiss,
        dismissOnOutside = false,
    ) {
        Column {
            Text(text = dialog.copy.createdAt.toDisplayString(), style = MaterialTheme.typography.titleSmall)
            Text(text = copyInfoText(dialog.copy))
        }
        Text(text = stringResource(Res.string.sync_copy_restore_text))
        if (dialog.canRestoreEverywhere) {
            RadioOption(
                title = stringResource(Res.string.sync_copy_everywhere),
                subtitle = stringResource(Res.string.sync_copy_everywhere_subtitle),
                isSelected = everywhere,
                onSelect = { everywhere = true },
            )
            RadioOption(
                title = stringResource(Res.string.sync_copy_only_here),
                subtitle = stringResource(Res.string.sync_copy_only_here_subtitle),
                isSelected = !everywhere,
                onSelect = { everywhere = false },
            )
        } else if (dialog.syncIsOn) {
            Text(text = stringResource(Res.string.sync_copy_turns_off))
        }
    }
}
