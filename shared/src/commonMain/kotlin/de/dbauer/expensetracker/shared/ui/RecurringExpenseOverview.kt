package de.dbauer.expensetracker.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.model.TagRingEntry
import de.dbauer.expensetracker.shared.ui.elements.EmptyText
import de.dbauer.expensetracker.shared.ui.elements.MissingRateText
import de.dbauer.expensetracker.shared.ui.home.EmptyRing
import de.dbauer.expensetracker.shared.ui.home.HomeExpenseCard
import de.dbauer.expensetracker.shared.ui.home.HomeExpenseGridCard
import de.dbauer.expensetracker.shared.ui.home.OtherTagsSheet
import de.dbauer.expensetracker.shared.ui.home.TagRingHeader
import de.dbauer.expensetracker.shared.ui.home.TotalTiles
import de.dbauer.expensetracker.shared.ui.home.TotalsCard
import de.dbauer.expensetracker.shared.ui.home.getTitle
import de.dbauer.expensetracker.shared.ui.home.getTotals
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.RecurringExpenseViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.home_empty_archive
import recurringexpensetracker.shared.generated.resources.home_empty_description
import recurringexpensetracker.shared.generated.resources.home_empty_search
import recurringexpensetracker.shared.generated.resources.home_empty_title
import recurringexpensetracker.shared.generated.resources.ic_close

@Composable
fun RecurringExpenseOverview(
    isGridMode: Boolean,
    isSearchActive: Boolean,
    showArchived: Boolean,
    onExpenseClick: (expenseId: Int) -> Unit,
    onExpenseLongClick: (expenseId: Int) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    bottomSafeArea: Dp = 0.dp,
    areTilesBesideRing: Boolean = false,
    openExpenseId: Int? = null,
    recurringExpenseViewModel: RecurringExpenseViewModel = koinViewModel<RecurringExpenseViewModel>(),
) {
    if (recurringExpenseViewModel.isLoading) return

    val totals = recurringExpenseViewModel.getTotals()
    val ringEntries = recurringExpenseViewModel.ringEntries
    val selectedEntry = recurringExpenseViewModel.selectedEntry
    val hasUnconvertedExpenses = recurringExpenseViewModel.hasUnconvertedExpenses
    val isEmpty = !recurringExpenseViewModel.hasExpenses && !isSearchActive
    val hasRing = ringEntries.isNotEmpty() && !isSearchActive
    var isOtherOpen by rememberSaveable { mutableStateOf(false) }

    LazyVerticalStaggeredGrid(
        columns =
            if (isGridMode) {
                StaggeredGridCells.Adaptive(160.dp)
            } else {
                StaggeredGridCells.Fixed(1)
            },
        state = state,
        verticalItemSpacing = 8.dp,
        horizontalArrangement =
            Arrangement.spacedBy(8.dp),
        contentPadding = contentPadding,
        modifier =
            modifier
                .fillMaxWidth(),
    ) {
        if (isSearchActive && selectedEntry != null) {
            item(span = StaggeredGridItemSpan.FullLine) {
                // Without the ring nothing else says that only this tag is searched.
                FilterChip(
                    selected = true,
                    onClick = recurringExpenseViewModel::clearTagSelection,
                    label = { Text(text = selectedEntry.getTitle()) },
                    trailingIcon = {
                        Icon(painter = painterResource(Res.drawable.ic_close), contentDescription = null)
                    },
                    modifier = Modifier.wrapContentWidth(Alignment.Start),
                )
            }
        }

        // The first item that says the total. The top bar shows it as soon as this one is scrolled away.
        item(span = StaggeredGridItemSpan.FullLine) {
            when {
                isEmpty && showArchived -> {
                    EmptyRing(total = totals.monthly, title = stringResource(Res.string.home_empty_archive))
                }

                isEmpty -> {
                    EmptyRing(
                        total = totals.monthly,
                        title = stringResource(Res.string.home_empty_title),
                        description = stringResource(Res.string.home_empty_description),
                    )
                }

                hasRing -> {
                    TagRingHeader(
                        entries = ringEntries,
                        selectedEntry = selectedEntry,
                        monthlyTotal = totals.monthly,
                        showAmounts = recurringExpenseViewModel.showTagAmounts,
                        onRingClick = recurringExpenseViewModel::onRingClick,
                        onEntryClick = { entry ->
                            when (entry) {
                                is TagRingEntry.Single -> recurringExpenseViewModel.onTagClick(entry.tag)
                                is TagRingEntry.Other -> isOtherOpen = true
                            }
                        },
                        tiles = totals.takeIf { areTilesBesideRing },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                else -> {
                    TotalsCard(totals = totals, hasUnconvertedExpenses = hasUnconvertedExpenses)
                }
            }
        }

        if (hasRing) {
            if (hasUnconvertedExpenses) {
                item(span = StaggeredGridItemSpan.FullLine) { MissingRateText() }
            }
            if (!areTilesBesideRing) {
                item(span = StaggeredGridItemSpan.FullLine) { TotalTiles(totals = totals) }
            }
        }

        items(items = recurringExpenseViewModel.filteredExpenses) { homeExpense ->
            val expenseId = homeExpense.expense.id
            val openExpense = { onExpenseClick(expenseId) }
            if (isGridMode) {
                HomeExpenseGridCard(
                    homeExpense = homeExpense,
                    isOpen = expenseId == openExpenseId,
                    onClick = openExpense,
                    onLongClick = { onExpenseLongClick(expenseId) },
                )
            } else {
                HomeExpenseCard(
                    homeExpense = homeExpense,
                    isOpen = expenseId == openExpenseId,
                    onClick = openExpense,
                    onLongClick = { onExpenseLongClick(expenseId) },
                )
            }
        }

        if (isSearchActive && recurringExpenseViewModel.filteredExpenses.isEmpty()) {
            item(span = StaggeredGridItemSpan.FullLine) {
                EmptyText(
                    title = stringResource(Res.string.home_empty_search),
                    modifier = Modifier.padding(top = 32.dp).wrapContentWidth(),
                )
            }
        }

        item(span = StaggeredGridItemSpan.FullLine) {
            Spacer(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(bottomSafeArea),
            )
        }
    }

    val otherEntry = ringEntries.lastOrNull() as? TagRingEntry.Other
    if (isOtherOpen && otherEntry != null) {
        OtherTagsSheet(
            entries = otherEntry.entries,
            onTagClick = recurringExpenseViewModel::onTagClick,
            onDismiss = { isOtherOpen = false },
        )
    }
}

private class GridLayoutParameterProvider : PreviewParameterProvider<Boolean> {
    override val values = sequenceOf(false, true)
}

@Preview
@Composable
private fun RecurringExpenseOverviewPreview(
    @PreviewParameter(GridLayoutParameterProvider::class) isGridMode: Boolean,
) {
    ExpenseTrackerThemePreview {
        Surface(modifier = Modifier.fillMaxWidth()) {
            RecurringExpenseOverview(
                isGridMode = isGridMode,
                isSearchActive = false,
                showArchived = false,
                onExpenseClick = {},
                onExpenseLongClick = {},
            )
        }
    }
}
