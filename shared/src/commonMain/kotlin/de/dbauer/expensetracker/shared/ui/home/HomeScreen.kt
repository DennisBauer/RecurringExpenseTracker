package de.dbauer.expensetracker.shared.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import de.dbauer.expensetracker.shared.ui.RecurringExpenseOverview
import de.dbauer.expensetracker.shared.ui.ToggleGridModeButton
import de.dbauer.expensetracker.shared.ui.WindowWidth
import de.dbauer.expensetracker.shared.ui.currentWindowWidth
import de.dbauer.expensetracker.shared.viewmodel.RecurringExpenseViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.home_filter_chip_archived
import recurringexpensetracker.shared.generated.resources.home_filter_content_desc
import recurringexpensetracker.shared.generated.resources.home_search_clear_content_desc
import recurringexpensetracker.shared.generated.resources.home_search_close_content_desc
import recurringexpensetracker.shared.generated.resources.home_search_content_desc
import recurringexpensetracker.shared.generated.resources.home_search_placeholder
import recurringexpensetracker.shared.generated.resources.home_summary_monthly
import recurringexpensetracker.shared.generated.resources.home_title
import recurringexpensetracker.shared.generated.resources.ic_arrow_back
import recurringexpensetracker.shared.generated.resources.ic_close
import recurringexpensetracker.shared.generated.resources.ic_filter_list
import recurringexpensetracker.shared.generated.resources.ic_search

/** Wider than other content, because ring and tiles are next to each other. */
private val maxHomeWidth = 720.dp

