package de.dbauer.expensetracker.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import de.dbauer.expensetracker.shared.conditional
import de.dbauer.expensetracker.shared.data.EditExpensePane
import de.dbauer.expensetracker.shared.data.ExpenseDetailsPane
import de.dbauer.expensetracker.shared.data.HomePane
import de.dbauer.expensetracker.shared.data.MainNavRoute
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.SettingsPane
import de.dbauer.expensetracker.shared.data.TagsPane
import de.dbauer.expensetracker.shared.data.UpcomingPane
import de.dbauer.expensetracker.shared.data.WhatsNew
import de.dbauer.expensetracker.shared.data.isInRoute
import de.dbauer.expensetracker.shared.model.ExpenseActions
import de.dbauer.expensetracker.shared.model.ExpenseAutoArchiver
import de.dbauer.expensetracker.shared.model.backup.IBackupService
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.sync.ISyncService
import de.dbauer.expensetracker.shared.model.sync.SyncState
import de.dbauer.expensetracker.shared.ui.editexpense.EditRecurringExpenseScreen
import de.dbauer.expensetracker.shared.ui.editexpense.UnsavedChangesDialog
import de.dbauer.expensetracker.shared.ui.expensedetails.ExpenseDetailsScreen
import de.dbauer.expensetracker.shared.ui.home.getTitle
import de.dbauer.expensetracker.shared.ui.home.getTotals
import de.dbauer.expensetracker.shared.ui.home.hasSpaceForTiles
import de.dbauer.expensetracker.shared.ui.settings.SettingsPages
import de.dbauer.expensetracker.shared.ui.settings.SettingsScreen
import de.dbauer.expensetracker.shared.ui.settings.SyncBanner
import de.dbauer.expensetracker.shared.ui.settings.isTemporaryProblem
import de.dbauer.expensetracker.shared.ui.settings.problemMessage
import de.dbauer.expensetracker.shared.ui.tags.TagsScreen
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.ui.upcomingexpenses.UpcomingPaymentsScreen
import de.dbauer.expensetracker.shared.ui.upcomingexpenses.rememberUpcomingListState
import de.dbauer.expensetracker.shared.ui.whatsnew.IWhatsNew
import de.dbauer.expensetracker.shared.viewmodel.MainNavigationViewModel
import de.dbauer.expensetracker.shared.viewmodel.RecurringExpenseViewModel
import de.dbauer.expensetracker.shared.viewmodel.UpcomingPaymentsViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_button_add
import recurringexpensetracker.shared.generated.resources.edit_expense_title
import recurringexpensetracker.shared.generated.resources.home_filter_chip_archived
import recurringexpensetracker.shared.generated.resources.home_filter_content_desc
import recurringexpensetracker.shared.generated.resources.home_search_clear_content_desc
import recurringexpensetracker.shared.generated.resources.home_search_close_content_desc
import recurringexpensetracker.shared.generated.resources.home_search_content_desc
import recurringexpensetracker.shared.generated.resources.home_search_placeholder
import recurringexpensetracker.shared.generated.resources.home_summary_monthly
import recurringexpensetracker.shared.generated.resources.home_title
import recurringexpensetracker.shared.generated.resources.snackbar_expense_archived
import recurringexpensetracker.shared.generated.resources.snackbar_expense_unarchived
import recurringexpensetracker.shared.generated.resources.snackbar_price_deleted
import recurringexpensetracker.shared.generated.resources.tags_delete_undo
import recurringexpensetracker.shared.generated.resources.upcoming_go_to_today
import recurringexpensetracker.shared.generated.resources.upcoming_title
import recurringexpensetracker.shared.generated.resources.whats_new_title

