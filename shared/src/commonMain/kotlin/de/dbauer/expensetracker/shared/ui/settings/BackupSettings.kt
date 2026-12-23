package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.dbauer.expensetracker.shared.asString
import de.dbauer.expensetracker.shared.model.backup.RestorableBackup
import de.dbauer.expensetracker.shared.model.backup.rememberBackupSourcePicker
import de.dbauer.expensetracker.shared.model.backup.rememberBackupTargetPicker
import de.dbauer.expensetracker.shared.toLocaleString
import de.dbauer.expensetracker.shared.viewmodel.BackupDialog
import de.dbauer.expensetracker.shared.viewmodel.BackupEvent
import de.dbauer.expensetracker.shared.viewmodel.BackupViewModel
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.cancel
import recurringexpensetracker.shared.generated.resources.dialog_ok
import recurringexpensetracker.shared.generated.resources.save
import recurringexpensetracker.shared.generated.resources.settings_backup
import recurringexpensetracker.shared.generated.resources.settings_backup_change_password
import recurringexpensetracker.shared.generated.resources.settings_backup_create
import recurringexpensetracker.shared.generated.resources.settings_backup_encrypt
import recurringexpensetracker.shared.generated.resources.settings_backup_encrypt_subtitle
import recurringexpensetracker.shared.generated.resources.settings_backup_enter_password_text
import recurringexpensetracker.shared.generated.resources.settings_backup_enter_password_title
import recurringexpensetracker.shared.generated.resources.settings_backup_hide_password_content_desc
import recurringexpensetracker.shared.generated.resources.settings_backup_password
import recurringexpensetracker.shared.generated.resources.settings_backup_password_empty
import recurringexpensetracker.shared.generated.resources.settings_backup_password_lost
import recurringexpensetracker.shared.generated.resources.settings_backup_password_mismatch
import recurringexpensetracker.shared.generated.resources.settings_backup_password_not_changed
import recurringexpensetracker.shared.generated.resources.settings_backup_password_repeat
import recurringexpensetracker.shared.generated.resources.settings_backup_password_use_for_new
import recurringexpensetracker.shared.generated.resources.settings_backup_password_warning
import recurringexpensetracker.shared.generated.resources.settings_backup_password_wrong
import recurringexpensetracker.shared.generated.resources.settings_backup_restore
import recurringexpensetracker.shared.generated.resources.settings_backup_restore_confirm
import recurringexpensetracker.shared.generated.resources.settings_backup_restore_created
import recurringexpensetracker.shared.generated.resources.settings_backup_restore_expenses
import recurringexpensetracker.shared.generated.resources.settings_backup_restore_sync_off
import recurringexpensetracker.shared.generated.resources.settings_backup_restore_title
import recurringexpensetracker.shared.generated.resources.settings_backup_restore_warning
import recurringexpensetracker.shared.generated.resources.settings_backup_restore_warning_without_settings
import recurringexpensetracker.shared.generated.resources.settings_backup_set_password_title
import recurringexpensetracker.shared.generated.resources.settings_backup_show_password_content_desc

@Composable
fun ColumnScope.BackupSettings(
    snackbarHostState: SnackbarHostState,
    viewModel: BackupViewModel = koinViewModel<BackupViewModel>(),
) {
    val isEncryptionEnabled by viewModel.isEncryptionEnabled.collectAsState(false)
    val targetPicker = rememberBackupTargetPicker(viewModel::onTargetPicked)
    val sourcePicker = rememberBackupSourcePicker(viewModel::onSourcePicked)
    val currentTargetPicker by rememberUpdatedState(targetPicker)
    val snackbarScope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BackupEvent.PickTarget -> {
                    currentTargetPicker.launch(event.fileName)
                }

                is BackupEvent.ShowMessage -> {
                    val message = event.message.asString()
                    snackbarScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(message)
                    }
                }
            }
        }
    }

    SettingsHeaderElement(header = Res.string.settings_backup)
    SettingsClickableElement(
        title = stringResource(Res.string.settings_backup_create),
        onClick = { viewModel.onClickCreate() },
        icon = Icons.Rounded.Backup,
    )
    SettingsClickableElement(
        title = stringResource(Res.string.settings_backup_restore),
        onClick = sourcePicker::launch,
        icon = Icons.Rounded.Restore,
    )
    SettingsClickableElementWithToggle(
        title = stringResource(Res.string.settings_backup_encrypt),
        subtitle = stringResource(Res.string.settings_backup_encrypt_subtitle),
        checked = isEncryptionEnabled,
        onCheckedChange = viewModel::onEncryptionChange,
        icon = Icons.Rounded.Lock,
    )
    AnimatedVisibility(isEncryptionEnabled) {
        SettingsClickableElement(
            title = stringResource(Res.string.settings_backup_change_password),
            onClick = viewModel::onClickChangePassword,
            icon = Icons.Rounded.Password,
        )
    }

    when (val dialog = viewModel.dialog) {
        is BackupDialog.SetPassword -> {
            SetPasswordDialog(
                savedPasswordLost = dialog.savedPasswordLost,
                saveFailed = dialog.saveFailed,
                isBusy = viewModel.isBusy,
                onConfirm = { viewModel.onPasswordSet(it) },
                onDismiss = viewModel::onDismissDialog,
            )
        }

        is BackupDialog.EnterPassword -> {
            EnterPasswordDialog(
                isWrong = dialog.isWrong,
                savePasswordByDefault = dialog.savePasswordByDefault,
                isBusy = viewModel.isBusy,
                onConfirm = viewModel::onPasswordEntered,
                onDismiss = viewModel::onDismissDialog,
            )
        }

        is BackupDialog.ConfirmRestore -> {
            ConfirmRestoreDialog(
                backup = dialog.backup,
                turnsSyncOff = viewModel.restoreTurnsSyncOff,
                onConfirm = { viewModel.onConfirmRestore(dialog.backup) },
                onDismiss = viewModel::onDismissDialog,
            )
        }

        null -> {}
    }
}

