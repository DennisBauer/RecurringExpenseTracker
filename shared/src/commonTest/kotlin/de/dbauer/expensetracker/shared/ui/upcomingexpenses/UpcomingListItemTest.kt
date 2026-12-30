package de.dbauer.expensetracker.shared.ui.upcomingexpenses

import de.dbauer.expensetracker.shared.viewmodel.UpcomingPayments
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UpcomingListItemTest {
    private val payments = previewUpcomingPayments
    private val pastMonth = payments.months.first()
    private val currentMonth = payments.months.last()

    @Test
    fun `card for earlier overdue payments is directly above the current month`() {
        val items = payments.toListItems()

        val cardIndex = items.indexOfFirst { it is UpcomingListItem.EarlierOverdue }
        assertEquals(1, (items[cardIndex] as UpcomingListItem.EarlierOverdue).count)
        assertEquals(UpcomingListItem.Header(currentMonth), items[cardIndex + 1])
        assertTrue(items.take(cardIndex).all { it.month == pastMonth })
    }

    @Test
    fun `there is no card if only the current month has overdue payments`() {
        val items = UpcomingPayments(listOf(currentMonth)).toListItems()

        assertEquals(UpcomingListItem.Header(currentMonth), items.first())
        assertTrue(items.none { it is UpcomingListItem.EarlierOverdue })
    }

    @Test
    fun `open payments come before the paid ones and form one line`() {
        val items =
            UpcomingPayments(listOf(currentMonth)).toListItems().filterIsInstance<UpcomingListItem.Payment>()

        assertEquals(currentMonth.openPayments + currentMonth.paidPayments, items.map { it.payment })
        assertEquals(listOf(true, false, false), items.map { it.isFirst })
        assertEquals(listOf(false, false, true), items.map { it.isLast })
    }

    @Test
    fun `month without payments has a text instead`() {
        val emptyMonth = currentMonth.copy(openPayments = emptyList(), paidPayments = emptyList())

        assertEquals(
            listOf(UpcomingListItem.Header(emptyMonth), UpcomingListItem.EmptyMonth(emptyMonth)),
            UpcomingPayments(listOf(emptyMonth)).toListItems(),
        )
    }

    @Test
    fun `keys are unique and stay the same when a payment is paid`() {
        val paid = currentMonth.openPayments.first().copy(isPaid = true)
        val changedMonth =
            currentMonth.copy(
                openPayments = currentMonth.openPayments.drop(1),
                paidPayments = currentMonth.paidPayments + paid,
            )

        val before = payments.toListItems().map { it.key }
        val after = UpcomingPayments(listOf(pastMonth, changedMonth)).toListItems().map { it.key }

        assertEquals(before.size, before.toSet().size)
        assertEquals(before.toSet(), after.toSet())
    }
}