/** Wider than other content, because ring and tiles are next to each other. */
private val maxHomeWidth = 720.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainContent(
    isGridMode: Boolean,
    biometricSecurity: Boolean,
    canUseBiometric: Boolean,
    canUseNotifications: Boolean,
    hasNotificationPermission: Boolean,
    toggleGridMode: () -> Unit,
    onBiometricSecurityChange: (Boolean) -> Unit,
    requestNotificationPermission: () -> Unit,
    navigateToPermissionsSettings: () -> Unit,
    updateWidget: () -> Unit,
    modifier: Modifier = Modifier,
    startRoute: MainNavRoute = HomePane(),
    openExpenseId: Int? = null,
    mainNavigationViewModel: MainNavigationViewModel = koinViewModel<MainNavigationViewModel>(),
    whatsNew: IWhatsNew = koinInject<IWhatsNew>(),
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val backupService = koinInject<IBackupService>()
    val syncService = koinInject<ISyncService>()
    val syncState by syncService.state.collectAsState()
    var dismissedSyncState by remember { mutableStateOf<SyncState?>(null) }
    var openSyncScreen by remember { mutableStateOf(false) }
    val currentUpdateWidget by rememberUpdatedState(updateWidget)
    val expenseAutoArchiver = koinInject<ExpenseAutoArchiver>()
    val lifecycleOwner = LocalLifecycleOwner.current
    val autoArchivedMessage by rememberUpdatedState(stringResource(Res.string.snackbar_expense_archived))

    val expenseRepository = koinInject<IExpenseRepository>()
    val expenseActions = koinInject<ExpenseActions>()
    val expenseActionScope = rememberCoroutineScope()
    var expenseWithOptions by remember { mutableStateOf<RecurringExpenseData?>(null) }
    var expenseToDelete by remember { mutableStateOf<RecurringExpenseData?>(null) }
    val archivedMessage = stringResource(Res.string.snackbar_expense_archived)
    val unarchivedMessage = stringResource(Res.string.snackbar_expense_unarchived)
    val priceDeletedMessage = stringResource(Res.string.snackbar_price_deleted)
    val undoLabel = stringResource(Res.string.tags_delete_undo)
    val openOptions: (Int) -> Unit = { expenseId ->
        expenseActionScope.launch {
            expenseWithOptions = expenseRepository.getRecurringExpenseById(expenseId)
        }
    }

    suspend fun offerUndo(
        message: String,
        undo: suspend () -> Unit,
    ) {
        currentUpdateWidget()
        snackbarHostState.currentSnackbarData?.dismiss()
        val result =
            snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
        if (result == SnackbarResult.ActionPerformed) {
            undo()
            currentUpdateWidget()
        }
    }
    val changeArchived: (RecurringExpenseData) -> Unit = { expense ->
        expenseActionScope.launch {
            val isArchived = expense.archivedDate != null
            val undo = if (isArchived) expenseActions.unarchive(expense) else expenseActions.archive(expense)
            offerUndo(if (isArchived) unarchivedMessage else archivedMessage, undo)
        }
    }

    // Not part of the settings, because a restore continues after leaving them.
    LaunchedEffect(backupService) {
        backupService.restored.collect { currentUpdateWidget() }
    }
    LaunchedEffect(expenseAutoArchiver, lifecycleOwner) {
        val snackbarScope = this
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            expenseAutoArchiver.run {
                currentUpdateWidget()
                // No undo: the end date is over, so the expense would be archived again.
                snackbarScope.launch {
                    snackbarHostState.showSnackbar(
                        message = autoArchivedMessage,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }
    LaunchedEffect(syncState) {
        // The same problem has to be shown again if it comes back after it was solved.
        if (syncState is SyncState.Active || syncState == SyncState.Off) dismissedSyncState = null
    }

    expenseWithOptions?.let { expense ->
        ExpenseOptionsDialog(
            expense = expense,
            onDismiss = { expenseWithOptions = null },
            onEdit = { navController.navigate(EditExpensePane(expense.id)) },
            onDuplicate = { navController.navigate(EditExpensePane(duplicateFromId = expense.id)) },
            onArchiveChange = { changeArchived(expense) },
            onDelete = { expenseToDelete = expense },
        )
    }
    expenseToDelete?.let { expense ->
        DeleteExpenseDialog(
            onDismiss = { expenseToDelete = null },
            onConfirm = {
                // An open details screen closes itself.
                expenseActionScope.launch {
                    expenseActions.delete(expense)
                    currentUpdateWidget()
                }
            },
        )
    }

    val windowWidth = currentWindowWidth()
    val hasRail = windowWidth.hasRail && backStackEntry?.destination?.hasRoute<WhatsNew>() != true
    val selectedDestination =
        remember(backStackEntry) {
            // Without an entry the graph isn't set yet.
            backStackEntry?.let { navController.findMainDestination() }
        }
    val settingsPages = rememberSaveable(saver = SettingsPages.Saver) { SettingsPages() }
    val leaveEdit: (LeaveEditTarget) -> Unit = { target ->
        if (target != LeaveEditTarget.NewExpense) settingsPages.close()
        when (target) {
            LeaveEditTarget.Home -> navController.switchTo(HomePane())
            LeaveEditTarget.Upcoming -> navController.switchTo(UpcomingPane)
            LeaveEditTarget.Settings -> navController.switchTo(SettingsPane)
            LeaveEditTarget.NewExpense -> navController.openNewExpense()
        }
    }
    // Waits for the answer whether the input should be discarded.
    var leaveEditTarget by rememberSaveable { mutableStateOf<LeaveEditTarget?>(null) }
    val onLeaveEdit: (LeaveEditTarget) -> Unit = { target ->
        if (navController.hasUnsavedInput()) leaveEditTarget = target else leaveEdit(target)
    }
    val onDestinationClick: (MainNavRoute) -> Unit = { route ->
        onLeaveEdit(
            when (route) {
                is HomePane -> LeaveEditTarget.Home
                UpcomingPane -> LeaveEditTarget.Upcoming
                SettingsPane -> LeaveEditTarget.Settings
            },
        )
    }
    leaveEditTarget?.let { target ->
        UnsavedChangesDialog(
            onDiscard = {
                leaveEditTarget = null
                leaveEdit(target)
            },
            onDismiss = { leaveEditTarget = null },
        )
    }
    LaunchedEffect(backStackEntry) {
        // The form can close itself after saving, then there is nothing left to discard.
        if (backStackEntry != null && navController.findEditEntry() == null) leaveEditTarget = null
    }

    Row(modifier = modifier) {
        if (hasRail) {
            NavigationSideRail(
                selectedDestination = selectedDestination,
                onDestinationClick = onDestinationClick,
                onAddClick = { onLeaveEdit(LeaveEditTarget.NewExpense) },
            )
        }
        // The rail already keeps the distance at the start.
        val railInsets = NavigationRailDefaults.windowInsets.only(WindowInsetsSides.Start)
        Scaffold(
            modifier = Modifier.weight(1f).conditional(hasRail) { Modifier.consumeWindowInsets(railInsets) },
            topBar = {
                Column {
                    mainNavigationViewModel.topAppBar()
                    // Problems that solve themselves are only shown on the sync screen.
                    val problem = syncState.takeUnless { it.isTemporaryProblem }?.problemMessage()
                    val onList =
                        backStackEntry?.destination?.isInRoute<MainNavRoute>(HomePane(), UpcomingPane) == true
                    if (problem != null && onList && dismissedSyncState != syncState) {
                        SyncBanner(
                            message = stringResource(problem),
                            onOpen = {
                                openSyncScreen = true
                                navController.switchTo(SettingsPane)
                            },
                            onDismiss = { dismissedSyncState = syncState },
                        )
                    }
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) {
                    Snackbar(it)
                }
            },
            bottomBar = {
                if (!windowWidth.hasRail &&
                    backStackEntry
                        ?.destination
                        ?.isInRoute<MainNavRoute>(HomePane(), UpcomingPane, SettingsPane) == true
                ) {
                    BottomNavBar(
                        selectedDestination = selectedDestination,
                        onDestinationClick = onDestinationClick,
                    )
                }
            },
            floatingActionButton = {
                if (!windowWidth.hasRail &&
                    backStackEntry?.destination?.isInRoute<MainNavRoute>(HomePane(), UpcomingPane) == true
                ) {
                    FloatingActionButton(
                        onClick = {
                            navController.navigate(EditExpensePane())
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription =
                                stringResource(Res.string.edit_expense_button_add),
                        )
                    }
                } else if (!windowWidth.hasRail &&
                    backStackEntry?.destination?.hasRoute<ExpenseDetailsPane>() == true
                ) {
                    FloatingActionButton(
                        onClick = {
                            backStackEntry?.toRoute<ExpenseDetailsPane>()?.let {
                                navController.navigate(EditExpensePane(it.expenseId))
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(Res.string.edit_expense_title),
                        )
                    }
                }
            },
            content = { paddingValues ->
                NavHost(
                    navController = navController,
                    startDestination = startRoute,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    composable<HomePane> { backStackEntry ->
                        val homeRoute = backStackEntry.toRoute<HomePane>()
                        val recurringExpenseViewModel = koinViewModel<RecurringExpenseViewModel>()
                        var isSearchActive by rememberSaveable { mutableStateOf(false) }
                        val isFilterRowVisible = recurringExpenseViewModel.isFilterRowVisible
                        val showArchived by recurringExpenseViewModel.showArchived.collectAsState()

                        LaunchedEffect(homeRoute.showArchived) {
                            if (homeRoute.showArchived) {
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
                        val focusRequester = remember { FocusRequester() }

                        if (isSearchActive) {
                            mainNavigationViewModel.topAppBar = {
                                TextField(
                                    value = recurringExpenseViewModel.searchQuery,
                                    onValueChange = { recurringExpenseViewModel.onSearchQueryChanged(it) },
                                    modifier =
                                        Modifier
                                            .windowInsetsPadding(SearchBarDefaults.windowInsets)
                                            .padding(start = 16.dp, top = 8.dp, end = 16.dp)
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester),
                                    placeholder = {
                                        Text(text = stringResource(Res.string.home_search_placeholder))
                                    },
                                    leadingIcon = {
                                        IconButton(
                                            onClick = {
                                                recurringExpenseViewModel.onSearchQueryChanged("")
                                                isSearchActive = false
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription =
                                                    stringResource(Res.string.home_search_close_content_desc),
                                            )
                                        }
                                    },
                                    trailingIcon = {
                                        if (recurringExpenseViewModel.searchQuery.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    recurringExpenseViewModel.onSearchQueryChanged("")
                                                },
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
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

                            LaunchedEffect(Unit) {
                                focusRequester.requestFocus()
                            }
                        } else {
                            mainNavigationViewModel.topAppBar = {
                                TopAppBar(
                                    title = {
                                        if (isTotalScrolledAway) {
                                            TotalTitle(
                                                total = recurringExpenseViewModel.getTotals().monthly,
                                                label =
                                                    selectedEntry?.getTitle()
                                                        ?: stringResource(Res.string.home_summary_monthly),
                                            )
                                        } else {
                                            Text(
                                                text = stringResource(Res.string.home_title),
                                            )
                                        }
                                    },
                                    colors =
                                        if (isTotalScrolledAway) {
                                            TopAppBarDefaults.topAppBarColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                            )
                                        } else {
                                            TopAppBarDefaults.topAppBarColors()
                                        },
                                    actions = {
                                        IconButton(
                                            onClick = { isSearchActive = true },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Search,
                                                contentDescription =
                                                    stringResource(Res.string.home_search_content_desc),
                                            )
                                        }
                                        ToggleGridModeButton(
                                            onToggleGridMode = toggleGridMode,
                                            isGridMode = isGridMode,
                                        )
                                        IconToggleButton(
                                            checked = isFilterRowVisible,
                                            onCheckedChange = { checked ->
                                                recurringExpenseViewModel.onFilterRowVisibilityChange(checked)
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.FilterList,
                                                contentDescription =
                                                    stringResource(Res.string.home_filter_content_desc),
                                            )
                                        }
                                    },
                                )
                            }
                        }

                        val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                        // In narrow windows the last expense has to be reachable below the add button.
                        val bottomPadding =
                            when {
                                keyboardOpen -> 0.dp
                                windowWidth.hasRail -> 8.dp
                                else -> 80.dp
                            }
                        val layoutDirection = LocalLayoutDirection.current
                        BoxWithConstraints(
                            modifier =
                                Modifier
                                    .conditional(keyboardOpen) {
                                        Modifier
                                            .padding(
                                                start = paddingValues.calculateStartPadding(layoutDirection),
                                                end = paddingValues.calculateEndPadding(layoutDirection),
                                                top = paddingValues.calculateTopPadding(),
                                            ).imePadding()
                                    }.conditional(!keyboardOpen) {
                                        Modifier.padding(paddingValues)
                                    },
                        ) {
                            val minSidePadding = if (windowWidth.hasRail) 24.dp else 16.dp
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
                                    navController = navController,
                                    onExpenseLongClick = openOptions,
                                    state = scrollState,
                                    recurringExpenseViewModel = recurringExpenseViewModel,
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

                        LaunchedEffect(mainNavigationViewModel.shouldShowWhatsNew) {
                            if (mainNavigationViewModel.shouldShowWhatsNew &&
                                !backStackEntry.destination.hasRoute(WhatsNew::class)
                            ) {
                                navController.navigate(WhatsNew)
                                mainNavigationViewModel.onWhatsNewShown()
                            }
                        }
                    }
                    composable<UpcomingPane> {
                        val upcomingPaymentsViewModel = koinViewModel<UpcomingPaymentsViewModel>()
                        val upcomingPayments by upcomingPaymentsViewModel.upcomingPayments.collectAsState()
                        val listState = upcomingPayments?.let { rememberUpcomingListState(it) }
                        mainNavigationViewModel.topAppBar = {
                            TopAppBar(
                                title = {
                                    Text(
                                        text = stringResource(Res.string.upcoming_title),
                                    )
                                },
                                actions = {
                                    if (listState?.isAtStart == false) {
                                        val scope = rememberCoroutineScope()
                                        TextButton(onClick = { scope.launch { listState.scrollToStart() } }) {
                                            Text(text = stringResource(Res.string.upcoming_go_to_today))
                                        }
                                    }
                                },
                            )
                        }

                        UpcomingPaymentsScreen(
                            listState = listState,
                            navController = navController,
                            onExpenseLongClick = openOptions,
                            updateWidget = updateWidget,
                            upcomingPaymentsViewModel = upcomingPaymentsViewModel,
                            modifier = Modifier.padding(paddingValues),
                        )
                    }
                    composable<SettingsPane> {
                        var topAppBar by remember { mutableStateOf<@Composable () -> Unit>({}) }
                        SettingsScreen(
                            onClickTags = { navController.navigate(TagsPane) },
                            biometricsChecked = biometricSecurity,
                            onBiometricCheckedChange = onBiometricSecurityChange,
                            canUseBiometric = canUseBiometric,
                            canUseNotifications = canUseNotifications,
                            hasNotificationPermission = hasNotificationPermission,
                            requestNotificationPermission = requestNotificationPermission,
                            navigateToPermissionsSettings = navigateToPermissionsSettings,
                            snackbarHostState = snackbarHostState,
                            setTopAppBar = {
                                mainNavigationViewModel.topAppBar = it
                                topAppBar = it
                            },
                            modifier = Modifier.padding(paddingValues),
                            pages = settingsPages,
                            openSyncScreen = openSyncScreen,
                            onSyncScreenOpen = { openSyncScreen = false },
                        )
                        mainNavigationViewModel.topAppBar = topAppBar
                    }
                    composable<ExpenseDetailsPane> { backStackEntry ->
                        var topAppBar by remember { mutableStateOf<@Composable () -> Unit>({}) }
                        val expenseId = backStackEntry.toRoute<ExpenseDetailsPane>().expenseId
                        ExpenseDetailsScreen(
                            expenseId = expenseId,
                            canUseNotifications = canUseNotifications,
                            onClose = {
                                // Not while it is already closing, because that would leave the list as well.
                                if (navController.currentBackStackEntry == backStackEntry) {
                                    navController.navigateUp()
                                }
                            },
                            onEdit = { navController.navigate(EditExpensePane(expenseId)) },
                            onDuplicate = { navController.navigate(EditExpensePane(duplicateFromId = expenseId)) },
                            onArchiveChange = changeArchived,
                            onDelete = { expenseToDelete = it },
                            onPaymentChanged = updateWidget,
                            onSavePrice = { id, price, startDate, previousStartDate ->
                                expenseActionScope.launch {
                                    // An older "Undo" would bring back a price that no longer fits.
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    expenseActions.setPrice(id, price, startDate, previousStartDate)
                                    currentUpdateWidget()
                                }
                            },
                            onDeletePriceChange = { id, change ->
                                expenseActionScope.launch {
                                    offerUndo(
                                        priceDeletedMessage,
                                        expenseActions.deletePriceChange(id, change.startDate),
                                    )
                                }
                            },
                            setTopAppBar = {
                                mainNavigationViewModel.topAppBar = it
                                topAppBar = it
                            },
                            modifier = Modifier.padding(paddingValues),
                        )
                        mainNavigationViewModel.topAppBar = topAppBar
                    }
                    composable<EditExpensePane> { backStackEntry ->
                        var topAppBar by remember { mutableStateOf<@Composable () -> Unit>({}) }
                        val editExpensePane = backStackEntry.toRoute<EditExpensePane>()
                        EditRecurringExpenseScreen(
                            expenseId = editExpensePane.expenseId,
                            duplicateFromId = editExpensePane.duplicateFromId,
                            canUseNotifications = canUseNotifications,
                            onDismiss = {
                                // Saving takes a moment, so the tags may already be open on top of this screen, or
                                // it was already left and another form is open.
                                if (navController.findEditEntry() == backStackEntry) {
                                    navController.popBackStack<EditExpensePane>(inclusive = true)
                                }
                                updateWidget()
                            },
                            onEditTagsClick = {
                                navController.navigate(TagsPane)
                            },
                            setTopAppBar = {
                                mainNavigationViewModel.topAppBar = it
                                topAppBar = it
                            },
                            modifier = Modifier.padding(paddingValues).consumeWindowInsets(paddingValues),
                        )
                        mainNavigationViewModel.topAppBar = topAppBar
                    }
                    composable<TagsPane> {
                        var topAppBar by remember { mutableStateOf<@Composable () -> Unit>({}) }
                        TagsScreen(
                            onNavigateBack = {
                                navController.navigateUp()
                            },
                            setTopAppBar = {
                                mainNavigationViewModel.topAppBar = it
                                topAppBar = it
                            },
                            snackbarHostState = snackbarHostState,
                            modifier = Modifier.padding(paddingValues),
                        )
                        mainNavigationViewModel.topAppBar = topAppBar
                    }
                    composable<WhatsNew> {
                        mainNavigationViewModel.topAppBar = {
                            TopAppBar(
                                title = {
                                    Text(
                                        text = stringResource(Res.string.whats_new_title),
                                    )
                                },
                            )
                        }
                        whatsNew.WhatsNewUI(
                            onDismissRequest = {
                                mainNavigationViewModel.onWhatsNewShown()
                                navController.navigateUp()
                            },
                            modifier = Modifier.padding(paddingValues),
                        )
                    }
                }
                // After the NavHost, because navigating needs its graph. Saved, so that it isn't opened again
                // when the device is rotated.
                var isExpenseOpened by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(openExpenseId) {
                    if (openExpenseId != null && !isExpenseOpened) {
                        isExpenseOpened = true
                        navController.navigate(ExpenseDetailsPane(openExpenseId))
                    }
                }
            },
        )
    }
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

@Preview
@Composable
private fun MainActivityContentPreview() {
    var isGridMode by remember { mutableStateOf(false) }
    var biometricSecurity by remember { mutableStateOf(false) }
    ExpenseTrackerThemePreview {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            MainContent(
                isGridMode = isGridMode,
                toggleGridMode = { isGridMode = !isGridMode },
                biometricSecurity = biometricSecurity,
                canUseBiometric = true,
                canUseNotifications = true,
                hasNotificationPermission = true,
                onBiometricSecurityChange = { biometricSecurity = it },
                requestNotificationPermission = {},
                navigateToPermissionsSettings = {},
                updateWidget = {},
            )
        }
    }
}
