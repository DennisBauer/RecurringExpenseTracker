package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

class ExpensePaymentCalculatorTest {
    private val today = LocalDate(2025, 4, 15)

    @Test
    fun `every payment has the price of its due date`() {
        val changed =
            expense(LocalDate(2025, 1, 15))
                .copy(endDate = LocalDate(2025, 6, 15).utc())
                .withPriceHistory(
                    PriceHistory(
                        10f,
                        listOf(PriceChange(LocalDate(2025, 3, 15), 12f), PriceChange(LocalDate(2025, 6, 1), 20f)),
                    ),
                    today,
                )
        val payments = assertNotNull(calculate(changed))

        assertEquals(listOf(12f, 12f, 10f, 10f), payments.payments.map { it.price.value })
        assertEquals(12f, payments.nextPayment?.price?.value)
        assertEquals(PaymentsTotal(4, CurrencyTotal(44.0, "EUR")), payments.paid)
        assertEquals(PaymentsTotal(2, CurrencyTotal(32.0, "EUR")), payments.remaining)
    }

    @Test
    fun `without a first payment nothing can be calculated`() {
        assertNull(calculate(expense(firstPayment = null)))
    }

    @Test
    fun `a payment due today counts as paid and the next one is shown`() {
        val payments = assertNotNull(calculate(expense(LocalDate(2025, 1, 15))))

        assertEquals(PaymentsTotal(4, CurrencyTotal(40.0, "EUR")), payments.paid)
        assertEquals(LocalDate(2025, 4, 15), payments.payments.first().date)
        assertEquals(LocalDate(2025, 1, 15), payments.payments.last().date)
        assertEquals(LocalDate(2025, 5, 15), payments.nextPayment?.date)
        assertEquals(0, payments.openCount)
        assertNull(payments.remaining)
    }

    @Test
    fun `nothing is paid before the first payment`() {
        val payments = assertNotNull(calculate(expense(LocalDate(2025, 6, 1))))

        assertEquals(0, payments.paid.count)
        assertTrue(payments.payments.isEmpty())
        assertEquals(LocalDate(2025, 6, 1), payments.nextPayment?.date)
    }

    @Test
    fun `payments left count up to and including the end date`() {
        val payments =
            assertNotNull(calculate(expense(LocalDate(2025, 1, 15)).copy(endDate = LocalDate(2025, 6, 15).utc())))

        assertEquals(PaymentsTotal(2, CurrencyTotal(20.0, "EUR")), payments.remaining)
    }

    @Test
    fun `without the payments left everything else stays the same`() {
        val expense = expense(LocalDate(2025, 1, 15)).copy(endDate = LocalDate(2025, 6, 15).utc())
        val payments = assertNotNull(calculate(expense))

        assertEquals(
            payments.copy(remaining = null),
            ExpensePaymentCalculator.calculate(
                expense = expense,
                paidDates = emptySet(),
                today = today,
                timeZone = TimeZone.UTC,
                includeRemaining = false,
            ),
        )
    }

    @Test
    fun `nothing is left after the last payment`() {
        val payments =
            assertNotNull(calculate(expense(LocalDate(2025, 1, 15)).copy(endDate = LocalDate(2025, 5, 1).utc())))

        assertNull(payments.nextPayment)
        assertEquals(0, payments.remaining?.count)
    }

    @Test
    fun `archived expenses count up to and including the archive day`() {
        val archived =
            expense(LocalDate(2025, 1, 15)).copy(
                archivedDate = LocalDate(2025, 3, 15).utc() + 10.hours,
                endDate = LocalDate(2025, 12, 1).utc(),
            )
        val payments = assertNotNull(calculate(archived))

        assertEquals(3, payments.paid.count)
        assertNull(payments.nextPayment)
        assertNull(payments.remaining)
    }

    @Test
    fun `with manual confirmation only marked payments count`() {
        val payments =
            assertNotNull(
                calculate(
                    expense(LocalDate(2025, 1, 15)).copy(requireManualConfirmation = true),
                    LocalDate(2025, 2, 15),
                ),
            )

        assertEquals(1, payments.paid.count)
        assertEquals(2, payments.openCount)
        assertEquals(ExpensePayment(today, isPaid = false, price), payments.nextPayment)
        assertEquals(
            listOf(
                ExpensePayment(LocalDate(2025, 3, 15), isPaid = false, price),
                ExpensePayment(LocalDate(2025, 2, 15), isPaid = true, price),
                ExpensePayment(LocalDate(2025, 1, 15), isPaid = false, price),
            ),
            payments.payments,
        )
    }

