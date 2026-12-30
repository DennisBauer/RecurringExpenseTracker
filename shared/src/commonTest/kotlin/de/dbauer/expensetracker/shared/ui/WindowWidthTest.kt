package de.dbauer.expensetracker.shared.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class WindowWidthTest {
    @Test
    fun `rail starts at 600 dp`() {
        assertEquals(WindowWidth.Narrow, WindowWidth.of(0.dp))
        assertEquals(WindowWidth.Narrow, WindowWidth.of(599.9f.dp))
        assertEquals(WindowWidth.Rail, WindowWidth.of(600.dp))
    }

    @Test
    fun `two panes start at 840 dp`() {
        assertEquals(WindowWidth.Rail, WindowWidth.of(839.9f.dp))
        assertEquals(WindowWidth.TwoPanes, WindowWidth.of(840.dp))
    }
}
