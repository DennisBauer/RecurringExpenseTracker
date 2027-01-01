package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.cancel
import recurringexpensetracker.shared.generated.resources.details_reminders
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_add_reminder
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_add_reminder_content_desc
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_get_notified
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_remove_reminder_content_desc
import recurringexpensetracker.shared.generated.resources.edit_expense_reminder_days
import recurringexpensetracker.shared.generated.resources.edit_expense_reminder_duplicate
import recurringexpensetracker.shared.generated.resources.ic_add
import recurringexpensetracker.shared.generated.resources.ic_close
import recurringexpensetracker.shared.generated.resources.ic_notifications

@Composable
fun MultipleRemindersOption(
    expenseNotificationEnabledGlobally: Boolean,
    notifyForExpense: Boolean,
    onNotifyForExpenseChange: (Boolean) -> Unit,
    reminders: List<Reminder>,
    onAddReminder: (Int) -> Unit,
    onRemoveReminder: (id: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isAddDialogOpen by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier) {
        SwitchRow(
            icon = Res.drawable.ic_notifications,
            label = stringResource(Res.string.details_reminders),
            checked = expenseNotificationEnabledGlobally && notifyForExpense,
            onCheckedChange = onNotifyForExpenseChange,
            enabled = expenseNotificationEnabledGlobally,
        )
        // Aligned with the text of the row above.
        val contentModifier = Modifier.padding(start = 36.dp)
        if (!expenseNotificationEnabledGlobally) {
            Text(
                text = stringResource(Res.string.edit_expense_notification_get_notified),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = contentModifier.padding(bottom = 8.dp),
            )
        } else if (notifyForExpense) {
            Text(
                text = stringResource(Res.string.edit_expense_reminder_days),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = contentModifier,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = contentModifier,
            ) {
                reminders.sortedBy { it.daysBeforePayment }.forEach { reminder ->
                    key(reminder.id) {
                        InputChip(
                            selected = false,
                            onClick = { onRemoveReminder(reminder.id) },
                            label = { Text(text = reminder.daysBeforePayment.toString()) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            trailingIcon = {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_close),
                                    contentDescription =
                                        stringResource(
                                            Res.string.edit_expense_notification_remove_reminder_content_desc,
                                        ),
                                    modifier = Modifier.size(AssistChipDefaults.IconSize),
                                )
                            },
                        )
                    }
                }
                AssistChip(
                    onClick = { isAddDialogOpen = true },
                    label = { Text(text = stringResource(Res.string.edit_expense_notification_add_reminder)) },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    leadingIcon = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(AssistChipDefaults.IconSize),
                        )
                    },
                )
            }
        }
    }
    if (isAddDialogOpen) {
        AddReminderDialog(
            existingDays = reminders.map { it.daysBeforePayment },
            onAddReminder = onAddReminder,
            onDismiss = { isAddDialogOpen = false },
        )
    }
}

@Composable
private fun AddReminderDialog(
    existingDays: List<Int>,
    onAddReminder: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var daysInput by rememberSaveable { mutableStateOf("") }
    val days = daysInput.toIntOrNull()
    val isDuplicate = days in existingDays
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val addReminder = {
        if (days != null && !isDuplicate) {
            onAddReminder(days)
            onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(Res.string.edit_expense_notification_add_reminder_content_desc)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(Res.string.edit_expense_reminder_days))
                ExpenseTextField(
                    value = daysInput,
                    onValueChange = { if (it.matches(reminderDaysRegex)) daysInput = it },
                    placeholder = "",
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions = KeyboardActions(onDone = { addReminder() }),
                    singleLine = true,
                    isError = isDuplicate,
                    errorText = stringResource(Res.string.edit_expense_reminder_duplicate),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = addReminder, enabled = days != null && !isDuplicate) {
                Text(text = stringResource(Res.string.edit_expense_notification_add_reminder))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(Res.string.cancel))
            }
        },
        modifier = modifier,
    )
}

private val reminderDaysRegex = Regex("\\d{0,2}")

@Composable
@Preview
private fun MultipleRemindersOptionPreview() {
    ExpenseTrackerThemePreview {
        Surface {
            MultipleRemindersOption(
                expenseNotificationEnabledGlobally = true,
                notifyForExpense = true,
                onNotifyForExpenseChange = {},
                reminders = listOf(Reminder(1, 1), Reminder(2, 3), Reminder(3, 7)),
                onAddReminder = {},
                onRemoveReminder = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
