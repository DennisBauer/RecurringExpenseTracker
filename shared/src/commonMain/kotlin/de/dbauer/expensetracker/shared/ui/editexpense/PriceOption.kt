package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.CurrencyOption
import de.dbauer.expensetracker.shared.toLocalString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_price
import recurringexpensetracker.shared.generated.resources.ic_arrow_drop_down
import recurringexpensetracker.shared.generated.resources.settings_choose_currency
import recurringexpensetracker.shared.generated.resources.settings_currency

@Composable
fun PriceOption(
    price: TextFieldState,
    priceInputError: Boolean,
    currencyInputError: Boolean,
    selectedCurrencyOption: CurrencyOption,
    availableCurrencyOptions: List<CurrencyOption>,
    onSelectCurrencyOption: (CurrencyOption) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isCurrencySheetOpen by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth(),
    ) {
        PriceTextField(
            price = price,
            isError = priceInputError,
            imeAction = ImeAction.Next,
            onImeAction = onNext,
        )
        if (priceInputError) InvalidInputText(modifier = Modifier.padding(top = 4.dp))
        AssistChip(
            onClick = {
                focusManager.clearFocus()
                isCurrencySheetOpen = true
            },
            label = {
                Text(
                    text =
                        selectedCurrencyOption.currencyCode.ifBlank {
                            stringResource(Res.string.settings_currency)
                        },
                )
            },
            trailingIcon = {
                Icon(
                    painter = painterResource(Res.drawable.ic_arrow_drop_down),
                    contentDescription = stringResource(Res.string.settings_choose_currency),
                )
            },
            border =
                if (currencyInputError) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.error)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                },
        )
        if (currencyInputError) InvalidInputText()
    }
    if (isCurrencySheetOpen) {
        CurrencySheet(
            selectedCurrencyOption = selectedCurrencyOption,
            availableCurrencyOptions = availableCurrencyOptions,
            onSelectCurrencyOption = onSelectCurrencyOption,
            onDismiss = { isCurrencySheetOpen = false },
        )
    }
}

@Composable
internal fun PriceTextField(
    price: TextFieldState,
    isError: Boolean,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val label = stringResource(Res.string.edit_expense_price)
    val textStyle =
        when {
            price.text.length <= 9 -> MaterialTheme.typography.displayMedium
            price.text.length <= 12 -> MaterialTheme.typography.displaySmall
            else -> MaterialTheme.typography.headlineSmall
        }.copy(color = colors.onSurface, textAlign = TextAlign.Center)
    val lineColor =
        when {
            isError -> colors.error
            isFocused -> colors.primary
            else -> colors.outlineVariant
        }
    BasicTextField(
        state = price,
        textStyle = textStyle,
        cursorBrush = SolidColor(if (isError) colors.error else colors.primary),
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = imeAction,
            ),
        onKeyboardAction = { onImeAction() },
        lineLimits = TextFieldLineLimits.SingleLine,
        interactionSource = interactionSource,
        decorator = { innerTextField ->
            Column {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    if (price.text.isEmpty()) {
                        Text(
                            text = 0f.toLocalString(),
                            style = textStyle,
                            color = colors.outline,
                        )
                    }
                    innerTextField()
                }
                HorizontalDivider(
                    thickness = if (isError || isFocused) 2.dp else 1.dp,
                    color = lineColor,
                )
            }
        },
        modifier =
            modifier
                .widthIn(min = 220.dp)
                .width(IntrinsicSize.Max)
                .semantics { contentDescription = label },
    )
}
