package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.model.sync.JoinChoice
import de.dbauer.expensetracker.shared.model.sync.SyncError
import de.dbauer.expensetracker.shared.model.sync.SyncState
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.ic_check_circle
import recurringexpensetracker.shared.generated.resources.ic_error_outline
import recurringexpensetracker.shared.generated.resources.ic_info
import recurringexpensetracker.shared.generated.resources.ic_sync
import recurringexpensetracker.shared.generated.resources.settings_backup_password
import recurringexpensetracker.shared.generated.resources.settings_backup_password_wrong
import recurringexpensetracker.shared.generated.resources.sync_choose_file_again
import recurringexpensetracker.shared.generated.resources.sync_confirm_apply
import recurringexpensetracker.shared.generated.resources.sync_confirm_hint
import recurringexpensetracker.shared.generated.resources.sync_confirm_keep
import recurringexpensetracker.shared.generated.resources.sync_confirm_text
import recurringexpensetracker.shared.generated.resources.sync_confirm_title
import recurringexpensetracker.shared.generated.resources.sync_continue
import recurringexpensetracker.shared.generated.resources.sync_continue_without_password
import recurringexpensetracker.shared.generated.resources.sync_create_new_file
import recurringexpensetracker.shared.generated.resources.sync_in_progress
import recurringexpensetracker.shared.generated.resources.sync_join_merge
import recurringexpensetracker.shared.generated.resources.sync_join_merge_subtitle
import recurringexpensetracker.shared.generated.resources.sync_join_overwrite
import recurringexpensetracker.shared.generated.resources.sync_join_overwrite_subtitle
import recurringexpensetracker.shared.generated.resources.sync_join_replace
import recurringexpensetracker.shared.generated.resources.sync_join_replace_subtitle
import recurringexpensetracker.shared.generated.resources.sync_join_text
import recurringexpensetracker.shared.generated.resources.sync_join_title
import recurringexpensetracker.shared.generated.resources.sync_keep_password
import recurringexpensetracker.shared.generated.resources.sync_now
import recurringexpensetracker.shared.generated.resources.sync_password_removed_text
import recurringexpensetracker.shared.generated.resources.sync_password_removed_title
import recurringexpensetracker.shared.generated.resources.sync_password_text
import recurringexpensetracker.shared.generated.resources.sync_password_title
import recurringexpensetracker.shared.generated.resources.sync_paused
import recurringexpensetracker.shared.generated.resources.sync_try_again
import recurringexpensetracker.shared.generated.resources.sync_up_to_date
import kotlin.time.Instant

