package de.dbauer.expensetracker.shared.ui.expensedetails

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.toFloatLocaleAware
import de.dbauer.expensetracker.shared.toLocalString
import de.dbauer.expensetracker.shared.ui.editexpense.DateRow
import de.dbauer.expensetracker.shared.ui.editexpense.InvalidInputText
import de.dbauer.expensetracker.shared.ui.editexpense.PriceTextField
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.delete
import recurringexpensetracker.shared.generated.resources.price_change_date_taken
import recurringexpensetracker.shared.generated.resources.price_change_start_date
import recurringexpensetracker.shared.generated.resources.save
import kotlin.time.Instant

/**
 * The text field can round the saved price, so it is only replaced if the text was changed.
 *
 * @return null if the text is not a price
 */
internal fun parseEditedPrice(
    text: String,
    savedPrice: Float?,
): Float? = if (savedPrice != null && text == savedPrice.toLocalString()) savedPrice else text.toFloatLocaleAware()

/**
 * @param price null for a new price
 * @param startDate null for the first price, which has no date
 * @param takenDates can't be chosen, because that would remove another price
 * @param onDelete null if the price can't be deleted
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PriceChangeSheet(
    title: String,
    price: Float?,
    currencyCode: String,
    startDate: LocalDate?,
    onSave: (price: Float, startDate: LocalDate?) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    takenDates: Set<LocalDate> = emptySet(),
) {
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val priceText = rememberTextFieldState(price?.toLocalString().orEmpty())
    var showInputError by rememberSaveable { mutableStateOf(false) }
    var startEpoch by rememberSaveable {
        mutableStateOf(startDate?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds())
    }
    val enteredPrice = parseEditedPrice(priceText.text.toString(), savedPrice = price)
    val selectedDate = startEpoch?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date }
    // The saved price takes its new date while the sheet still closes.
    var isClosing by remember { mutableStateOf(false) }
    val isDateTaken = !isClosing && selectedDate in takenDates
    val isError = showInputError && enteredPrice == null
    val close: () -> Unit = {
        isClosing = true
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth(),
            )
            PriceTextField(
                price = priceText,
                isError = isError,
                imeAction = ImeAction.Done,
                onImeAction = { focusManager.clearFocus() },
            )
            if (isError) InvalidInputText()
            Text(
                text = currencyCode,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            startEpoch?.let { epoch ->
                DateRow(
                    icon = Icons.Outlined.CalendarToday,
                    label = stringResource(Res.string.price_change_start_date),
                    date = Instant.fromEpochMilliseconds(epoch),
                    onSelectDate = { date -> date?.let { startEpoch = it.toEpochMilliseconds() } },
                    isClearable = false,
                )
            }
            if (isDateTaken) {
                Text(
                    text = stringResource(Res.string.price_change_date_taken),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                if (onDelete != null) {
                    TextButton(
                        onClick = {
                            onDelete()
                            close()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(text = stringResource(Res.string.delete))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        if (enteredPrice == null) {
                            showInputError = true
                        } else {
                            onSave(enteredPrice, selectedDate)
                            close()
                        }
                    },
                    enabled = !isDateTaken,
                ) {
                    Text(text = stringResource(Res.string.save))
                }
            }
        }
    }
}
