package de.dbauer.expensetracker.shared.ui.expensedetails

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DetailsLayoutTest {
    @Test
    fun `two columns need the width of two phones`() {
        assertFalse(hasSpaceForTwoColumns(width = 751.dp, fontScale = 1f))
        assertTrue(hasSpaceForTwoColumns(width = 752.dp, fontScale = 1f))
    }

    @Test
    fun `a large font needs more space`() {
        assertFalse(hasSpaceForTwoColumns(width = 1091.dp, fontScale = 1.5f))
        assertTrue(hasSpaceForTwoColumns(width = 1092.dp, fontScale = 1.5f))
    }

    @Test
    fun `a small font does not make the columns narrower`() {
        assertFalse(hasSpaceForTwoColumns(width = 751.dp, fontScale = 0.8f))
    }

    @Test
    fun `the edit button only has a text if there is space for the title`() {
        assertFalse(hasSpaceForEditText(width = 479.dp, fontScale = 1f))
        assertTrue(hasSpaceForEditText(width = 480.dp, fontScale = 1f))
        assertFalse(hasSpaceForEditText(width = 719.dp, fontScale = 1.5f))
        assertTrue(hasSpaceForEditText(width = 720.dp, fontScale = 1.5f))
    }

    @Test
    fun `two columns are centered and have a maximum width`() {
        assertEquals(24.dp, twoColumnsSideSpace(width = 1000.dp, fontScale = 1f))
        assertEquals(124.dp, twoColumnsSideSpace(width = 1200.dp, fontScale = 1f))
    }

    @Test
    fun `two columns are never narrower than their minimum with a large font`() {
        listOf(1f, 1.3f, 1.5f, 2f).forEach { fontScale ->
            (700..2600).map { it.dp }.filter { hasSpaceForTwoColumns(it, fontScale) }.forEach { width ->
                val columnWidth = (width - twoColumnsSideSpace(width, fontScale) * 2 - 24.dp) / 2
                assertTrue(columnWidth.value >= 340 * fontScale - 0.01f, "$columnWidth at $width, font $fontScale")
            }
        }
    }
}
