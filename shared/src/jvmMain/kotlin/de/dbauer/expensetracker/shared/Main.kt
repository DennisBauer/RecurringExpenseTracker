package de.dbauer.expensetracker.shared

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import de.dbauer.expensetracker.shared.di.platformModule
import de.dbauer.expensetracker.shared.di.sharedModule
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.sync.SyncCoordinator
import de.dbauer.expensetracker.shared.ui.MainContent
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.getDefaultTabRoute
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerTheme
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.compose.koinInject
import org.koin.core.context.startKoin

fun main() {
    val koin =
        startKoin {
            modules(sharedModule, platformModule)
        }.koin
    val startRoute = runBlocking { koin.get<IUserPreferencesRepository>().getDefaultTabRoute() }

    application {
        val userPreferencesRepository = koinInject<IUserPreferencesRepository>()
        val syncCoordinator = koinInject<SyncCoordinator>()
        val applicationScope = rememberCoroutineScope()

        val windowState = rememberWindowState()
        var isClosing by remember { mutableStateOf(false) }

        // Like leaving and opening the app on a phone.
        if (!windowState.isMinimized) {
            LaunchedEffect(syncCoordinator) { syncCoordinator.run() }
        }

        Window(
            onCloseRequest = {
                if (!isClosing) {
                    isClosing = true
                    // Exiting does not wait for the debounce, so the last changes are synced here.
                    applicationScope.launch {
                        syncCoordinator.flush()
                        exitApplication()
                    }
                }
            },
            state = windowState,
            title = "RecurringExpenseTracker",
        ) {
            val windowInfo = LocalWindowInfo.current
            LaunchedEffect(syncCoordinator, windowInfo) {
                snapshotFlow { windowInfo.isWindowFocused }
                    .filter { it }
                    // The window gets the focus when the app starts, which syncs anyway.
                    .drop(1)
                    .collect { syncCoordinator.onFocus() }
            }

            val isGridMode by userPreferencesRepository.gridMode.collectAsStateWithLifecycle()
            // Use theme based on user setting
            val selectedTheme by userPreferencesRepository.themeMode.collectAsStateWithLifecycle()
            val coroutineScope = rememberCoroutineScope()

            ExpenseTrackerTheme(themeMode = ThemeMode.fromInt(selectedTheme)) {
                MainContent(
                    startRoute = startRoute,
                    isGridMode = isGridMode,
                    biometricSecurity = false,
                    canUseBiometric = false,
                    canUseNotifications = false,
                    hasNotificationPermission = true,
                    toggleGridMode = {
                        coroutineScope.launch {
                            userPreferencesRepository.gridMode.save(!isGridMode)
                        }
                    },
                    onBiometricSecurityChange = {},
                    requestNotificationPermission = {},
                    navigateToPermissionsSettings = {},
                    updateWidget = {},
                )
            }
        }
    }
}
