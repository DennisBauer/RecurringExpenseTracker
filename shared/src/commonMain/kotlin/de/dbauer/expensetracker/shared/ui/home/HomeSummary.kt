package de.dbauer.expensetracker.shared.ui.home

import Constants
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.TagRingEntry
import de.dbauer.expensetracker.shared.toCurrencyString
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.elements.EmptyText
import de.dbauer.expensetracker.shared.ui.elements.MissingRateText
import de.dbauer.expensetracker.shared.ui.elements.RingSegment
import de.dbauer.expensetracker.shared.ui.elements.SecondaryText
import de.dbauer.expensetracker.shared.ui.elements.SegmentRing
import de.dbauer.expensetracker.shared.ui.elements.ShrinkingText
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.RecurringExpenseViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.home_empty_title
import recurringexpensetracker.shared.generated.resources.home_ring_selected_share
import recurringexpensetracker.shared.generated.resources.home_ring_share
import recurringexpensetracker.shared.generated.resources.home_ring_share_amount
import recurringexpensetracker.shared.generated.resources.home_ring_show_amounts
import recurringexpensetracker.shared.generated.resources.home_ring_show_percentages
import recurringexpensetracker.shared.generated.resources.home_summary_monthly
import recurringexpensetracker.shared.generated.resources.home_summary_weekly
import recurringexpensetracker.shared.generated.resources.home_summary_yearly
import recurringexpensetracker.shared.generated.resources.ic_calendar_today
import recurringexpensetracker.shared.generated.resources.ic_swap_horiz

private val ringSize = 176.dp
private val headerSpacing = 12.dp
private val minLegendWidth = 140.dp

/** In a narrower legend an amount leaves too little space for the title beside it. */
private val minLegendWidthForAmounts = 170.dp
private val tilesSpacing = 24.dp
private val tilesWidth = 200.dp

/** What the shown expenses cost, ready to be shown. */
internal data class HomeTotals(
    val weekly: String,
    val monthly: String,
    val yearly: String,
)

internal fun RecurringExpenseViewModel.getTotals() =
    HomeTotals(
        weekly = formatTotal(filteredWeeklyExpense),
        monthly = formatTotal(filteredMonthlyExpense),
        yearly = formatTotal(filteredYearlyExpense),
    )

private fun RecurringExpenseViewModel.formatTotal(total: Float): String {
    if (!isTotalAvailable) return Constants.UNAVAILABLE_SUM
    return currencyPrefix + total.toCurrencyString(totalCurrencyCode)
}

private fun getRingRowWidth(fontScale: Float): Dp =
    ringSize * fontScale.coerceIn(1f, 1.4f) + headerSpacing + minLegendWidth * fontScale

/** Whether ring, legend and both tiles fit next to each other. */
internal fun hasSpaceForTiles(
    width: Dp,
    fontScale: Float,
): Boolean = width >= getRingRowWidth(fontScale) + tilesSpacing + tilesWidth * fontScale.coerceAtLeast(1f)

/**
 * Shows how the monthly costs are divided between the tags. A tap on a tag of the legend selects it, and a tap
 * on the ring switches the legend between percentages and amounts.
 *
 * @param showAmounts whether the legend shows amounts instead of percentages
 * @param tiles shown beside the legend, only if [hasSpaceForTiles]
 */
@Composable
internal fun TagRingHeader(
    entries: List<TagRingEntry>,
    selectedEntry: TagRingEntry.Single?,
    monthlyTotal: String,
    showAmounts: Boolean,
    onRingClick: () -> Unit,
    onEntryClick: (TagRingEntry) -> Unit,
    modifier: Modifier = Modifier,
    tiles: HomeTotals? = null,
) {
    // A tag that was picked from "Other" takes its place in the legend.
    val isPickedFromOther = selectedEntry != null && selectedEntry !in entries
    val legendEntries = if (isPickedFromOther) entries.dropLast(1) + selectedEntry else entries
    val fontScale = LocalDensity.current.fontScale
    val ring = @Composable {
        TagRing(
            entries = entries,
            selectedEntry = selectedEntry,
            monthlyTotal = monthlyTotal,
            showAmounts = showAmounts,
            onClick = onRingClick,
        )
    }
    BoxWithConstraints(contentAlignment = Alignment.Center, modifier = modifier.fillMaxWidth()) {
        val neededWidth = getRingRowWidth(fontScale)
        if (tiles != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(tilesSpacing),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(headerSpacing),
                    modifier = Modifier.weight(1f),
                ) {
                    ring()
                    Legend(legendEntries, selectedEntry, showAmounts, onEntryClick, Modifier.weight(1f))
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.width(tilesWidth * fontScale.coerceAtLeast(1f)),
                ) {
                    TotalTile(
                        stringResource(Res.string.home_summary_weekly),
                        tiles.weekly,
                        Modifier.fillMaxWidth(),
                    )
                    TotalTile(
                        stringResource(Res.string.home_summary_yearly),
                        tiles.yearly,
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        } else if (maxWidth >= neededWidth) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(headerSpacing),
                modifier = Modifier.widthIn(max = 560.dp),
            ) {
                ring()
                Legend(legendEntries, selectedEntry, showAmounts, onEntryClick, Modifier.weight(1f))
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(headerSpacing),
            ) {
                ring()
                Legend(legendEntries, selectedEntry, showAmounts, onEntryClick)
            }
        }
    }
}

