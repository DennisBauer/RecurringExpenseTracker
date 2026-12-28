package de.dbauer.expensetracker.shared.data

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PriceHistoryTest {
    private val june = LocalDate(2026, 6, 1)
    private val july = LocalDate(2026, 7, 1)
    private val history = PriceHistory(8f, listOf(PriceChange(june, 10f), PriceChange(july, 12f)))

    @Test
    fun `a price applies from its start date until the next one`() {
        assertEquals(8f, history.priceAt(LocalDate(2026, 5, 31)))
        assertEquals(10f, history.priceAt(june))
        assertEquals(10f, history.priceAt(LocalDate(2026, 6, 30)))
        assertEquals(12f, history.priceAt(LocalDate(2030, 1, 1)))
    }

    @Test
    fun `changes are sorted and replace one on the same day`() {
        val unsorted = PriceHistory(8f).withChange(PriceChange(july, 12f)).withChange(PriceChange(june, 10f))
        assertEquals(history, unsorted)
        assertEquals(listOf(9f, 12f), history.withChange(PriceChange(june, 9f)).changes.map { it.price })
    }

    @Test
    fun `a correction only affects the price of that day`() {
        assertEquals(PriceHistory(7f, history.changes), history.withPrice(null, 7f))
        assertEquals(
            PriceHistory(8f, listOf(PriceChange(june, 11f), PriceChange(july, 12f))),
            history.withPrice(LocalDate(2026, 6, 1), 11f),
        )
    }

    @Test
    fun `finds the next change`() {
        assertEquals(june, history.nextChangeAfter(LocalDate(2026, 5, 31))?.startDate)
        assertEquals(july, history.nextChangeAfter(june)?.startDate)
        assertNull(history.nextChangeAfter(july))
    }

    @Test
    fun `without a change the previous price applies longer`() {
        assertEquals(8f, history.withoutChange(june).priceAt(LocalDate(2026, 6, 15)))
    }
}
