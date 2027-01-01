package de.dbauer.expensetracker.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.archive
import recurringexpensetracker.shared.generated.resources.cancel
import recurringexpensetracker.shared.generated.resources.delete
import recurringexpensetracker.shared.generated.resources.edit_expense_delete_dialog_text
import recurringexpensetracker.shared.generated.resources.edit_expense_title
import recurringexpensetracker.shared.generated.resources.expense_duplicate
import recurringexpensetracker.shared.generated.resources.ic_archive
import recurringexpensetracker.shared.generated.resources.ic_content_copy
import recurringexpensetracker.shared.generated.resources.ic_delete
import recurringexpensetracker.shared.generated.resources.ic_edit
import recurringexpensetracker.shared.generated.resources.ic_unarchive
import recurringexpensetracker.shared.generated.resources.unarchive

/** The options shown after a long press on an expense. Every option also dismisses the dialog. */
@Composable
fun ExpenseOptionsDialog(
    expense: RecurringExpenseData,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onArchiveChange: () -> Unit,
    onDelete: () -> Unit,
) {
    val isArchived = expense.archivedDate != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = expense.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                ExpenseOption(
                    icon = Res.drawable.ic_edit,
                    text = stringResource(Res.string.edit_expense_title),
                    onClick = {
                        onDismiss()
                        onEdit()
                    },
                )
                ExpenseOption(
                    icon = Res.drawable.ic_content_copy,
                    text = stringResource(Res.string.expense_duplicate),
                    onClick = {
                        onDismiss()
                        onDuplicate()
                    },
                )
                ExpenseOption(
                    icon = if (isArchived) Res.drawable.ic_unarchive else Res.drawable.ic_archive,
                    text = stringResource(if (isArchived) Res.string.unarchive else Res.string.archive),
                    onClick = {
                        onDismiss()
                        onArchiveChange()
                    },
                )
                ExpenseOption(
                    icon = Res.drawable.ic_delete,
                    text = stringResource(Res.string.delete),
                    onClick = {
                        onDismiss()
                        onDelete()
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(Res.string.cancel))
            }
        },
    )
}

@Composable
private fun ExpenseOption(
    icon: DrawableResource,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .heightIn(min = 48.dp),
    ) {
        Icon(painter = painterResource(icon), contentDescription = null)
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun DeleteExpenseDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Text(text = stringResource(Res.string.edit_expense_delete_dialog_text))
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
            ) {
                Text(text = stringResource(Res.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(Res.string.cancel))
            }
        },
    )
}