@Composable
private fun Legend(
    entries: List<TagRingEntry>,
    selectedEntry: TagRingEntry.Single?,
    showAmounts: Boolean,
    onEntryClick: (TagRingEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val isNarrow = maxWidth < minLegendWidthForAmounts * LocalDensity.current.fontScale
        Column {
            entries.forEach { entry ->
                LegendEntry(
                    entry = entry,
                    isSelected = entry == selectedEntry,
                    showAmount = showAmounts,
                    isAmountBelow = isNarrow,
                    onClick = { onEntryClick(entry) },
                )
            }
        }
    }
}

@Composable
private fun TagRing(
    entries: List<TagRingEntry>,
    selectedEntry: TagRingEntry.Single?,
    monthlyTotal: String,
    showAmounts: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ringEntries = splitOther(entries, selectedEntry)
    val description =
        if (showAmounts) {
            (selectedEntry?.let { listOf(it) } ?: ringEntries)
                .map {
                    stringResource(
                        Res.string.home_ring_share_amount,
                        it.getTitle(),
                        it.monthlyCost.toCurrencyString(),
                    )
                }.joinToString()
        } else if (selectedEntry == null) {
            ringEntries
                .map { stringResource(Res.string.home_ring_share, it.getTitle(), it.percent) }
                .joinToString()
        } else {
            stringResource(
                Res.string.home_ring_selected_share,
                selectedEntry.getTitle(),
                selectedEntry.percent,
            )
        }
    val clickLabel =
        stringResource(
            if (showAmounts) Res.string.home_ring_show_percentages else Res.string.home_ring_show_amounts,
        )
    SegmentRing(
        segments =
            ringEntries.map {
                val isDimmed = selectedEntry != null && it != selectedEntry
                RingSegment(
                    value = it.monthlyCost.value,
                    color = if (isDimmed) it.getColor().copy(alpha = 0.25f) else it.getColor(),
                )
            },
        contentDescription = description,
        size = ringSize,
        modifier =
            modifier
                .clip(CircleShape)
                .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick),
    ) {
        ShrinkingText(text = monthlyTotal, style = MaterialTheme.typography.headlineMedium)
        Text(
            text = selectedEntry?.getTitle() ?: stringResource(Res.string.home_summary_monthly),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            painter = painterResource(Res.drawable.ic_swap_horiz),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp).size(18.dp),
        )
    }
}

/** Separates the selected tag from the smaller ones, so that it gets its own part of the ring. */
private fun splitOther(
    entries: List<TagRingEntry>,
    selectedEntry: TagRingEntry.Single?,
): List<TagRingEntry> =
    entries.flatMap { entry ->
        if (selectedEntry != null && entry is TagRingEntry.Other && selectedEntry in entry.entries) {
            val rest = entry.entries - selectedEntry
            val restCost = entry.monthlyCost.copy(value = rest.sumOf { it.monthlyCost.value })
            listOf(selectedEntry, TagRingEntry.Other(rest, restCost))
        } else {
            listOf(entry)
        }
    }

