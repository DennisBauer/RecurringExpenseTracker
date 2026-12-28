package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurrencePreset
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_custom
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_every
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_quarterly
import recurringexpensetracker.shared.generated.resources.home_summary_monthly
import recurringexpensetracker.shared.generated.resources.home_summary_weekly
import recurringexpensetracker.shared.generated.resources.home_summary_yearly

@Composable
fun RecurrenceOption(
    selectedPreset: RecurrencePreset,
    onSelectPreset: (RecurrencePreset) -> Unit,
    everyXRecurrence: String,
    onEveryXRecurrenceChange: (String) -> Unit,
    everyXRecurrenceInputError: Boolean,
    selectedRecurrence: Recurrence,
    onSelectRecurrence: (Recurrence) -> Unit,
    onDone: KeyboardActionScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(Res.string.edit_expense_recurrence),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecurrencePreset.entries.forEach { preset ->
                val isSelected = preset == selectedPreset
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(text = preset.label()) },
                    leadingIcon =
                        if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            }
                        } else {
                            null
                        },
                    // The default colors are hard to see on a card.
                    border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                )
            }
        }
        if (selectedPreset == RecurrencePreset.Custom) {
            CustomRecurrence(
                everyXRecurrence = everyXRecurrence,
                onEveryXRecurrenceChange = onEveryXRecurrenceChange,
                everyXRecurrenceInputError = everyXRecurrenceInputError,
                selectedRecurrence = selectedRecurrence,
                onSelectRecurrence = onSelectRecurrence,
                onDone = onDone,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomRecurrence(
    everyXRecurrence: String,
    onEveryXRecurrenceChange: (String) -> Unit,
    everyXRecurrenceInputError: Boolean,
    selectedRecurrence: Recurrence,
    onSelectRecurrence: (Recurrence) -> Unit,
    onDone: KeyboardActionScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // By baseline, as an error text makes the text field higher.
            Text(
                text = stringResource(Res.string.edit_expense_recurrence_every),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.alignByBaseline(),
            )
            ExpenseTextField(
                value = everyXRecurrence,
                onValueChange = {
                    if (it.matches(intervalRegex)) {
                        onEveryXRecurrenceChange(it)
                    }
                },
                placeholder = "1",
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                keyboardActions = KeyboardActions(onDone = onDone),
                singleLine = true,
                isError = everyXRecurrenceInputError,
                modifier = Modifier.width(144.dp).alignByBaseline(),
            )
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Recurrence.entries.forEachIndexed { index, recurrence ->
                SegmentedButton(
                    selected = recurrence == selectedRecurrence,
                    onClick = { onSelectRecurrence(recurrence) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = Recurrence.entries.size),
                    // Without the check mark there is enough space for all texts.
                    icon = {},
                    colors =
                        SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primary,
                            activeContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                ) {
                    Text(
                        text = stringResource(recurrence.fullStringRes),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 14.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecurrencePreset.label(): String =
    stringResource(
        when (this) {
            RecurrencePreset.Weekly -> Res.string.home_summary_weekly
            RecurrencePreset.Monthly -> Res.string.home_summary_monthly
            RecurrencePreset.Quarterly -> Res.string.edit_expense_recurrence_quarterly
            RecurrencePreset.Yearly -> Res.string.home_summary_yearly
            RecurrencePreset.Custom -> Res.string.edit_expense_recurrence_custom
        },
    )

private val intervalRegex = Regex("\\d{0,3}")