    @Test
    fun `payments marked in advance count and are skipped as next payment`() {
        val manual =
            expense(LocalDate(2025, 4, 15)).copy(
                requireManualConfirmation = true,
                endDate = LocalDate(2025, 7, 15).utc(),
            )
        val payments = assertNotNull(calculate(manual, today, LocalDate(2025, 5, 15)))

        assertEquals(2, payments.paid.count)
        assertEquals(LocalDate(2025, 6, 15), payments.nextPayment?.date)
        assertEquals(2, payments.remaining?.count)
    }

    @Test
    fun `marks that do not fit the schedule anymore still count`() {
        val payments =
            assertNotNull(
                calculate(
                    expense(LocalDate(2025, 4, 1)).copy(requireManualConfirmation = true),
                    LocalDate(2025, 2, 20),
                ),
            )

        assertEquals(1, payments.paid.count)
        assertEquals(listOf(LocalDate(2025, 4, 1), LocalDate(2025, 2, 20)), payments.payments.map { it.date })
    }

    @Test
    fun `marks are ignored without manual confirmation`() {
        val payments = assertNotNull(calculate(expense(LocalDate(2025, 4, 1)), LocalDate(2025, 2, 20)))

        assertEquals(listOf(LocalDate(2025, 4, 1)), payments.payments.map { it.date })
    }

    @Test
    fun `an open payment of an archived expense stays open`() {
        val archived =
            expense(LocalDate(2025, 4, 15)).copy(
                requireManualConfirmation = true,
                archivedDate = today.utc() + 10.hours,
            )

        assertEquals(1, calculate(archived)?.openCount)
    }

    @Test
    fun `many payments are summed up without visible rounding errors`() {
        val daily =
            expense(LocalDate(2015, 4, 16)).copy(
                recurrence = Recurrence.Daily,
                priceHistory = PriceHistory(1.1f),
            )
        val paid = assertNotNull(calculate(daily)).paid

        assertEquals(3653, paid.count)
        assertEquals(4018.3, paid.sum.value, 0.001)
    }

    @Test
    fun `progress is the part of the interval that is over`() {
        // April 15 is 14 of the 30 days after April 1.
        assertEquals(14 / 30f, calculate(expense(LocalDate(2025, 1, 1)))?.nextPaymentProgress)
        // Paid today, so the next interval just started.
        assertEquals(0f, calculate(expense(LocalDate(2025, 1, 15)))?.nextPaymentProgress)
        // There is no interval before the first payment.
        assertEquals(0f, calculate(expense(LocalDate(2025, 6, 1)))?.nextPaymentProgress)
    }

    @Test
    fun `progress is complete on the due day and empty if the payment before is in the future`() {
        val manual = expense(LocalDate(2025, 1, 15)).copy(requireManualConfirmation = true)

        assertEquals(1f, calculate(manual)?.nextPaymentProgress)
        assertEquals(0f, calculate(manual, today, LocalDate(2025, 5, 15))?.nextPaymentProgress)
    }

    @Test
    fun `large totals are correct to the cent`() {
        // 360 payments. As Float the sum would be 359996.41.
        val monthly = expense(LocalDate(1995, 5, 15)).copy(priceHistory = PriceHistory(999.99f))
        val paid = assertNotNull(calculate(monthly)).paid

        assertEquals(360, paid.count)
        assertEquals(359996.40, paid.sum.value, 0.005)
    }

    private val price = CurrencyValue(10f, "EUR")

    private fun calculate(
        expense: RecurringExpenseData,
        vararg paidDays: LocalDate,
    ) = ExpensePaymentCalculator.calculate(
        expense = expense,
        paidDates = paidDays.map { it.utc().toEpochMilliseconds() }.toSet(),
        today = today,
        timeZone = TimeZone.UTC,
    )

    private fun LocalDate.utc() = atStartOfDayIn(TimeZone.UTC)

    private fun expense(firstPayment: LocalDate?) =
        RecurringExpenseData(
            id = 1,
            name = "Test",
            description = "",
            price = CurrencyValue(10f, "EUR"),
            monthlyPrice = CurrencyValue(10f, "EUR"),
            everyXRecurrence = 1,
            recurrence = Recurrence.Monthly,
            tags = emptyList(),
            firstPayment = firstPayment?.utc(),
            notifyForExpense = false,
        )
}