/** An empty ring for a list without expenses. */
@Composable
internal fun EmptyRing(
    total: String,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth().padding(top = 64.dp),
    ) {
        SegmentRing(segments = emptyList(), contentDescription = title, size = 232.dp) {
            ShrinkingText(text = total, style = MaterialTheme.typography.displaySmall)
            Text(
                text = stringResource(Res.string.home_summary_monthly),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        EmptyText(title = title, description = description, modifier = Modifier.padding(top = 24.dp))
    }
}

@Composable
internal fun TotalTiles(
    totals: HomeTotals,
    modifier: Modifier = Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        TotalTile(stringResource(Res.string.home_summary_weekly), totals.weekly, Modifier.weight(1f))
        TotalTile(stringResource(Res.string.home_summary_yearly), totals.yearly, Modifier.weight(1f))
    }
}

@Composable
private fun TotalTile(
    label: String,
    total: String,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(16.dp).semantics(mergeDescendants = true) {},
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_calendar_today),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ShrinkingText(text = total, style = MaterialTheme.typography.titleLarge)
        }
    }
}

/** All totals in a small space, for lists without a ring. */
@Composable
internal fun TotalsCard(
    totals: HomeTotals,
    hasUnconvertedExpenses: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            val smallStyle = MaterialTheme.typography.titleMedium
            val largeStyle = MaterialTheme.typography.headlineSmall
            CardTotal(stringResource(Res.string.home_summary_weekly), totals.weekly, smallStyle)
            CardTotal(stringResource(Res.string.home_summary_monthly), totals.monthly, largeStyle)
            CardTotal(stringResource(Res.string.home_summary_yearly), totals.yearly, smallStyle)
        }
        if (hasUnconvertedExpenses) {
            MissingRateText(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp))
        }
    }
}

@Composable
private fun RowScope.CardTotal(
    label: String,
    total: String,
    style: TextStyle,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
    ) {
        ShrinkingText(text = total, style = style)
        SecondaryText(text = label)
    }
}

@Preview
@Composable
private fun HomeSummaryPreview() {
    HomeSummaryPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun HomeSummaryDarkPreview() {
    HomeSummaryPreviewContent(ThemeMode.Dark)
}

@Preview(locale = "de")
@Composable
private fun HomeSummaryGermanPreview() {
    HomeSummaryPreviewContent(ThemeMode.Light)
}

@Preview(fontScale = 2f)
@Composable
private fun HomeSummaryLargeFontPreview() {
    HomeSummaryPreviewContent(ThemeMode.Light)
}

@Preview(widthDp = 360)
@Composable
private fun HomeSummaryNarrowPreview() {
    HomeSummaryPreviewContent(ThemeMode.Light)
}

@Preview(widthDp = 720)
@Composable
private fun HomeSummaryWidePreview() {
    HomeSummaryPreviewContent(ThemeMode.Light, areTilesBeside = true)
}

@Preview(widthDp = 720, locale = "de")
@Composable
private fun HomeSummaryWideDarkGermanPreview() {
    HomeSummaryPreviewContent(ThemeMode.Dark, areTilesBeside = true)
}

@Composable
private fun HomeSummaryPreviewContent(
    themeMode: ThemeMode,
    areTilesBeside: Boolean = false,
) {
    val housing = TagRingEntry.Single(Tag("Housing", 0xFF2563EB, id = 1), 85, CurrencyTotal(800.0, "USD"))
    val untagged = TagRingEntry.Single(null, 15, CurrencyTotal(141.0, "USD"))
    val longEntry =
        TagRingEntry.Single(
            Tag("Insurance and pension", 0xFFB99470, id = 2),
            85,
            CurrencyTotal(1234.56, "USD", isExchanged = true),
        )
    val totals = HomeTotals(weekly = "$217.15", monthly = "$941.00", yearly = "$11,292.00")
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(16.dp)) {
                listOf(null, housing).forEach { selectedEntry ->
                    TagRingHeader(
                        entries = listOf(housing, untagged),
                        selectedEntry = selectedEntry,
                        monthlyTotal = totals.monthly,
                        showAmounts = false,
                        onRingClick = {},
                        onEntryClick = {},
                        tiles = totals.takeIf { areTilesBeside },
                    )
                }
                TagRingHeader(
                    entries = listOf(longEntry, untagged),
                    selectedEntry = null,
                    monthlyTotal = "~$1,375.56",
                    showAmounts = true,
                    onRingClick = {},
                    onEntryClick = {},
                    tiles = totals.takeIf { areTilesBeside },
                )
                TotalTiles(totals = totals)
                TotalsCard(totals = totals, hasUnconvertedExpenses = true)
                EmptyRing(total = "$0.00", title = stringResource(Res.string.home_empty_title))
            }
        }
    }
}
