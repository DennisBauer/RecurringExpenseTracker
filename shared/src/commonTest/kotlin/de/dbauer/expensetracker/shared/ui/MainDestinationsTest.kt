package de.dbauer.expensetracker.shared.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class MainDestinationsTest {
    @Test
    fun `start destination is selected if no other is open`() {
        mainDestinations.forEach { start ->
            assertEquals(start, findMainDestination(isStart = { it == start }, isOnBackStack = { it == start }))
        }
    }

    @Test
    fun `other destination above the start destination is selected`() {
        mainDestinations.forEach { start ->
            (mainDestinations - start).forEach { other ->
                val backStack = listOf(start, other)
                val selected = findMainDestination(isStart = { it == start }, isOnBackStack = { it in backStack })
                assertEquals(other, selected)
            }
        }
    }
}
