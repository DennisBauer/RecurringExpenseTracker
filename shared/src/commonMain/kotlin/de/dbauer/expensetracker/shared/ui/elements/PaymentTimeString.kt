package de.dbauer.expensetracker.shared.ui.elements

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.upcoming_paid_section
import recurringexpensetracker.shared.generated.resources.upcoming_time_overdue_days
import recurringexpensetracker.shared.generated.resources.upcoming_time_overdue_one_day
import recurringexpensetracker.shared.generated.resources.upcoming_time_overdue_today
import recurringexpensetracker.shared.generated.resources.upcoming_time_past_days
import recurringexpensetracker.shared.generated.resources.upcoming_time_past_yesterday
import recurringexpensetracker.shared.generated.resources.upcoming_time_remaining_days
import recurringexpensetracker.shared.generated.resources.upcoming_time_remaining_today
import recurringexpensetracker.shared.generated.resources.upcoming_time_remaining_tomorrow

/** Describes when a payment is due, for example "tomorrow" or "3 days overdue". */
@Composable
fun paymentTimeString(
    remainingDays: Int,
    requiresConfirmation: Boolean,
    isPaid: Boolean,
): String =
    when {
        isPaid -> {
            stringResource(Res.string.upcoming_paid_section)
        }

        remainingDays == -1 && requiresConfirmation -> {
            stringResource(Res.string.upcoming_time_overdue_one_day)
        }

        remainingDays < 0 && requiresConfirmation -> {
            stringResource(Res.string.upcoming_time_overdue_days, -remainingDays)
        }

        remainingDays == -1 -> {
            stringResource(Res.string.upcoming_time_past_yesterday)
        }

        remainingDays < 0 -> {
            stringResource(Res.string.upcoming_time_past_days, -remainingDays)
        }

        remainingDays == 0 && requiresConfirmation -> {
            stringResource(Res.string.upcoming_time_overdue_today)
        }

        remainingDays == 0 -> {
            stringResource(Res.string.upcoming_time_remaining_today)
        }

        remainingDays == 1 -> {
            stringResource(Res.string.upcoming_time_remaining_tomorrow)
        }

        else -> {
            stringResource(Res.string.upcoming_time_remaining_days, remainingDays)
        }
    }
