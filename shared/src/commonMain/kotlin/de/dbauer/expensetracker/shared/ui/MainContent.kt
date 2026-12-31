package de.dbauer.expensetracker.shared.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.createGraph
import androidx.navigation.toRoute
import de.dbauer.expensetracker.shared.conditional
import de.dbauer.expensetracker.shared.data.EditExpensePane
import de.dbauer.expensetracker.shared.data.EmptyPane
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
import de.dbauer.expensetracker.shared.ui.home.HomeScreen
import de.dbauer.expensetracker.shared.ui.settings.SettingsScreen
import de.dbauer.expensetracker.shared.ui.settings.SyncBanner
import de.dbauer.expensetracker.shared.ui.settings.isTemporaryProblem
import de.dbauer.expensetracker.shared.ui.settings.problemMessage
import de.dbauer.expensetracker.shared.ui.settings.settingsPages
import de.dbauer.expensetracker.shared.ui.tags.TagsScreen
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.ui.upcomingexpenses.UpcomingScreen
import de.dbauer.expensetracker.shared.ui.whatsnew.IWhatsNew
import de.dbauer.expensetracker.shared.viewmodel.MainNavigationViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_button_add
import recurringexpensetracker.shared.generated.resources.snackbar_expense_archived
import recurringexpensetracker.shared.generated.resources.snackbar_expense_unarchived
import recurringexpensetracker.shared.generated.resources.snackbar_price_deleted
import recurringexpensetracker.shared.generated.resources.tags_delete_undo
import recurringexpensetracker.shared.generated.resources.whats_new_title