@Composable
private fun SetPasswordDialog(
    savedPasswordLost: Boolean,
    saveFailed: Boolean,
    isBusy: Boolean,
    onConfirm: (String) -> Unit,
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
        title = stringResource(Res.string.settings_backup_set_password_title),
        confirmText = stringResource(Res.string.save),
        confirmEnabled = !isBusy,
        onConfirm = {
            showErrors = true
            if (!isEmpty && !isMismatch) onConfirm(password)
        },
        onDismiss = onDismiss,
    ) {
        if (saveFailed) {
            Text(
                text = stringResource(Res.string.settings_backup_password_not_changed),
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (savedPasswordLost) {
            Text(
                text = stringResource(Res.string.settings_backup_password_lost),
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(text = stringResource(Res.string.settings_backup_password_warning))
        PasswordField(
            state = passwordState,
            label = stringResource(Res.string.settings_backup_password),
            error =
                if (showErrors && isEmpty) {
                    stringResource(Res.string.settings_backup_password_empty)
                } else {
                    null
                },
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
private fun EnterPasswordDialog(
    isWrong: Boolean,
    savePasswordByDefault: Boolean,
    isBusy: Boolean,
    onConfirm: (password: String, useForNewBackups: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val passwordState = remember { TextFieldState() }
    val password = passwordState.text.toString()
    var useForNewBackups by remember { mutableStateOf(savePasswordByDefault) }

    BackupAlertDialog(
        title = stringResource(Res.string.settings_backup_enter_password_title),
        confirmText = stringResource(Res.string.dialog_ok),
        confirmEnabled = !isBusy && password.isNotEmpty(),
        onConfirm = { onConfirm(password, useForNewBackups) },
        onDismiss = onDismiss,
    ) {
        Text(text = stringResource(Res.string.settings_backup_enter_password_text))
        PasswordField(
            state = passwordState,
            label = stringResource(Res.string.settings_backup_password),
            error = if (isWrong) stringResource(Res.string.settings_backup_password_wrong) else null,
        )
        DialogCheckbox(
            text = stringResource(Res.string.settings_backup_password_use_for_new),
            checked = useForNewBackups,
            onClick = { useForNewBackups = !useForNewBackups },
        )
    }
}

@Composable
private fun ConfirmRestoreDialog(
    backup: RestorableBackup,
    turnsSyncOff: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackupAlertDialog(
        title = stringResource(Res.string.settings_backup_restore_title),
        confirmText = stringResource(Res.string.settings_backup_restore_confirm),
        confirmEnabled = true,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    ) {
        backup.createdAt?.let { createdAt ->
            // toLocaleString() formats the day in UTC, so pass on the local day as such.
            val localDay = createdAt.toLocalDateTime(TimeZone.currentSystemDefault()).date
            Text(
                text =
                    stringResource(
                        Res.string.settings_backup_restore_created,
                        localDay.atStartOfDayIn(TimeZone.UTC).toLocaleString(),
                    ),
            )
        }
        Text(text = stringResource(Res.string.settings_backup_restore_expenses, backup.expenseCount))
        Text(
            text =
                stringResource(
                    if (backup.includesSettings) {
                        Res.string.settings_backup_restore_warning
                    } else {
                        Res.string.settings_backup_restore_warning_without_settings
                    },
                ),
        )
        if (turnsSyncOff) Text(text = stringResource(Res.string.settings_backup_restore_sync_off))
    }
}

@Composable
internal fun BackupAlertDialog(
    title: String,
    confirmText: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    showDismiss: Boolean = true,
    /** False if only the buttons close the dialog, not the back button or a tap next to it. */
    dismissOnOutside: Boolean = true,
    /** Shown between the other two buttons. */
    extraButton: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                dismissOnBackPress = dismissOnOutside,
                dismissOnClickOutside = dismissOnOutside,
            ),
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                content()
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(text = confirmText)
            }
        },
        dismissButton = {
            if (showDismiss) {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(Res.string.cancel))
                }
            }
            extraButton()
        },
    )
}

@Composable
internal fun PasswordField(
    state: TextFieldState,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
) {
    var isVisible by remember { mutableStateOf(false) }
    SecureTextField(
        state = state,
        label = { Text(text = label) },
        isError = error != null,
        supportingText = error?.let { { Text(text = it) } },
        textObfuscationMode =
            if (isVisible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        trailingIcon = {
            IconButton(onClick = { isVisible = !isVisible }) {
                Icon(
                    imageVector =
                        if (isVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription =
                        stringResource(
                            if (isVisible) {
                                Res.string.settings_backup_hide_password_content_desc
                            } else {
                                Res.string.settings_backup_show_password_content_desc
                            },
                        ),
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}
