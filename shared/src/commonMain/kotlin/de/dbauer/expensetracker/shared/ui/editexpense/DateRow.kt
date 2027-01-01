package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.dbauer.expensetracker.shared.systemTimeZone
import de.dbauer.expensetracker.shared.toLocaleString
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.dialog_ok
import recurringexpensetracker.shared.generated.resources.edit_expense_clear_date
import recurringexpensetracker.shared.generated.resources.edit_expense_first_payment_placeholder
import recurringexpensetracker.shared.generated.resources.ic_close
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
internal fun DateRow(
    icon: DrawableResource,
    label: String,
    date: Instant?,
    onSelectDate: (Instant?) -> Unit,
    modifier: Modifier = Modifier,
    isClearable: Boolean = true,
) {
    var isDatePickerOpen by rememberSaveable { mutableStateOf(false) }

    EditRow(
        icon = icon,
        trailing = {
            if (date != null && isClearable) {
                IconButton(
                    onClick = { onSelectDate(null) },
                    modifier = Modifier.offset(x = iconButtonOffset),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_close),
                        contentDescription = stringResource(Res.string.edit_expense_clear_date),
                    )
                }
            }
        },
        modifier = modifier.clickable { isDatePickerOpen = true },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = date?.toLocaleString() ?: stringResource(Res.string.edit_expense_first_payment_placeholder),
            style = MaterialTheme.typography.bodyLarge,
            color = if (date == null) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current,
        )
    }
    if (isDatePickerOpen) {
        DateSelectionDialog(
            date = date,
            onSelectDate = onSelectDate,
            onDismiss = { isDatePickerOpen = false },
        )
    }
}

/**
 * Has to be created when it opens, so that it starts with the current [date].
 *
 * @param date starts with today if it is null
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateSelectionDialog(
    date: Instant?,
    onSelectDate: (Instant) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = date.orToday())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    datePickerState.selectedDateMillis?.let {
                        onSelectDate(Instant.fromEpochMilliseconds(it))
                    }
                },
            ) {
                Text(text = stringResource(Res.string.dialog_ok))
            }
        },
        modifier = modifier,
    ) {
        DatePicker(state = datePickerState)
    }
}

private fun Instant?.orToday(): Long {
    return this?.toEpochMilliseconds()
        ?: Clock.System
            .now()
            .toLocalDateTime(systemTimeZone())
            .toInstant(TimeZone.UTC)
            .toEpochMilliseconds()
}