private val NavigationTargetSaver =
    Saver<NavigationTarget?, String>(
        save = { target -> target?.let { Json.encodeToString(NavigationTarget.serializer(), it) } },
        restore = { Json.decodeFromString(NavigationTarget.serializer(), it) },
    )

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
    // The lists and the settings. Everything that is opened from there is in the content pane.
    val mainNavController = rememberNavController()
    val mainBackStackEntry by mainNavController.currentBackStackEntryAsState()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val backupService = koinInject<IBackupService>()
    val syncService = koinInject<ISyncService>()
    val syncState by syncService.state.collectAsStateWithLifecycle()
    var dismissedSyncState by remember { mutableStateOf<SyncState?>(null) }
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

    expenseToDelete?.let { expense ->
        DeleteExpenseDialog(
            onDismiss = { expenseToDelete = null },
            onConfirm = {
                navController.closeFormOfDeletedExpense(expense.id)
                // An open details screen closes itself.
                expenseActionScope.launch {
                    expenseActions.delete(expense)
                    currentUpdateWidget()
                }
            },
        )
    }

    val windowWidth = currentWindowWidth()
    val hasTwoPanes = windowWidth == WindowWidth.TwoPanes
    val isWhatsNewOpen = backStackEntry?.destination?.hasRoute<WhatsNew>() == true
    val hasRail = windowWidth.hasRail && !isWhatsNewOpen
    val selectedDestination =
        remember(mainBackStackEntry) {
            // Without an entry the graph isn't set yet.
            mainBackStackEntry?.let { mainNavController.findMainDestination() }
        }
    val isSettingsSelected = selectedDestination?.route == SettingsPane
    // Waits for the answer whether the input should be discarded.
    var waitingTarget by rememberSaveable(stateSaver = NavigationTargetSaver) { mutableStateOf(null) }
    val onNavigate: (NavigationTarget) -> Unit = { target ->
        if (navController.hasUnsavedInput()) {
            waitingTarget = target
        } else {
            navigateTo(target, mainNavController, navController)
        }
    }
    val onDestinationClick: (MainNavRoute) -> Unit = { route ->
        onNavigate(
            when (route) {
                is HomePane -> NavigationTarget.Home
                UpcomingPane -> NavigationTarget.Upcoming
                SettingsPane -> NavigationTarget.Settings
            },
        )
    }
    waitingTarget?.let { target ->
        UnsavedChangesDialog(
            onDiscard = {
                waitingTarget = null
                navigateTo(target, mainNavController, navController)
            },
            onDismiss = { waitingTarget = null },
        )
    }
    LaunchedEffect(backStackEntry) {
        // The form can close itself after saving, then there is nothing left to discard.
        if (backStackEntry != null && navController.findEditEntry() == null) waitingTarget = null
    }
    expenseWithOptions?.let { expense ->
        ExpenseOptionsDialog(
            expense = expense,
            onDismiss = { expenseWithOptions = null },
            onEdit = { onNavigate(NavigationTarget.EditExpense(expense.id)) },
            onDuplicate = { onNavigate(NavigationTarget.DuplicateExpense(expense.id)) },
            onArchiveChange = { changeArchived(expense) },
            onDelete = { expenseToDelete = expense },
        )
    }

    // Marked in the list or the settings beside it. A state, because otherwise every new value would create the graph
    // again.
    val openTarget by rememberUpdatedState(
        remember(backStackEntry, hasTwoPanes) { if (hasTwoPanes) navController.findOpenTarget() else null },
    )

    // Problems that solve themselves are only shown on the sync screen.
    val syncProblem = syncState.takeUnless { it.isTemporaryProblem }?.problemMessage()
    val syncBanner: @Composable () -> Unit = {
        if (syncProblem != null && dismissedSyncState != syncState) {
            SyncBanner(
                message = stringResource(syncProblem),
                onOpen = { onNavigate(NavigationTarget.Sync) },
                onDismiss = { dismissedSyncState = syncState },
            )
        }
    }
    val bottomBar: @Composable () -> Unit = {
        if (!windowWidth.hasRail) {
            BottomNavBar(
                selectedDestination = selectedDestination,
                onDestinationClick = onDestinationClick,
            )
        }
    }
    val mainGraphBuilder: NavGraphBuilder.() -> Unit = {
        composable<HomePane> { backStackEntry ->
            HomeScreen(
                isGridMode = isGridMode,
                toggleGridMode = toggleGridMode,
                onExpenseClick = { onNavigate(NavigationTarget.ExpenseDetails(it)) },
                onExpenseLongClick = openOptions,
                banner = syncBanner,
                openArchive = backStackEntry.toRoute<HomePane>().showArchived,
                openExpenseId = openTarget.expenseId,
            )
            LaunchedEffect(mainNavigationViewModel.shouldShowWhatsNew) {
                if (mainNavigationViewModel.shouldShowWhatsNew) {
                    navController.navigate(WhatsNew)
                    mainNavigationViewModel.onWhatsNewShown()
                }
            }
        }
        composable<UpcomingPane> {
            UpcomingScreen(
                onExpenseClick = { onNavigate(NavigationTarget.ExpenseDetails(it)) },
                onExpenseLongClick = openOptions,
                updateWidget = updateWidget,
                banner = syncBanner,
                openExpenseId = openTarget.expenseId,
            )
        }
        composable<SettingsPane> {
            SettingsScreen(
                onClickTags = { onNavigate(NavigationTarget.Tags) },
                onClickDefaultCurrency = { onNavigate(NavigationTarget.DefaultCurrency) },
                onClickSync = { onNavigate(NavigationTarget.Sync) },
                onClickAbout = { onNavigate(NavigationTarget.About) },
                biometricsChecked = biometricSecurity,
                onBiometricCheckedChange = onBiometricSecurityChange,
                canUseBiometric = canUseBiometric,
                canUseNotifications = canUseNotifications,
                hasNotificationPermission = hasNotificationPermission,
                requestNotificationPermission = requestNotificationPermission,
                navigateToPermissionsSettings = navigateToPermissionsSettings,
                snackbarHostState = snackbarHostState,
                openTarget = openTarget,
            )
        }
    }
    // Not left to the NavHost, because the rail needs the graph also while a restored page covers the main pane.
    mainNavController.setViewModelStore(checkNotNull(LocalViewModelStoreOwner.current).viewModelStore)
    val mainGraph =
        remember(startRoute, mainGraphBuilder) {
            mainNavController.createGraph(startDestination = startRoute, builder = mainGraphBuilder)
        }
    mainNavController.graph = mainGraph

    val mainPane: @Composable () -> Unit = {
        Scaffold(
            snackbarHost = { if (!hasTwoPanes) SnackbarHost(hostState = snackbarHostState) },
            bottomBar = bottomBar,
            floatingActionButton = {
                if (!windowWidth.hasRail &&
                    mainBackStackEntry?.destination?.isInRoute<MainNavRoute>(HomePane(), UpcomingPane) == true
                ) {
                    FloatingActionButton(onClick = { navController.navigate(EditExpensePane()) }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(Res.string.edit_expense_button_add),
                        )
                    }
                }
            },
        ) { paddingValues ->
            // The screens have their own top bar and keep the distance at the other sides.
            val bottomPadding = PaddingValues(bottom = paddingValues.calculateBottomPadding())
            val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            NavHost(
                navController = mainNavController,
                graph = mainGraph,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .conditional(keyboardOpen) { Modifier.imePadding() }
                        .conditional(!keyboardOpen) {
                            Modifier.padding(bottomPadding).consumeWindowInsets(bottomPadding)
                        },
            )
        }
    }

    Row(modifier = modifier) {
        if (hasRail) {
            NavigationSideRail(
                selectedDestination = selectedDestination,
                onDestinationClick = onDestinationClick,
                onAddClick = { onNavigate(NavigationTarget.NewExpense) },
            )
        }
        // The rail already keeps the distance at the start.
        val railInsets = NavigationRailDefaults.windowInsets.only(WindowInsetsSides.Start)
        TwoPaneLayout(
            hasTwoPanes = hasTwoPanes,
            isMainPaneVisible = !isWhatsNewOpen,
            isPageOpen = backStackEntry?.destination?.hasRoute<EmptyPane>() == false,
            mainPane = mainPane,
            emptyPane = {
                Scaffold(snackbarHost = { SnackbarHost(hostState = snackbarHostState) }) { paddingValues ->
                    EmptyPaneContent(
                        isBesideSettings = isSettingsSelected,
                        modifier = Modifier.padding(paddingValues),
                    )
                }
            },
            modifier = Modifier.weight(1f).conditional(hasRail) { Modifier.consumeWindowInsets(railInsets) },
        ) { startPage ->
            NavHost(
                navController = navController,
                startDestination = EmptyPane,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable<EmptyPane> { startPage() }
                composable<ExpenseDetailsPane> { backStackEntry ->
                    val expenseId = backStackEntry.toRoute<ExpenseDetailsPane>().expenseId
                    ExpenseDetailsScreen(
                        expenseId = expenseId,
                        canUseNotifications = canUseNotifications,
                        onClose = {
                            // Not while it is already closing, because that would leave the list as well.
                            if (navController.currentBackStackEntry == backStackEntry) {
                                navController.closePage()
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
                        snackbarHostState = snackbarHostState,
                    )
                }
                composable<EditExpensePane> { backStackEntry ->
                    val editExpensePane = backStackEntry.toRoute<EditExpensePane>()
                    EditRecurringExpenseScreen(
                        expenseId = editExpensePane.expenseId,
                        duplicateFromId = editExpensePane.duplicateFromId,
                        canUseNotifications = canUseNotifications,
                        onDismiss = {
                            if (navController.findEditEntry() == backStackEntry) {
                                navController.popBackStack<EditExpensePane>(inclusive = true)
                            }
                            updateWidget()
                        },
                        onSaved = { savedExpenseId ->
                            // Saving takes a moment, so the tags may already be open on top of this screen, or
                            // it was already left and another form is open.
                            if (navController.findEditEntry() == backStackEntry) {
                                navController.closeSavedForm(
                                    expenseId = savedExpenseId,
                                    // Beside the settings an expense would look out of place.
                                    showDetails = hasTwoPanes && !isSettingsSelected,
                                )
                            }
                            updateWidget()
                        },
                        onEditTagsClick = {
                            navController.navigate(TagsPane)
                        },
                        snackbarHostState = snackbarHostState,
                    )
                }
                composable<TagsPane> {
                    TagsScreen(
                        onNavigateBack = {
                            navController.closePage()
                        },
                        snackbarHostState = snackbarHostState,
                    )
                }
                settingsPages(
                    navController = navController,
                    snackbarHostState = snackbarHostState,
                    bottomBar = bottomBar,
                    closeAfterCurrencySelection = !hasTwoPanes,
                )
                composable<WhatsNew> {
                    Scaffold(
                        topBar = {
                            TopAppBar(title = { Text(text = stringResource(Res.string.whats_new_title)) })
                        },
                    ) { paddingValues ->
                        whatsNew.WhatsNewUI(
                            onDismissRequest = {
                                mainNavigationViewModel.onWhatsNewShown()
                                navController.closePage()
                            },
                            modifier = Modifier.padding(paddingValues),
                        )
                    }
                }
            }
            // After the NavHost, because navigating needs its graph. Saved, so that it isn't opened again when the
            // device is rotated.
            var isExpenseOpened by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(openExpenseId) {
                if (openExpenseId != null && !isExpenseOpened) {
                    isExpenseOpened = true
                    navController.navigate(ExpenseDetailsPane(openExpenseId))
                }
            }
        }
    }
}

private val NavigationTarget?.expenseId: Int?
    get() = (this as? NavigationTarget.ExpenseDetails)?.expenseId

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
