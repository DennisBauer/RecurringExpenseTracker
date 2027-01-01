package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.toLocaleString
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.ExpensePreview
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.details_next_payment
import recurringexpensetracker.shared.generated.resources.home_summary_monthly
import recurringexpensetracker.shared.generated.resources.home_summary_yearly
import recurringexpensetracker.shared.generated.resources.ic_calendar_today

/** Shows what the current input means. */
@Composable
internal fun PreviewCard(
    preview: ExpensePreview,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            preview.nextPayment?.let { nextPayment ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(painter = painterResource(Res.drawable.ic_calendar_today), contentDescription = null)
                    Text(
                        text = stringResource(Res.string.details_next_payment),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        // The date strings of the app expect the start of the day in UTC.
                        text = nextPayment.atStartOfDayIn(TimeZone.UTC).toLocaleString(),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                // Aligned with the text of the row above, if there is one.
                modifier = Modifier.padding(start = if (preview.nextPayment != null) 36.dp else 0.dp),
            ) {
                CostColumn(
                    label = stringResource(Res.string.home_summary_monthly),
                    price = preview.monthlyPrice,
                    modifier = Modifier.weight(1f),
                )
                CostColumn(
                    label = stringResource(Res.string.home_summary_yearly),
                    price = preview.yearlyPrice,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CostColumn(
    label: String,
    price: CurrencyValue,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.bodySmall)
        Text(text = price.toCurrencyString(), style = MaterialTheme.typography.titleMedium)
    }
}

@Preview
@Composable
private fun PreviewCardPreview() {
    ExpenseTrackerThemePreview {
        PreviewCard(
            preview =
                ExpensePreview(
                    nextPayment = LocalDate(2027, 1, 15),
                    monthlyPrice = CurrencyValue(17.99f, "USD"),
                    yearlyPrice = CurrencyValue(215.88f, "USD"),
                ),
        )
    }
}
