package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Tag
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TagShareCalculatorTest {
    private val housing = Tag("Housing", 0xFF2563EB, id = 1)
    private val insurance = Tag("Insurance", 0xFFB99470, id = 2)
    private val phone = Tag("Phone", 0xFF22D3EE, id = 3)
    private val sport = Tag("Sport", 0xFF4ADE80, id = 4)
    private val streaming = Tag("Streaming", 0xFFF87171, id = 5)

    @Test
    fun `no expenses have no usages and no ring`() =
        runTest {
            val shares = calculate()

            assertEquals(TagShares(emptyList(), emptyList(), CurrencyTotal(0.0, "EUR"), false), shares)
        }

    @Test
    fun `an expense with several tags is split evenly`() =
        runTest {
            val shares = calculate(expense(30f, phone, streaming), expense(10f, streaming))

            assertEquals(listOf(streaming to 25.0, phone to 15.0), shares.costs())
            assertEquals(listOf(2, 1), shares.usages.map { it.expenseCount })
            assertEquals(40.0, shares.monthlyTotal.value)
            assertEquals(listOf("Streaming" to 63, "Phone" to 37), shares.ring())
        }

    @Test
    fun `a single tag fills the ring`() =
        runTest {
            assertEquals(listOf("Phone" to 100), calculate(expense(5f, phone)).ring())
        }

    @Test
    fun `expenses without a tag are an own entry sorted by cost`() =
        runTest {
            val shares = calculate(expense(10f, phone), expense(30f), expense(60f, housing))

            assertEquals(listOf("Housing" to 60, null to 30, "Phone" to 10), shares.ring())
            assertEquals(listOf(housing, phone, null), shares.usages.map { it.tag })
        }

    @Test
    fun `four entries are all shown`() =
        runTest {
            val shares =
                calculate(expense(40f, housing), expense(30f, insurance), expense(20f, phone), expense(10f))

            assertEquals(listOf("Housing" to 40, "Insurance" to 30, "Phone" to 20, null to 10), shares.ring())
        }

    @Test
    fun `five entries become the three largest tags and other`() =
        runTest {
            val shares =
                calculate(
                    expense(5f, streaming),
                    expense(10f, sport),
                    expense(20f, phone),
                    expense(25f, insurance),
                    expense(40f, housing),
                )

            assertEquals(listOf("Housing" to 40, "Insurance" to 25, "Phone" to 20, "Other" to 15), shares.ring())
            assertEquals(CurrencyTotal(15.0, "EUR"), shares.ringEntries.last().monthlyCost)
        }

    @Test
    fun `expenses without a tag are part of other even if they cost the most`() =
        runTest {
            val shares =
                calculate(
                    expense(60f),
                    expense(16f, housing),
                    expense(12f, insurance),
                    expense(8f, phone),
                    expense(4f, sport),
                )

            assertEquals(listOf("Housing" to 16, "Insurance" to 12, "Phone" to 8, "Other" to 64), shares.ring())
            val other = assertIs<TagRingEntry.Other>(shares.ringEntries.last())
            assertEquals(listOf(sport to 4, null to 60), other.entries.map { it.tag to it.percent })
        }

    @Test
    fun `other is the sum of its rounded parts`() =
        runTest {
            val shares =
                calculate(
                    expense(800f, housing),
                    expense(45f, insurance),
                    expense(34.99f, phone),
                    expense(29f, sport),
                    expense(17.99f, streaming),
                    expense(9.99f),
                )

            assertEquals(listOf("Housing" to 85, "Insurance" to 5, "Phone" to 4, "Other" to 6), shares.ring())
            val other = assertIs<TagRingEntry.Other>(shares.ringEntries.last())
            assertEquals(listOf(3, 2, 1), other.entries.map { it.percent })
        }

    @Test
    fun `rounded percentages add up to 100 and equal costs are sorted by name`() =
        runTest {
            val shares = calculate(expense(10f, phone), expense(10f, insurance), expense(10f, housing))

            assertEquals(listOf("Housing" to 34, "Insurance" to 33, "Phone" to 33), shares.ring())
        }

    @Test
    fun `tags with the same name are told apart`() =
        runTest {
            val shares = calculate(expense(30f, phone), expense(10f, phone.copy(id = 9)))

            assertEquals(listOf("Phone" to 75, "Phone" to 25), shares.ring())
        }

    @Test
    fun `a tag without costs is not in the ring but keeps its usage`() =
        runTest {
            val shares = calculate(expense(10f, phone), expense(0f, sport))

            assertEquals(listOf("Phone" to 100), shares.ring())
            assertEquals(listOf(phone to 10.0, sport to 0.0), shares.costs())
        }

    @Test
    fun `split prices that cancel each other out cost nothing`() =
        runTest {
            val shares =
                calculate(
                    expense(0.1f, housing, insurance, phone),
                    expense(0.2f, housing, insurance, phone),
                    expense(-0.1f, housing, insurance, phone),
                    expense(-0.2f, housing, insurance, phone),
                    expense(10f, sport),
                )

            assertEquals(listOf("Sport" to 100), shares.ring())
        }

    @Test
    fun `tiny costs are kept`() =
        runTest {
            // About 0.05 EUR in BTC.
            val shares = calculate(expense(1.0868e-6f, phone, streaming))

            assertEquals(listOf("Phone" to 50, "Streaming" to 50), shares.ring())
            assertEquals(shares.monthlyTotal.value, shares.usages.sumOf { it.monthlyCost.value })
        }

    @Test
    fun `a small difference between large prices is kept`() =
        runTest {
            val shares = calculate(expense(50000f, housing), expense(-49999.95f, housing))

            assertEquals(0.05, shares.monthlyTotal.value, absoluteTolerance = 0.001)
            assertEquals(listOf("Housing" to 100), shares.ring())
        }

    @Test
    fun `prices that are not exact as a Float cancel each other out`() =
        runTest {
            val shares = calculate(expense(0.1f, phone), expense(0.2f, phone), expense(-0.3f, phone))

            assertEquals(listOf(phone to 0.0), shares.costs())
        }

    @Test
    fun `there is no ring without any tag`() =
        runTest {
            val shares = calculate(expense(10f), expense(5f))

            assertEquals(emptyList(), shares.ringEntries)
            assertEquals(listOf(null to 15.0), shares.costs())
        }

    @Test
    fun `there is no ring if the tags cost nothing`() =
        runTest {
            assertEquals(emptyList(), calculate(expense(10f), expense(0f, phone)).ringEntries)
            assertEquals(emptyList(), calculate(expense(0f, phone)).ringEntries)
        }

    @Test
    fun `there is no ring if a sum is negative`() =
        runTest {
            val negativeTag = calculate(expense(50f, housing), expense(-10f, phone))
            assertEquals(emptyList(), negativeTag.ringEntries)
            assertEquals(listOf(housing to 50.0, phone to -10.0), negativeTag.costs())
            assertEquals(40.0, negativeTag.monthlyTotal.value)

            assertEquals(emptyList(), calculate(expense(50f, housing), expense(-10f)).ringEntries)
        }

    @Test
    fun `a negative price lowers the sum of its tag`() =
        runTest {
            val shares = calculate(expense(50f, housing), expense(-20f, housing), expense(10f, phone))

            assertEquals(listOf("Housing" to 75, "Phone" to 25), shares.ring())
        }

    @Test
    fun `an expense without an exchange rate is counted but not part of the costs`() =
        runTest {
            val shares =
                calculate(
                    expense(10f, phone),
                    expense(99f, phone, currencyCode = "RUB"),
                    expense(99f, sport, currencyCode = "RUB"),
                    expense(30f, housing),
                )

            assertTrue(shares.isIncomplete)
            assertEquals(40.0, shares.monthlyTotal.value)
            assertEquals(listOf("Housing" to 75, "Phone" to 25), shares.ring())
            assertEquals(
                listOf(
                    TagUsage(housing, 1, CurrencyTotal(30.0, "EUR"), isIncomplete = false, isCostAvailable = true),
                    TagUsage(phone, 2, CurrencyTotal(10.0, "EUR"), isIncomplete = true, isCostAvailable = true),
                    TagUsage(sport, 1, CurrencyTotal(0.0, "EUR"), isIncomplete = true, isCostAvailable = false),
                ),
                shares.usages,
            )
        }

    @Test
    fun `only converted costs are marked as exchanged`() =
        runTest {
            val shares = calculate(expense(10f, phone, currencyCode = "USD"), expense(20f, housing))

            assertFalse(shares.isIncomplete)
            assertEquals(CurrencyTotal(40.0, "EUR", isExchanged = true), shares.monthlyTotal)
            assertEquals(
                setOf(
                    TagUsage(housing, 1, CurrencyTotal(20.0, "EUR"), isIncomplete = false, isCostAvailable = true),
                    TagUsage(
                        phone,
                        1,
                        CurrencyTotal(20.0, "EUR", isExchanged = true),
                        isIncomplete = false,
                        isCostAvailable = true,
                    ),
                ),
                shares.usages.toSet(),
            )
        }

    private suspend fun calculate(vararg expenses: RecurringExpenseData) =
        TagShareCalculator.calculate(expenses.toList(), "EUR", TestExchangeRateProvider("RUB"))

    private fun TagShares.costs() = usages.map { it.tag to it.monthlyCost.value }

    /** The names and percentages. The name of the expenses without a tag is null. */
    private fun TagShares.ring() =
        ringEntries.map {
            when (it) {
                is TagRingEntry.Single -> it.tag?.title
                is TagRingEntry.Other -> "Other"
            } to it.percent
        }

    private fun expense(
        monthlyPrice: Float,
        vararg tags: Tag,
        currencyCode: String = "EUR",
    ): RecurringExpenseData {
        // The price of a year, to make sure that the monthly price is used.
        return RecurringExpenseData(
            id = 0,
            name = "",
            description = "",
            price = CurrencyValue(monthlyPrice * 12, currencyCode),
            monthlyPrice = CurrencyValue(monthlyPrice, currencyCode),
            everyXRecurrence = 1,
            recurrence = Recurrence.Yearly,
            tags = tags.toList(),
            firstPayment = null,
            notifyForExpense = false,
        )
    }
}
