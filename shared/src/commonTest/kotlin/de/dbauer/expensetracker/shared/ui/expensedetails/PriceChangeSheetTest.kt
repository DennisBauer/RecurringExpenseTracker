package de.dbauer.expensetracker.shared.ui.expensedetails

import de.dbauer.expensetracker.shared.toLocalString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PriceChangeSheetTest {
    @Test
    fun `an unchanged price is not rounded`() {
        assertEquals(10.123456f, parseEditedPrice(10.123456f.toLocalString(), savedPrice = 10.123456f))
        assertEquals(12f, parseEditedPrice("12", savedPrice = 10.123456f))
        assertEquals(12f, parseEditedPrice("12", savedPrice = null))
        assertNull(parseEditedPrice("", savedPrice = 10f))
    }
}
