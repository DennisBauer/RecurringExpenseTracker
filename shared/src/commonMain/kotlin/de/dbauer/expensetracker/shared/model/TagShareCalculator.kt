package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Tag
import kotlin.math.abs

/**
 * What the expenses of a tag cost per month. An expense with several tags is split evenly between them.
 *
 * @property tag null for the expenses without a tag
 * @property expenseCount also counts the expenses that are missing in [monthlyCost]
 * @property isIncomplete true if an expense is missing in [monthlyCost], because it has no exchange rate
 * @property isCostAvailable false if all expenses are missing in [monthlyCost]
 */
data class TagUsage(
    val tag: Tag?,
    val expenseCount: Int,
    val monthlyCost: CurrencyTotal,
    val isIncomplete: Boolean,
    val isCostAvailable: Boolean,
)

/** A part of the ring. The [percent] of all entries add up to 100. */
sealed interface TagRingEntry {
    val percent: Int
    val monthlyCost: CurrencyTotal

    /** @property tag null for the expenses without a tag */
    data class Single(
        val tag: Tag?,
        override val percent: Int,
        override val monthlyCost: CurrencyTotal,
    ) : TagRingEntry

    /** @property entries the smaller tags, and at the end the expenses without a tag */
    data class Other(
        val entries: List<Single>,
        override val monthlyCost: CurrencyTotal,
    ) : TagRingEntry {
        override val percent = entries.sumOf { it.percent }
    }
}

/**
 * @property usages all tags the expenses have, the most expensive first, and at the end the expenses without a tag
 * @property ringEntries empty if the costs can't be shown as a ring
 * @property isIncomplete true if an expense is missing in [monthlyTotal], because it has no exchange rate
 */
data class TagShares(
    val usages: List<TagUsage>,
    val ringEntries: List<TagRingEntry>,
    val monthlyTotal: CurrencyTotal,
    val isIncomplete: Boolean,
)

object TagShareCalculator {
    private const val MAX_RING_ENTRIES = 4

    /**
     * Prices that cancel each other out can leave a tiny rest where the sum should be 0. Relative to the
     * prices, and about as exact as a Float, because a smaller difference between them means nothing.
     */
    private const val ZERO_TOLERANCE = 1e-7

    suspend fun calculate(
        expenses: List<RecurringExpenseData>,
        currencyCode: String,
        exchangeRateProvider: IExchangeRateProvider,
    ): TagShares {
        val pricedExpenses =
            expenses.map {
                PricedExpense(it.tags, exchangeRateProvider.exchangeCurrencyValue(it.monthlyPrice, currencyCode))
            }
        val usages = calculateUsages(pricedExpenses, currencyCode)
        return TagShares(
            usages = usages,
            ringEntries = createRingEntries(usages, currencyCode),
            monthlyTotal = pricedExpenses.sumOfShares(currencyCode) { 1 },
            isIncomplete = pricedExpenses.any { it.monthlyPrice == null },
        )
    }

    private fun calculateUsages(
        expenses: List<PricedExpense>,
        currencyCode: String,
    ): List<TagUsage> {
        val tagUsages =
            expenses
                .flatMap { it.tags }
                .distinctBy { it.id }
                .map { tag -> createUsage(tag, expenses.filter { tag.id in it.tagIds }, currencyCode) }
                .sortedWith(compareByDescending<TagUsage> { it.monthlyCost.value }.thenBy { it.tag?.title })
        val untagged = expenses.filter { it.tags.isEmpty() }
        return if (untagged.isEmpty()) tagUsages else tagUsages + createUsage(null, untagged, currencyCode)
    }

    private fun createUsage(
        tag: Tag?,
        expenses: List<PricedExpense>,
        currencyCode: String,
    ) = TagUsage(
        tag = tag,
        expenseCount = expenses.size,
        monthlyCost = expenses.sumOfShares(currencyCode) { it.tags.size.coerceAtLeast(1) },
        isIncomplete = expenses.any { it.monthlyPrice == null },
        isCostAvailable = expenses.any { it.monthlyPrice != null },
    )

    private fun createRingEntries(
        usages: List<TagUsage>,
        currencyCode: String,
    ): List<TagRingEntry> {
        // Prices can be negative, which makes a share meaningless.
        if (usages.any { it.monthlyCost.value < 0 }) return emptyList()
        val usagesWithCost = usages.filter { it.monthlyCost.value > 0 }
        if (usagesWithCost.none { it.tag != null }) return emptyList()

        val percentages = roundToPercentages(usagesWithCost.map { it.monthlyCost.value })
        val entries =
            usagesWithCost.zip(percentages) { usage, percent ->
                TagRingEntry.Single(usage.tag, percent, usage.monthlyCost)
            }
        // Stable, so that equal costs stay sorted by name.
        if (entries.size <= MAX_RING_ENTRIES) return entries.sortedByDescending { it.monthlyCost.value }

        // The expenses without a tag are the last entry, so they are always part of the rest.
        val others = entries.drop(MAX_RING_ENTRIES - 1)
        val otherCost =
            CurrencyTotal(
                value = others.sumOf { it.monthlyCost.value },
                currencyCode = currencyCode,
                isExchanged = others.any { it.monthlyCost.isExchanged },
            )
        return entries.take(MAX_RING_ENTRIES - 1) + TagRingEntry.Other(others, otherCost)
    }

    /** Rounds down and gives the missing percents to the values that lost the most, so that the sum is 100. */
    private fun roundToPercentages(values: List<Double>): List<Int> {
        val total = values.sum()
        val exact = values.map { it / total * 100 }
        val rounded = exact.map { it.toInt() }.toMutableList()
        exact.indices
            .sortedByDescending { exact[it] - rounded[it] }
            .take(100 - rounded.sum())
            .forEach { rounded[it]++ }
        return rounded
    }

    private fun List<PricedExpense>.sumOfShares(
        currencyCode: String,
        getShareCount: (PricedExpense) -> Int,
    ): CurrencyTotal {
        val shares = map { (it.monthlyPrice?.value?.toDouble() ?: 0.0) / getShareCount(it) }
        val sum = shares.sum()
        val isZero = abs(sum) <= shares.sumOf { abs(it) } * ZERO_TOLERANCE
        return CurrencyTotal(
            value = if (isZero) 0.0 else sum,
            currencyCode = currencyCode,
            isExchanged = any { it.monthlyPrice?.isExchanged == true },
        )
    }

    /** @property monthlyPrice null if there is no exchange rate */
    private class PricedExpense(
        val tags: List<Tag>,
        val monthlyPrice: CurrencyValue?,
    ) {
        val tagIds = tags.map { it.id }.toSet()
    }
}
