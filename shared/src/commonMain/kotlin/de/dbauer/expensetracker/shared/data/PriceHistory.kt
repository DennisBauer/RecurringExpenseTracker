package de.dbauer.expensetracker.shared.data

import kotlinx.datetime.LocalDate

/** From [startDate] on, a payment costs [price]. */
data class PriceChange(
    val startDate: LocalDate,
    val price: Float,
)

/**
 * All prices of an expense, in the past and in the future.
 *
 * @property initialPrice applies until the first change
 * @property changes sorted by date, with at most one change per day
 */
data class PriceHistory(
    val initialPrice: Float,
    val changes: List<PriceChange> = emptyList(),
) {
    fun priceAt(day: LocalDate): Float = changeAt(day)?.price ?: initialPrice

    /** The change that applies on [day], or null if it is still the initial price. */
    fun changeAt(day: LocalDate): PriceChange? = changes.lastOrNull { it.startDate <= day }

    fun nextChangeAfter(day: LocalDate): PriceChange? = changes.firstOrNull { it.startDate > day }

    /** Replaces a change on the same day. */
    fun withChange(change: PriceChange): PriceHistory =
        copy(changes = (withoutChange(change.startDate).changes + change).sortedBy { it.startDate })

    fun withoutChange(startDate: LocalDate): PriceHistory =
        copy(changes = changes.filter { it.startDate != startDate })

    /** Sets the price that starts on [startDate], or the initial one if it is null, and keeps all others. */
    fun withPrice(
        startDate: LocalDate?,
        price: Float,
    ): PriceHistory =
        if (startDate == null) copy(initialPrice = price) else withChange(PriceChange(startDate, price))
}
