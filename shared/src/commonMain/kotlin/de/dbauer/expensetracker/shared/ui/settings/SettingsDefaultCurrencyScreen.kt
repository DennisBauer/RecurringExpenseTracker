package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.model.Currency
import de.dbauer.expensetracker.shared.ui.elements.CenteredContent
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.SettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.settings_choose_currency
import recurringexpensetracker.shared.generated.resources.settings_currency_exchange_info
import recurringexpensetracker.shared.generated.resources.settings_currency_exchange_last_update
import recurringexpensetracker.shared.generated.resources.settings_system_default

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDefaultCurrencyScreen(
    onCurrencySelected: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel<SettingsViewModel>(),
) {
    val currencies = viewModel.filteredCurrencies
    CenteredContent(modifier = modifier) { sideSpace ->
        LazyColumn(
            contentPadding = PaddingValues(start = sideSpace, end = sideSpace, top = 8.dp, bottom = 16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                SettingsInfoCard {
                    Text(
                        text = stringResource(Res.string.settings_currency_exchange_info),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text =
                            stringResource(
                                Res.string.settings_currency_exchange_last_update,
                                viewModel.exchangeRateLastUpdate,
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SettingsHeaderElement(
                    header = Res.string.settings_choose_currency,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            item {
                CurrencyItem(
                    currency = null,
                    selected = viewModel.selectedCurrencyCode.isBlank(),
                    onSelectCurrency = {
                        viewModel.onCurrencySelected(null)
                        onCurrencySelected()
                    },
                    isFirst = true,
                    isLast = currencies.isEmpty(),
                )
            }
            itemsIndexed(currencies) { index, currency ->
                CurrencyItem(
                    currency = currency,
                    selected = viewModel.selectedCurrencyCode == currency.code,
                    onSelectCurrency = {
                        viewModel.onCurrencySelected(currency)
                        onCurrencySelected()
                    },
                    isFirst = false,
                    isLast = index == currencies.lastIndex,
                )
            }
        }
    }
}

/** Draws its part of the card around the list, which is too long for a single [SettingsGroup]. */
@Composable
private fun CurrencyItem(
    currency: Currency?,
    selected: Boolean,
    onSelectCurrency: () -> Unit,
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
) {
    val square = CornerSize(0.dp)
    val cardShape = MaterialTheme.shapes.medium
    val shape =
        cardShape.copy(
            topStart = if (isFirst) cardShape.topStart else square,
            topEnd = if (isFirst) cardShape.topEnd else square,
            bottomStart = if (isLast) cardShape.bottomStart else square,
            bottomEnd = if (isLast) cardShape.bottomEnd else square,
        )
    // Based on the font size of the code, because Android scales large sizes less than small ones.
    val codeFontSize = MaterialTheme.typography.labelLarge.fontSize
    val codeWidth = with(LocalDensity.current) { codeFontSize.toDp() * 3.6f }
    SettingsChoiceRow(
        text =
            if (currency != null) {
                "${currency.name} (${currency.symbol})"
            } else {
                stringResource(Res.string.settings_system_default)
            },
        isSelected = selected,
        onClick = onSelectCurrency,
        horizontalPadding = 16.dp,
        leadingContent = {
            Text(
                text = currency?.code.orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(codeWidth),
            )
        },
        modifier =
            modifier
                .padding(horizontal = 16.dp)
                .clip(shape)
                .background(CardDefaults.cardColors().containerColor),
    )
}

@Preview
@Composable
private fun SettingsDefaultCurrencyScreenPreview() {
    ExpenseTrackerThemePreview {
        Surface(modifier = Modifier.fillMaxSize()) {
            SettingsDefaultCurrencyScreen(
                onCurrencySelected = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
