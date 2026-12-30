package de.dbauer.expensetracker.shared.ui.upcomingexpenses

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import de.dbauer.expensetracker.shared.data.UpcomingPaymentData
import de.dbauer.expensetracker.shared.viewmodel.UpcomingMonth
import de.dbauer.expensetracker.shared.viewmodel.UpcomingPayments
import kotlin.math.roundToInt

/** One row of the list. The [key] stays the same when a payment is marked as paid. */
internal sealed interface UpcomingListItem {
    val month: UpcomingMonth
    val key: String

    /** Leads to the overdue payments of earlier months. */
    data class EarlierOverdue(
        override val month: UpcomingMonth,
        val count: Int,
    ) : UpcomingListItem {
        override val key = "earlier_overdue"
    }

    data class Header(override val month: UpcomingMonth) : UpcomingListItem {
        override val key = "header_${month.firstDay}"
    }

    data class EmptyMonth(override val month: UpcomingMonth) : UpcomingListItem {
        override val key = "empty_${month.firstDay}"
    }

    data class Payment(
        override val month: UpcomingMonth,
        val payment: UpcomingPaymentData,
        val isFirst: Boolean,
        val isLast: Boolean,
    ) : UpcomingListItem {
        override val key = "payment_${payment.id}_${payment.paymentDateEpoch}"
    }
}

internal fun UpcomingPayments.toListItems(): List<UpcomingListItem> {
    val currentMonth = months.firstOrNull { !it.isPast }
    return months.flatMap { month ->
        val payments = month.openPayments + month.paidPayments
        buildList {
            if (month == currentMonth && earlierOverduePayments.isNotEmpty()) {
                add(UpcomingListItem.EarlierOverdue(month, earlierOverduePayments.size))
            }
            add(UpcomingListItem.Header(month))
            if (payments.isEmpty()) add(UpcomingListItem.EmptyMonth(month))
            payments.forEachIndexed { index, payment ->
                add(
                    UpcomingListItem.Payment(
                        month = month,
                        payment = payment,
                        isFirst = index == 0,
                        isLast = index == payments.lastIndex,
                    ),
                )
            }
        }
    }
}

/**
 * Scroll position of the payments and the size of the summary that lies over them.
 *
 * The list has a padding as high as the full summary. So the rows don't move when the summary shrinks, it only
 * uncovers the ones behind it. All positions are in pixels from the top of the list.
 */
@Stable
internal class UpcomingListState(val lazyListState: LazyListState) {
    var items by mutableStateOf<List<UpcomingListItem>>(emptyList())
        private set

    /** The first row of the current month. The list is here when it is opened. */
    val startIndex: Int
        get() = items.indexOfFirst { !it.month.isPast }.coerceAtLeast(0)

    /** Heights of the summary, the same if there is only space for the slim one. */
    var fullHeight by mutableIntStateOf(0)
    var slimHeight by mutableIntStateOf(0)

    val isAtStart by derivedStateOf {
        lazyListState.firstVisibleItemIndex == startIndex && lazyListState.firstVisibleItemScrollOffset == 0
    }

    /** True from scrolling up to the past months until the current month is back at the top. */
    var isInPast by mutableStateOf(false)
        private set

    private var keepsPosition = false

    private val startTop: Int?
        get() = findVisibleItem(startIndex)?.top

    /** @param pastFraction animates [isInPast], from 0 to 1 */
    fun getSummaryHeight(pastFraction: Float): Int {
        // Shrinks together with the space above the current month.
        val currentHeight = getHeightAbove(startTop)
        // At the very top there is nothing behind the summary, so it fills the space again.
        val topHeight = getHeightAbove(findVisibleItem(0)?.top)
        val height = currentHeight - ((currentHeight - slimHeight) * pastFraction).roundToInt()
        return maxOf(height, topHeight)
    }

