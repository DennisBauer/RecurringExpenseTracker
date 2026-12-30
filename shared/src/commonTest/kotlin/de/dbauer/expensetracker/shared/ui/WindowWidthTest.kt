package de.dbauer.expensetracker.shared.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class WindowWidthTest {
    private fun widthOf(
        width: Dp,
        height: Dp = 800.dp,
    ) = WindowWidth.of(DpSize(width, height))

    @Test
    fun `rail starts at 600 dp`() {
        assertEquals(WindowWidth.Narrow, widthOf(0.dp))
        assertEquals(WindowWidth.Narrow, widthOf(599.9f.dp))
        assertEquals(WindowWidth.Rail, widthOf(600.dp))
    }

    @Test
    fun `two panes start at 840 dp`() {
        assertEquals(WindowWidth.Rail, widthOf(839.9f.dp))
        assertEquals(WindowWidth.TwoPanes, widthOf(840.dp))
    }

    @Test
    fun `phones in landscape have a rail but not two panes`() {
        assertEquals(WindowWidth.Rail, widthOf(923.dp, height = 411.dp))
        assertEquals(WindowWidth.Rail, widthOf(1000.dp, height = 479.9f.dp))
        assertEquals(WindowWidth.TwoPanes, widthOf(840.dp, height = 480.dp))
        assertEquals(WindowWidth.Narrow, widthOf(411.dp, height = 300.dp))
    }
}
