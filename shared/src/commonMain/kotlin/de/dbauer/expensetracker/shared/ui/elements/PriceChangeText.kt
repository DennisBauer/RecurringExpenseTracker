package de.dbauer.expensetracker.shared.ui.elements

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.toCurrencyString
import de.dbauer.expensetracker.shared.toLocaleString
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.price_change_hint

/** The date strings of the app expect the start of the day in UTC. */
@Composable
internal fun LocalDate.asText(): String = remember(this) { atStartOfDayIn(TimeZone.UTC).toLocaleString() }

/** Tells that the price is a different one from a date on. */
@Composable
internal fun PriceChangeHint(
    change: PriceChange,
    currencyCode: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text =
            stringResource(
                Res.string.price_change_hint,
                change.startDate.asText(),
                change.price.toCurrencyString(currencyCode),
            ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}