    /** The month of the topmost row that is not covered by a summary with this height. */
    fun getTopMonth(summaryHeight: Int): UpcomingMonth? {
        val topItem =
            lazyListState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.top + it.size > summaryHeight }
        return items.getOrNull(topItem?.index ?: startIndex)?.month ?: items.lastOrNull()?.month
    }

    fun updateIsInPast() {
        val startTop = startTop
        val firstVisibleIndex = lazyListState.firstVisibleItemIndex
        isInPast =
            when {
                startTop == null -> firstVisibleIndex < startIndex

                startTop > fullHeight -> true

                // Not while scrolling past it, because the summary would grow for a moment.
                startTop == fullHeight -> isInPast && (lazyListState.isScrollInProgress || keepsPosition)

                startTop > slimHeight -> isInPast

                else -> false
            }
    }

    /** Height that has to follow the rows, so that the current month can be at the top even with a few payments. */
    fun getMissingHeight(fillerIndex: Int): Int? {
        val filler = findVisibleItem(fillerIndex) ?: return null
        val startTop = startTop ?: return 0
        val availableHeight = lazyListState.layoutInfo.viewportSize.height - fullHeight
        return (availableHeight - (filler.top - startTop)).coerceAtLeast(0)
    }

    /** Moves the rows a bit if the scrolling ended while the summary is neither full nor slim. */
    suspend fun settle() {
        if (keepsPosition) {
            keepsPosition = false
            return
        }
        if (settleAtTop()) return
        // Also after scrolling only a bit to the past.
        startTop?.let { settle(it, maxTop = fullHeight + (fullHeight - slimHeight) / 4) }
    }

    /** The same for the oldest month, where the summary fills the space above the first row. */
    suspend fun settleAtTop(): Boolean = findVisibleItem(0)?.top?.let { settle(it, maxTop = fullHeight) } ?: false

    /** @return true if a row at [top] was moved */
    private suspend fun settle(
        top: Int,
        maxTop: Int,
    ): Boolean {
        if (top <= slimHeight || top > maxTop || top == fullHeight) return false
        val target = if (top < (slimHeight + fullHeight) / 2) slimHeight else fullHeight
        lazyListState.animateScrollBy((top - target).toFloat())
        return true
    }

    suspend fun scrollToStart() {
        lazyListState.animateScrollToItem(startIndex)
    }

    suspend fun scrollToOldestOverdue() {
        val index = items.indexOfFirst { it is UpcomingListItem.Payment && it.payment.isOverdue }
        if (index < 0) return
        // The payment can be directly above the current month, where the full summary would cover it.
        keepsPosition = true
        isInPast = true
        lazyListState.animateScrollToItem(index, scrollOffset = fullHeight - slimHeight)
    }

    fun updateItems(newItems: List<UpcomingListItem>) {
        val oldItems = items
        if (newItems == oldItems) return
        val index = lazyListState.firstVisibleItemIndex
        val oldKey = oldItems.getOrNull(index)?.key
        // A payment marked as paid moves to the end of its month, and the list would follow it.
        val isMoved = oldItems.size == newItems.size && newItems.getOrNull(index)?.key != oldKey
        if (isMoved && newItems.any { it.key == oldKey }) {
            lazyListState.requestScrollToItem(index, lazyListState.firstVisibleItemScrollOffset)
        }
        items = newItems
    }

    private fun getHeightAbove(top: Int?): Int = top?.coerceIn(slimHeight, fullHeight) ?: slimHeight

    private fun findVisibleItem(index: Int): LazyListItemInfo? =
        lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }

    private val LazyListItemInfo.top: Int
        get() = offset + lazyListState.layoutInfo.beforeContentPadding
}

@Composable
internal fun rememberUpcomingListState(payments: UpcomingPayments): UpcomingListState {
    val items = remember(payments) { payments.toListItems() }
    val lazyListState =
        rememberSaveable(saver = LazyListState.Saver) {
            LazyListState(firstVisibleItemIndex = items.indexOfFirst { !it.month.isPast }.coerceAtLeast(0))
        }
    val state = remember(lazyListState) { UpcomingListState(lazyListState) }
    // Not in an effect, because the position has to be kept in the same frame in which the rows change.
    remember(state, items) { Snapshot.withoutReadObservation { state.updateItems(items) } }
    return state
}
