package de.dbauer.expensetracker.shared.ui.elements

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RingArcsTest {
    @Test
    fun `nothing to show has no arcs`() {
        assertEquals(emptyList(), calculateArcs())
        assertEquals(listOf(null, null), calculateArcs(0.0, -5.0))
    }

    @Test
    fun `a single value is a closed ring without a gap`() {
        assertEquals(listOf<RingArc?>(RingArc(-90f, 360f)), calculateArcs(5.0))
        assertEquals(listOf(null, RingArc(-90f, 360f)), calculateArcs(0.0, 5.0))
    }

    @Test
    fun `values are true to scale with a gap around the borders`() {
        assertArcs(
            listOf(RingArc(-89f, 178f), RingArc(91f, 88f), RingArc(181f, 88f)),
            calculateArcs(50.0, 25.0, 25.0),
        )
    }

    @Test
    fun `a value without an arc leaves no gap`() {
        val arcs = calculateArcs(50.0, 0.0, 50.0)

        assertNull(arcs[1])
        assertArcs(listOf(RingArc(-89f, 178f), RingArc(91f, 178f)), arcs.filterNotNull())
    }

    @Test
    fun `small values get the minimum length and the others share the rest`() {
        // The small one takes 5 degrees with its gap, and 355 are left for 3 to 1.
        assertArcs(
            listOf(RingArc(-89f, 264.25f), RingArc(177.25f, 3f), RingArc(182.25f, 86.75f)),
            calculateArcs(3.0, 0.0001, 1.0),
        )
    }

    @Test
    fun `a value that gets too small because of the others is enlarged as well`() {
        // Alone, the second one would have just enough space.
        val arcs = calculateArcs(354.9, 5.05, 0.05)

        assertEquals(listOf(3f, 3f), arcs.drop(1).map { it!!.sweepAngle })
        assertFillsRing(arcs)
    }

    @Test
    fun `equal small values have the same length`() {
        val arcs = calculateArcs(1.0, 1000.0, 1.0, 1.0)

        assertEquals(listOf(3f, 3f, 3f), listOf(arcs[0], arcs[2], arcs[3]).map { it!!.sweepAngle })
        assertFillsRing(arcs)
    }

    @Test
    fun `too many values still fit`() {
        val arcs = calculateArcs(*DoubleArray(500) { it + 1.0 })

        assertTrue(arcs.all { assertNotNull(it).sweepAngle > 0 })
        assertFillsRing(arcs, gap = 0.36f)
    }

    /** With a gap of 2 and a minimum length of 3 degrees. */
    private fun calculateArcs(vararg values: Double) =
        calculateRingArcs(values.toList(), gapAngle = 2f, minSweepAngle = 3f)

    private fun assertFillsRing(
        arcs: List<RingArc?>,
        gap: Float = 2f,
    ) {
        val visible = arcs.filterNotNull()
        visible.zipWithNext().forEach { (previous, next) ->
            assertEquals(previous.startAngle + previous.sweepAngle + gap, next.startAngle, 0.01f)
        }
        assertEquals(360f, visible.sumOf { (it.sweepAngle + gap).toDouble() }.toFloat(), 0.05f)
    }

    private fun assertArcs(
        expected: List<RingArc>,
        actual: List<RingArc?>,
    ) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (expectedArc, actualArc) ->
            assertEquals(expectedArc.startAngle, assertNotNull(actualArc).startAngle, 0.01f)
            assertEquals(expectedArc.sweepAngle, actualArc.sweepAngle, 0.01f)
        }
    }
}