/**
 * @param openArchive shows the archived expenses at first
 * @param banner below the top bar
 * @param openExpenseId the expense that is shown beside the list
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    isGridMode: Boolean,
    toggleGridMode: () -> Unit,
    onExpenseClick: (expenseId: Int) -> Unit,
    onExpenseLongClick: (expenseId: Int) -> Unit,
    banner: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    openArchive: Boolean = false,
    openExpenseId: Int? = null,
    windowWidth: WindowWidth = currentWindowWidth(),
    recurringExpenseViewModel: RecurringExpenseViewModel = koinViewModel<RecurringExpenseViewModel>(),
) {
    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    val isFilterRowVisible = recurringExpenseViewModel.isFilterRowVisible
    val showArchived by recurringExpenseViewModel.showArchived.collectAsStateWithLifecycle()

    LaunchedEffect(openArchive) {
        if (openArchive) {
            recurringExpenseViewModel.onFilterRowVisibilityChange(true)
            recurringExpenseViewModel.setShowArchived(true)
        }
    }

    val backState =
        rememberNavigationEventState(
            currentInfo = NavigationEventInfo.None,
        )
    val selectedEntry = recurringExpenseViewModel.selectedEntry
    NavigationBackHandler(
        isBackEnabled = isSearchActive || selectedEntry != null,
        state = backState,
        onBackCompleted = {
            if (isSearchActive) {
                recurringExpenseViewModel.onSearchQueryChanged("")
                isSearchActive = false
            } else {
                recurringExpenseViewModel.clearTagSelection()
            }
        },
    )
    val listState = rememberLazyStaggeredGridState()
    val gridState = rememberLazyStaggeredGridState()
    val scrollState = if (isGridMode) gridState else listState
    val isTotalScrolledAway by remember(scrollState) {
        derivedStateOf { scrollState.firstVisibleItemIndex > 0 }
    }

    Scaffold(
        topBar = {
            Column {
                if (isSearchActive) {
                    HomeSearchBar(
                        query = recurringExpenseViewModel.searchQuery,
                        onQueryChange = recurringExpenseViewModel::onSearchQueryChanged,
                        onClose = {
                            recurringExpenseViewModel.onSearchQueryChanged("")
                            isSearchActive = false
                        },
                    )
                } else {
                    HomeTopBar(
                        total = recurringExpenseViewModel.getTotals().monthly,
                        isTotalVisible = isTotalScrolledAway,
                        selectedEntryTitle = selectedEntry?.getTitle(),
                        isGridMode = isGridMode,
                        onToggleGridMode = toggleGridMode,
                        isFilterRowVisible = isFilterRowVisible,
                        onFilterRowVisibilityChange = recurringExpenseViewModel::onFilterRowVisibilityChange,
                        onSearchClick = { isSearchActive = true },
                    )
                }
                banner()
            }
        },
        modifier = modifier,
    ) { paddingValues ->
        val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        // In narrow windows the last expense has to be reachable below the add button.
        val bottomPadding =
            when {
                keyboardOpen -> 0.dp
                windowWidth.hasRail -> 8.dp
                else -> 80.dp
            }
        BoxWithConstraints(modifier = Modifier.padding(paddingValues)) {
            val minSidePadding = if (windowWidth == WindowWidth.Rail) 24.dp else 16.dp
            val sidePadding = ((maxWidth - maxHomeWidth) / 2).coerceAtLeast(minSidePadding)
            val areTilesBesideRing =
                hasSpaceForTiles(
                    width = maxWidth - sidePadding * 2,
                    fontScale = LocalDensity.current.fontScale,
                )
            Column {
                if (isFilterRowVisible) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sidePadding)
                                .padding(top = 8.dp),
                    ) {
                        FilterChip(
                            selected = showArchived,
                            onClick = {
                                recurringExpenseViewModel.setShowArchived(!showArchived)
                            },
                            label = {
                                Text(text = stringResource(Res.string.home_filter_chip_archived))
                            },
                        )
                    }
                }
                RecurringExpenseOverview(
                    isGridMode = isGridMode,
                    isSearchActive = isSearchActive,
                    showArchived = showArchived,
                    onExpenseClick = onExpenseClick,
                    onExpenseLongClick = onExpenseLongClick,
                    openExpenseId = openExpenseId,
                    state = scrollState,
                    contentPadding =
                        PaddingValues(
                            top = if (isFilterRowVisible) 0.dp else 8.dp,
                            start = sidePadding,
                            end = sidePadding,
                        ),
                    bottomSafeArea = bottomPadding,
                    areTilesBesideRing = areTilesBesideRing,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier =
            modifier
                .windowInsetsPadding(SearchBarDefaults.windowInsets)
                .padding(start = 16.dp, top = 8.dp, end = 16.dp)
                .fillMaxWidth()
                .focusRequester(focusRequester),
        placeholder = {
            Text(text = stringResource(Res.string.home_search_placeholder))
        },
        leadingIcon = {
            IconButton(
                onClick = onClose,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_arrow_back),
                    contentDescription =
                        stringResource(Res.string.home_search_close_content_desc),
                )
            }
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = {
                        onQueryChange("")
                    },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_close),
                        contentDescription =
                            stringResource(Res.string.home_search_clear_content_desc),
                    )
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        singleLine = true,
        shape = SearchBarDefaults.inputFieldShape,
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = SearchBarDefaults.colors().containerColor,
                unfocusedContainerColor = SearchBarDefaults.colors().containerColor,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(
    total: String,
    isTotalVisible: Boolean,
    selectedEntryTitle: String?,
    isGridMode: Boolean,
    onToggleGridMode: () -> Unit,
    isFilterRowVisible: Boolean,
    onFilterRowVisibilityChange: (Boolean) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier,
        title = {
            if (isTotalVisible) {
                TotalTitle(
                    total = total,
                    label =
                        selectedEntryTitle
                            ?: stringResource(Res.string.home_summary_monthly),
                )
            } else {
                Text(
                    text = stringResource(Res.string.home_title),
                )
            }
        },
        colors =
            if (isTotalVisible) {
                TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                )
            } else {
                TopAppBarDefaults.topAppBarColors()
            },
        actions = {
            IconButton(
                onClick = onSearchClick,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_search),
                    contentDescription =
                        stringResource(Res.string.home_search_content_desc),
                )
            }
            ToggleGridModeButton(
                onToggleGridMode = onToggleGridMode,
                isGridMode = isGridMode,
            )
            IconToggleButton(
                checked = isFilterRowVisible,
                onCheckedChange = onFilterRowVisibilityChange,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_filter_list),
                    contentDescription =
                        stringResource(Res.string.home_filter_content_desc),
                )
            }
        },
    )
}

/** Replaces the title when the ring with the total is scrolled away. */
@Composable
private fun TotalTitle(
    total: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        Text(text = total, maxLines = 1, modifier = Modifier.alignByBaseline())
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alignByBaseline(),
        )
    }
}
