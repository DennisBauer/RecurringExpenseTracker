package de.dbauer.expensetracker.shared.data

import de.dbauer.expensetracker.shared.model.DateTimeCalculator
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_day
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_day_short
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_month
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_month_short
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_week
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_week_short
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_year
import recurringexpensetracker.shared.generated.resources.edit_expense_recurrence_year_short
import kotlin.time.Instant

enum class Recurrence(
    val fullStringRes: StringResource,
    val shortStringRes: StringResource,
) {
    Daily(Res.string.edit_expense_recurrence_day, Res.string.edit_expense_recurrence_day_short),
    Weekly(Res.string.edit_expense_recurrence_week, Res.string.edit_expense_recurrence_week_short),
    Monthly(Res.string.edit_expense_recurrence_month, Res.string.edit_expense_recurrence_month_short),
    Yearly(Res.string.edit_expense_recurrence_year, Res.string.edit_expense_recurrence_year_short),
}

/** What a [price] that is paid every [everyXRecurrence] days, weeks, months or years costs per month. */
fun Recurrence.getMonthlyPrice(
    price: Float,
    everyXRecurrence: Int,
): Float {
    return when (this) {
        Recurrence.Daily -> (365 / 12f) / everyXRecurrence * price
        Recurrence.Weekly -> (52 / 12f) / everyXRecurrence * price
        Recurrence.Monthly -> 1f / everyXRecurrence * price
        Recurrence.Yearly -> price / (everyXRecurrence * 12f)
    }
}

/**
 * @property price the price that applies today
 * @property monthlyPrice what [price] costs per month
 * @property priceHistory all prices. Use [withPriceHistory] to change it together with [price].
 */
data class RecurringExpenseData(
    val id: Int,
    val name: String,
    val description: String,
    val price: CurrencyValue,
    val monthlyPrice: CurrencyValue,
    val everyXRecurrence: Int,
    val recurrence: Recurrence,
    val tags: List<Tag>,
    val firstPayment: Instant?,
    val notifyForExpense: Boolean,
    val reminders: List<Reminder> = emptyList(),
    val requireManualConfirmation: Boolean = false,
    val endDate: Instant? = null,
    val archivedDate: Instant? = null,
    val priceHistory: PriceHistory = PriceHistory(price.value),
) {
    fun withPriceHistory(
        history: PriceHistory,
        today: LocalDate,
    ): RecurringExpenseData {
        val currentPrice = history.priceAt(today)
        return copy(
            price = price.copy(value = currentPrice),
            monthlyPrice = monthlyPrice.copy(value = recurrence.getMonthlyPrice(currentPrice, everyXRecurrence)),
            priceHistory = history,
        )
    }

    /** What a payment that is due on [day] costs. */
    fun priceOn(day: LocalDate): CurrencyValue = price.copy(value = priceHistory.priceAt(day))

    fun getNextPaymentDay(): LocalDate? {
        if (firstPayment == null) return null

        val nextDay =
            DateTimeCalculator.getDayOfNextOccurrenceFromNow(
                from = firstPayment,
                everyXRecurrence = everyXRecurrence,
                recurrence = recurrence.toDateTimeUnit(),
            ) ?: return null
        val endLocal = endDate?.toLocalDateTime(TimeZone.UTC)?.date
        return if (endLocal != null && nextDay > endLocal) null else nextDay
    }

    fun getNextPaymentDayAfter(afterDate: LocalDate): LocalDate? {
        if (firstPayment == null) return null

        val nextDay =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = afterDate,
                first = firstPayment,
                everyXRecurrence = everyXRecurrence,
                recurrence = recurrence.toDateTimeUnit(),
            ) ?: return null
        val endLocal = endDate?.toLocalDateTime(TimeZone.UTC)?.date
        return if (endLocal != null && nextDay > endLocal) null else nextDay
    }

    /**
     * Returns all payment days inside [[rangeStart], [rangeEndExclusive]) in ascending order. Same
     * days as repeatedly calling [getNextPaymentDayAfter], but computed with a single walk.
     */
    fun getPaymentDaysBetween(
        rangeStart: LocalDate,
        rangeEndExclusive: LocalDate,
    ): List<LocalDate> {
        if (firstPayment == null) return emptyList()

        return DateTimeCalculator.getOccurrencesBetween(
            first = firstPayment,
            everyXRecurrence = everyXRecurrence,
            recurrence = recurrence.toDateTimeUnit(),
            rangeStart = rangeStart,
            rangeEndExclusive = rangeEndExclusive,
            lastAllowedDay = endDate?.toLocalDateTime(TimeZone.UTC)?.date,
        )
    }
}

private fun Recurrence?.toDateTimeUnit(): DateTimeUnit.DateBased {
    return when (this) {
        Recurrence.Daily -> DateTimeUnit.DAY
        Recurrence.Weekly -> DateTimeUnit.WEEK
        Recurrence.Monthly -> DateTimeUnit.MONTH
        Recurrence.Yearly -> DateTimeUnit.YEAR
        else -> DateTimeUnit.MONTH
    }
}
