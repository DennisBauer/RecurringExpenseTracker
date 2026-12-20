package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.ReminderInput
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_add_reminder
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_add_reminder_content_desc
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_days_before_payment
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_get_notified
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_remove_reminder_content_desc
import recurringexpensetracker.shared.generated.resources.settings_notifications_upcoming

@Composable
fun MultipleRemindersOption(
    expenseNotificationEnabledGlobally: Boolean,
    notifyForExpense: Boolean,
    onNotifyForExpenseChange: (Boolean) -> Unit,
    reminders: List<ReminderInput>,
    onAddReminder: (Int) -> Unit,
    onUpdateReminder: (id: Int, daysInput: String) -> Unit,
    onRemoveReminder: (id: Int) -> Unit,
    isReminderInvalid: (id: Int) -> Boolean,
    isNewReminderDuplicate: (Int) -> Boolean,
    modifier: Modifier = Modifier,
) {
    var newReminderDays by remember { mutableStateOf("") }

    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.sizeIn(minHeight = 64.dp),
        ) {
            Text(
                text = stringResource(Res.string.settings_notifications_upcoming),
                style = MaterialTheme.typography.bodyLarge,
                modifier =
                    Modifier
                        .padding(vertical = 8.dp)
                        .weight(1f),
            )
            Switch(
                enabled = expenseNotificationEnabledGlobally,
                checked = expenseNotificationEnabledGlobally && notifyForExpense,
                onCheckedChange = onNotifyForExpenseChange,
            )
        }

        if (expenseNotificationEnabledGlobally) {
            if (notifyForExpense) {
                // Display existing reminders
                reminders.forEach { reminder ->
                    key(reminder.id) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReminderDaysTextField(
                                days = reminder.daysInput,
                                onDaysChange = { onUpdateReminder(reminder.id, it) },
                                isError = isReminderInvalid(reminder.id),
                                modifier = Modifier.weight(1f),
                            )

                            IconButton(
                                onClick = { onRemoveReminder(reminder.id) },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription =
                                        stringResource(
                                            Res.string.edit_expense_notification_remove_reminder_content_desc,
                                        ),
                                )
                            }
                        }
                    }
                }

                // Add new reminder section
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val isNewDuplicate =
                        newReminderDays.toIntOrNull()?.let { days ->
                            isNewReminderDuplicate(days)
                        } ?: false

                    ReminderDaysTextField(
                        days = newReminderDays,
                        onDaysChange = { newReminderDays = it },
                        isError = isNewDuplicate,
                        modifier = Modifier.weight(1f),
                    )

                    OutlinedButton(
                        onClick = {
                            newReminderDays.toIntOrNull()?.let { days ->
                                onAddReminder(days)
                                newReminderDays = ""
                            }
                        },
                        enabled = newReminderDays.toIntOrNull() != null && !isNewDuplicate,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription =
                                stringResource(
                                    Res.string.edit_expense_notification_add_reminder_content_desc,
                                ),
                        )
                        Text(
                            text = stringResource(Res.string.edit_expense_notification_add_reminder),
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
        } else {
            Text(
                text = stringResource(Res.string.edit_expense_notification_get_notified),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun ReminderDaysTextField(
    days: String,
    onDaysChange: (String) -> Unit,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    val format = stringResource(Res.string.edit_expense_notification_days_before_payment)
    val prefix = format.substringBefore(DAYS_PLACEHOLDER)
    val suffix = format.substringAfter(DAYS_PLACEHOLDER, missingDelimiterValue = "")

    ExpenseTextField(
        value = days,
        onValueChange = { if (it.matches(reminderDaysRegex)) onDaysChange(it) },
        placeholder = "",
        prefix = { if (days.isNotEmpty()) Text(text = prefix) },
        suffix = { if (days.isNotEmpty()) Text(text = suffix) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        isError = isError,
        modifier = modifier,
    )
}

private const val DAYS_PLACEHOLDER = "%1\$s"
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
                reminders =
                    listOf(
                        ReminderInput(id = 1, daysInput = "1"),
                        ReminderInput(id = 2, daysInput = "3"),
                        ReminderInput(id = 3, daysInput = "7"),
                    ),
                onAddReminder = {},
                onUpdateReminder = { _, _ -> },
                onRemoveReminder = {},
                isReminderInvalid = { false },
                isNewReminderDuplicate = { false },
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
