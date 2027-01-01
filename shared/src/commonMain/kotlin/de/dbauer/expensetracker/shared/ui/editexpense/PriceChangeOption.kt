package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.ui.elements.asText
import de.dbauer.expensetracker.shared.viewmodel.PriceChangeInput
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_first_payment_placeholder
import recurringexpensetracker.shared.generated.resources.edit_expense_price_all_payments
import recurringexpensetracker.shared.generated.resources.edit_expense_price_applies
import recurringexpensetracker.shared.generated.resources.edit_expense_price_since
import recurringexpensetracker.shared.generated.resources.edit_expense_price_until
import recurringexpensetracker.shared.generated.resources.ic_arrow_drop_down
import recurringexpensetracker.shared.generated.resources.price_change_from

/** Asks which payments a new price is for. */
@Composable
internal fun PriceChangeOption(
    input: PriceChangeInput,
    onSelectCorrection: (Boolean) -> Unit,
    onSelectStartDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDatePickerOpen by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(Res.string.edit_expense_price_applies),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            OptionChip(
                label = stringResource(Res.string.price_change_from, input.startDate.asText()),
                isSelected = !input.isCorrection,
                onClick = {
                    focusManager.clearFocus()
                    if (input.isCorrection) onSelectCorrection(false) else isDatePickerOpen = true
                },
                trailingIcon =
                    if (input.isCorrection) {
                        null
                    } else {
                        {
                            Icon(
                                painter = painterResource(Res.drawable.ic_arrow_drop_down),
                                contentDescription =
                                    stringResource(
                                        Res.string.edit_expense_first_payment_placeholder,
                                    ),
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    },
            )
            OptionChip(
                label = correctionLabel(input),
                isSelected = input.isCorrection,
                onClick = {
                    focusManager.clearFocus()
                    onSelectCorrection(true)
                },
            )
        }
    }
    if (isDatePickerOpen) {
        DateSelectionDialog(
            date = input.startDate.atStartOfDayIn(TimeZone.UTC),
            onSelectDate = { onSelectStartDate(it.toLocalDateTime(TimeZone.UTC).date) },
            onDismiss = { isDatePickerOpen = false },
        )
    }
}

@Composable
private fun correctionLabel(input: PriceChangeInput): String =
    when {
        input.correctedSince != null -> {
            stringResource(Res.string.edit_expense_price_since, input.correctedSince.asText())
        }

        input.correctedUntil != null -> {
            stringResource(Res.string.edit_expense_price_until, input.correctedUntil.asText())
        }

        else -> {
            stringResource(Res.string.edit_expense_price_all_payments)
        }
    }