/** Shows how syncing is going and, if it waits for the user, what they can do about it. */
@Composable
internal fun SyncStatusCard(
    state: SyncState,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onJoin: (JoinChoice) -> Unit,
    onConfirmRemovals: () -> Unit,
    onUndoRemovals: () -> Unit,
    onChooseFileAgain: () -> Unit,
    onCreateNewFile: () -> Unit,
    onEnterPassword: (String) -> Unit,
    onResolveEncryptionRemoved: (keepPassword: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors =
        if (state.isProblem && !isSyncing) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        } else {
            CardDefaults.cardColors()
        }
    Card(colors = colors, modifier = modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            CardTitle(state, isSyncing)
            when (state) {
                SyncState.Off -> {}

                is SyncState.Active -> {
                    Column {
                        Text(text = state.fileName, style = MaterialTheme.typography.bodyMedium)
                        state.lastSyncAt?.let {
                            Text(text = lastSyncedText(it), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    CardButtons {
                        Button(onClick = onSyncNow, enabled = !isSyncing) {
                            Text(text = stringResource(Res.string.sync_now))
                        }
                    }
                }

                is SyncState.NeedsJoinChoice -> {
                    JoinContent(state, isSyncing, onJoin)
                }

                is SyncState.NeedsConfirmation -> {
                    Text(
                        text =
                            stringResource(
                                Res.string.sync_confirm_text,
                                state.removedExpenseCount,
                                state.localExpenseCount,
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(Res.string.sync_confirm_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    CardButtons {
                        SecondaryButton(
                            text = stringResource(Res.string.sync_confirm_apply),
                            onClick = onConfirmRemovals,
                            enabled = !isSyncing,
                        )
                        Button(onClick = onUndoRemovals, enabled = !isSyncing) {
                            Text(text = stringResource(Res.string.sync_confirm_keep))
                        }
                    }
                }

                is SyncState.NeedsPassword -> {
                    PasswordContent(state, isSyncing, onEnterPassword)
                }

                SyncState.EncryptionRemoved -> {
                    Text(
                        text = stringResource(Res.string.sync_password_removed_text),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    CardButtons {
                        SecondaryButton(
                            text = stringResource(Res.string.sync_continue_without_password),
                            onClick = { onResolveEncryptionRemoved(false) },
                            enabled = !isSyncing,
                        )
                        Button(onClick = { onResolveEncryptionRemoved(true) }, enabled = !isSyncing) {
                            Text(text = stringResource(Res.string.sync_keep_password))
                        }
                    }
                }

                is SyncState.Failed -> {
                    state.problemMessage()?.let {
                        Text(text = stringResource(it), style = MaterialTheme.typography.bodyMedium)
                    }
                    FailedButtons(state.error, isSyncing, onSyncNow, onChooseFileAgain, onCreateNewFile)
                }
            }
        }
    }
}

@Composable
private fun FailedButtons(
    error: SyncError,
    isSyncing: Boolean,
    onTryAgain: () -> Unit,
    onChooseFileAgain: () -> Unit,
    onCreateNewFile: () -> Unit,
) {
    val fileIsUnusable =
        when (error) {
            SyncError.FileMissing, SyncError.AccessDenied, SyncError.Invalid -> true
            SyncError.Unreadable, SyncError.TooNew, SyncError.WriteFailed -> false
        }
    CardButtons {
        if (fileIsUnusable) {
            SecondaryButton(
                text = stringResource(Res.string.sync_create_new_file),
                onClick = onCreateNewFile,
                enabled = !isSyncing,
            )
        }
        // Without access only picking the file again helps.
        if (error != SyncError.AccessDenied) {
            SecondaryButton(
                text = stringResource(Res.string.sync_try_again),
                onClick = onTryAgain,
                enabled = !isSyncing,
            )
        }
        if (fileIsUnusable || error == SyncError.WriteFailed) {
            Button(onClick = onChooseFileAgain, enabled = !isSyncing) {
                Text(text = stringResource(Res.string.sync_choose_file_again))
            }
        }
    }
}

/** Joining and entering the password are normal steps when connecting to a file, not problems. */
private val SyncState.isProblem: Boolean
    get() =
        when (this) {
            SyncState.Off, is SyncState.Active, is SyncState.NeedsJoinChoice, is SyncState.NeedsPassword -> false
            is SyncState.NeedsConfirmation, SyncState.EncryptionRemoved, is SyncState.Failed -> true
        }

@Composable
private fun CardTitle(
    state: SyncState,
    isSyncing: Boolean,
) {
    val isActive = state is SyncState.Active
    val title =
        when {
            isSyncing -> Res.string.sync_in_progress
            isActive -> Res.string.sync_up_to_date
            state is SyncState.NeedsJoinChoice -> Res.string.sync_join_title
            state is SyncState.NeedsConfirmation -> Res.string.sync_confirm_title
            state is SyncState.NeedsPassword -> Res.string.sync_password_title
            state == SyncState.EncryptionRemoved -> Res.string.sync_password_removed_title
            else -> Res.string.sync_paused
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter =
                painterResource(
                    when {
                        isSyncing -> Res.drawable.ic_sync
                        isActive -> Res.drawable.ic_check_circle
                        state.isProblem -> Res.drawable.ic_error_outline
                        else -> Res.drawable.ic_info
                    },
                ),
            contentDescription = null,
            tint =
                if (state.isProblem && !isSyncing) {
                    LocalContentColor.current
                } else {
                    MaterialTheme.colorScheme.primary
                },
        )
        Text(text = stringResource(title), style = MaterialTheme.typography.titleMedium)
    }
}

/** In the color of the text, so that it is visible on the red card as well. */
@Composable
private fun SecondaryButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val color = LocalContentColor.current
    val borderColor = if (enabled) color.copy(alpha = 0.5f) else color.copy(alpha = 0.12f)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Text(text = text)
    }
}

@Composable
private fun CardButtons(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        modifier = Modifier.fillMaxWidth(),
    ) {
        content()
    }
}

@Composable
private fun ColumnScope.JoinContent(
    state: SyncState.NeedsJoinChoice,
    isSyncing: Boolean,
    onJoin: (JoinChoice) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(JoinChoice.Merge) }
    Text(
        text = stringResource(Res.string.sync_join_text, state.fileExpenseCount, state.localExpenseCount),
        style = MaterialTheme.typography.bodyMedium,
    )
    JoinChoice.entries.forEach { choice ->
        val (title, subtitle) =
            when (choice) {
                JoinChoice.Merge -> {
                    Res.string.sync_join_merge to Res.string.sync_join_merge_subtitle
                }

                JoinChoice.ReplaceThisDevice -> {
                    Res.string.sync_join_replace to Res.string.sync_join_replace_subtitle
                }

                JoinChoice.OverwriteFile -> {
                    Res.string.sync_join_overwrite to Res.string.sync_join_overwrite_subtitle
                }
            }
        RadioOption(
            title = stringResource(title),
            subtitle = stringResource(subtitle),
            isSelected = choice == selected,
            onSelect = { selected = choice },
        )
    }
    CardButtons {
        Button(onClick = { onJoin(selected) }, enabled = !isSyncing) {
            Text(text = stringResource(Res.string.sync_continue))
        }
    }
}

@Composable
private fun ColumnScope.PasswordContent(
    state: SyncState.NeedsPassword,
    isSyncing: Boolean,
    onEnterPassword: (String) -> Unit,
) {
    // Not saveable on purpose, the password would end up in the saved state of the system.
    val passwordState = remember { TextFieldState() }
    val password = passwordState.text.toString()
    Text(
        text = stringResource(Res.string.sync_password_text),
        style = MaterialTheme.typography.bodyMedium,
    )
    PasswordField(
        state = passwordState,
        label = stringResource(Res.string.settings_backup_password),
        error = if (state.wasWrong) stringResource(Res.string.settings_backup_password_wrong) else null,
    )
    CardButtons {
        Button(onClick = { onEnterPassword(password) }, enabled = !isSyncing && password.isNotEmpty()) {
            Text(text = stringResource(Res.string.sync_continue))
        }
    }
}

@Composable
internal fun RadioOption(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect),
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Column {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Preview(heightDp = 2700)
@Composable
private fun SyncStatusCardPreview() {
    SyncStatusCardPreviewContent(ThemeMode.Light)
}

@Preview(heightDp = 2700)
@Composable
private fun SyncStatusCardDarkPreview() {
    SyncStatusCardPreviewContent(ThemeMode.Dark)
}

@Preview(heightDp = 2900, locale = "de")
@Composable
private fun SyncStatusCardGermanPreview() {
    SyncStatusCardPreviewContent(ThemeMode.Light)
}

@Preview(heightDp = 6000, fontScale = 2f)
@Composable
private fun SyncStatusCardLargeFontPreview() {
    SyncStatusCardPreviewContent(ThemeMode.Light)
}

/** All states below each other. */
@Composable
private fun SyncStatusCardPreviewContent(themeMode: ThemeMode) {
    val lastSyncAt = Instant.fromEpochSeconds(1_798_384_740)
    val states =
        listOf(
            SyncState.Active("recurring-expenses-sync.json", lastSyncAt, isEncrypted = true),
            SyncState
                .NeedsJoinChoice("recurring-expenses-sync.json", fileExpenseCount = 12, localExpenseCount = 8),
            SyncState.NeedsPassword(wasWrong = true),
            SyncState.NeedsConfirmation(removedExpenseCount = 7, localExpenseCount = 12),
            SyncState.EncryptionRemoved,
        ) + SyncError.entries.map { SyncState.Failed(it, lastSyncAt) }
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                states.forEach { state ->
                    SyncStatusCard(
                        state = state,
                        isSyncing = false,
                        onSyncNow = {},
                        onJoin = {},
                        onConfirmRemovals = {},
                        onUndoRemovals = {},
                        onChooseFileAgain = {},
                        onCreateNewFile = {},
                        onEnterPassword = {},
                        onResolveEncryptionRemoved = {},
                    )
                }
            }
        }
    }
}
