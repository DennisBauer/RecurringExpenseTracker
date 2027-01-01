package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.CurrencyOption
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.ic_check
import recurringexpensetracker.shared.generated.resources.ic_close
import recurringexpensetracker.shared.generated.resources.ic_search
import recurringexpensetracker.shared.generated.resources.settings_currency
import recurringexpensetracker.shared.generated.resources.settings_currency_clear_search_content_desc
import recurringexpensetracker.shared.generated.resources.settings_currency_search_placeholder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CurrencySheet(
    selectedCurrencyOption: CurrencyOption,
    availableCurrencyOptions: List<CurrencyOption>,
    onSelectCurrencyOption: (CurrencyOption) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    // Not remembered, as the currencies are added to the same list when they are loaded.
    val filteredOptions =
        availableCurrencyOptions.filter {
            it.currencyCode.contains(query.trim(), ignoreCase = true) ||
                it.currencyName.contains(query.trim(), ignoreCase = true)
        }
    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex =
                availableCurrencyOptions.indexOf(selectedCurrencyOption).coerceAtLeast(0),
        )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, modifier = modifier) {
        // A fixed height, so that the sheet doesn't jump while searching.
        Column(modifier = Modifier.fillMaxHeight(0.8f)) {
            Text(
                text = stringResource(Res.string.settings_currency),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            TextField(
                value = query,
                onValueChange = {
                    query = it
                    scope.launch { listState.scrollToItem(0) }
                },
                placeholder = { Text(text = stringResource(Res.string.settings_currency_search_placeholder)) },
                leadingIcon = {
                    Icon(painter = painterResource(Res.drawable.ic_search), contentDescription = null)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_close),
                                contentDescription =
                                    stringResource(Res.string.settings_currency_clear_search_content_desc),
                            )
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            LazyColumn(state = listState) {
                items(items = filteredOptions, key = { it.currencyCode }) { option ->
                    CurrencyRow(
                        option = option,
                        isSelected = option == selectedCurrencyOption,
                        onClick = {
                            onSelectCurrencyOption(option)
                            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrencyRow(
    option: CurrencyOption,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = option.currencyCode,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.widthIn(min = 48.dp),
        )
        Text(
            text = option.currencyName,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (isSelected) {
            Icon(
                painter = painterResource(Res.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
