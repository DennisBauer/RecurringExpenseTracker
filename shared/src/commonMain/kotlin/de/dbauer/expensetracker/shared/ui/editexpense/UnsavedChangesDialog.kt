package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.cancel
import recurringexpensetracker.shared.generated.resources.discard
import recurringexpensetracker.shared.generated.resources.edit_expense_unsaved_changes_dialog_text
import recurringexpensetracker.shared.generated.resources.edit_expense_unsaved_changes_dialog_title

@Composable
internal fun UnsavedChangesDialog(
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(Res.string.edit_expense_unsaved_changes_dialog_title))
        },
        text = {
            Text(text = stringResource(Res.string.edit_expense_unsaved_changes_dialog_text))
        },
        confirmButton = {
            TextButton(onClick = onDiscard) {
                Text(text = stringResource(Res.string.discard))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(Res.string.cancel))
            }
        },
    )
}
