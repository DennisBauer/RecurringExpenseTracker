package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import de.dbauer.expensetracker.shared.data.SettingsPane
import de.dbauer.expensetracker.shared.data.SettingsPaneAbout
import de.dbauer.expensetracker.shared.data.SettingsPaneDefaultCurrency
import de.dbauer.expensetracker.shared.data.SettingsPaneLibraries
import de.dbauer.expensetracker.shared.data.SettingsPaneSync
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.about.AboutLibrariesScreen
import de.dbauer.expensetracker.shared.ui.about.AboutScreen
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.SettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.settings_about_app
import recurringexpensetracker.shared.generated.resources.settings_about_libraries
import recurringexpensetracker.shared.generated.resources.settings_currency_clear_search_content_desc
import recurringexpensetracker.shared.generated.resources.settings_currency_close_search_content_desc
import recurringexpensetracker.shared.generated.resources.settings_currency_search_content_desc
import recurringexpensetracker.shared.generated.resources.settings_currency_search_placeholder
import recurringexpensetracker.shared.generated.resources.settings_default_currency
import recurringexpensetracker.shared.generated.resources.settings_title
import recurringexpensetracker.shared.generated.resources.sync_title
import recurringexpensetracker.shared.generated.resources.top_app_bar_navigate_up_content_desc

/** Allows to close the pages inside of the settings from outside, for example by a tap on their tab. */
class SettingsPages(private var closeWhenShown: Boolean = false) {
    internal var navController: NavController? = null
        set(value) {
            field = value
            if (value != null && closeWhenShown) close()
        }

    fun close() {
        val navController = navController
        // While the settings aren't shown, their open pages are only saved.
        closeWhenShown = navController == null
        navController?.popBackStack(SettingsPane, inclusive = false)
    }

    companion object {
        val Saver = Saver<SettingsPages, Boolean>(save = { it.closeWhenShown }, restore = { SettingsPages(it) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onClickTags: () -> Unit,
    biometricsChecked: Boolean,
    canUseBiometric: Boolean,
    canUseNotifications: Boolean,
    hasNotificationPermission: Boolean,
    onBiometricCheckedChange: (Boolean) -> Unit,
    requestNotificationPermission: () -> Unit,
    navigateToPermissionsSettings: () -> Unit,
    setTopAppBar: (@Composable () -> Unit) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    pages: SettingsPages = remember { SettingsPages() },
    openSyncScreen: Boolean = false,
    onSyncScreenOpen: () -> Unit = {},
) {
    val settingsNavController = rememberNavController()
    val currentOnSyncScreenOpen by rememberUpdatedState(onSyncScreenOpen)

    NavHost(
        navController = settingsNavController,
        startDestination = SettingsPane,
        modifier = modifier,
    ) {
        composable<SettingsPane> {
            setTopAppBar {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(Res.string.settings_title),
                        )
                    },
                )
            }
            SettingsMainScreen(
                onClickTags = onClickTags,
                biometricsChecked = biometricsChecked,
                canUseBiometric = canUseBiometric,
                canUseNotifications = canUseNotifications,
                hasNotificationPermission = hasNotificationPermission,
                onBiometricCheckedChange = onBiometricCheckedChange,
                requestNotificationPermission = requestNotificationPermission,
                navigateToPermissionsSettings = navigateToPermissionsSettings,
                onClickDefaultCurrency = { settingsNavController.navigate(SettingsPaneDefaultCurrency) },
                onClickSync = { settingsNavController.navigate(SettingsPaneSync) },
                onClickAbout = { settingsNavController.navigate(SettingsPaneAbout) },
                snackbarHostState = snackbarHostState,
            )
        }

        composable<SettingsPaneSync> {
            setTopAppBar {
                TopAppBar(
                    title = { Text(text = stringResource(Res.string.sync_title)) },
                    navigationIcon = {
                        IconButton(onClick = { settingsNavController.navigateUp() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription =
                                    stringResource(Res.string.top_app_bar_navigate_up_content_desc),
                            )
                        }
                    },
                )
            }
            SyncScreen(snackbarHostState = snackbarHostState)
        }

        composable<SettingsPaneAbout> {
            setTopAppBar {
                TopAppBar(
                    title = { Text(text = stringResource(Res.string.settings_about_app)) },
                    navigationIcon = {
                        IconButton(onClick = { settingsNavController.navigateUp() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription =
                                    stringResource(Res.string.top_app_bar_navigate_up_content_desc),
                            )
                        }
                    },
                )
            }
            AboutScreen(
                onLibrariesClick = { settingsNavController.navigate(SettingsPaneLibraries) },
            )
        }

        composable<SettingsPaneLibraries> {
            setTopAppBar {
                TopAppBar(
                    title = { Text(text = stringResource(Res.string.settings_about_libraries)) },
                    navigationIcon = {
                        IconButton(onClick = { settingsNavController.navigateUp() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                            )
                        }
                    },
                )
            }
            AboutLibrariesScreen()
        }

        composable<SettingsPaneDefaultCurrency> {
            val viewModel = koinViewModel<SettingsViewModel>()
            var searchActive by rememberSaveable { mutableStateOf(false) }
            val focusRequester = remember { FocusRequester() }

            LaunchedEffect(searchActive) {
                if (searchActive) {
                    focusRequester.requestFocus()
                }
            }

            setTopAppBar {
                TopAppBar(
                    title = {
                        if (searchActive) {
                            TextField(
                                value = viewModel.currencySearchQuery,
                                onValueChange = viewModel::onCurrencySearchQueryChange,
                                placeholder = {
                                    Text(
                                        stringResource(Res.string.settings_currency_search_placeholder),
                                    )
                                },
                                singleLine = true,
                                colors =
                                    TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        disabledContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                    ),
                                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                            )
                        } else {
                            Text(text = stringResource(Res.string.settings_default_currency))
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            if (searchActive) {
                                searchActive = false
                                viewModel.clearCurrencySearch()
                            } else {
                                settingsNavController.navigateUp()
                            }
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription =
                                    if (searchActive) {
                                        stringResource(Res.string.settings_currency_close_search_content_desc)
                                    } else {
                                        stringResource(Res.string.top_app_bar_navigate_up_content_desc)
                                    },
                            )
                        }
                    },
                    actions = {
                        if (!searchActive) {
                            IconButton(onClick = { searchActive = true }) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription =
                                        stringResource(
                                            Res.string.settings_currency_search_content_desc,
                                        ),
                                )
                            }
                        } else if (viewModel.currencySearchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.clearCurrencySearch() }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription =
                                        stringResource(
                                            Res.string.settings_currency_clear_search_content_desc,
                                        ),
                                )
                            }
                        }
                    },
                )
            }

            SettingsDefaultCurrencyScreen(
                onNavigateBack = {
                    searchActive = false
                    viewModel.clearCurrencySearch()
                    settingsNavController.navigateUp()
                },
                viewModel = viewModel,
            )
        }
    }

    // After the NavHost, which sets up the destinations first.
    DisposableEffect(pages, settingsNavController) {
        pages.navController = settingsNavController
        onDispose {
            // The settings can already be open again while the previous ones still fade out.
            if (pages.navController == settingsNavController) pages.navController = null
        }
    }
    LaunchedEffect(openSyncScreen) {
        if (openSyncScreen) {
            settingsNavController.navigate(SettingsPaneSync) { launchSingleTop = true }
            currentOnSyncScreenOpen()
        }
    }
}

@Preview(heightDp = 1400)
@Composable
private fun SettingsScreenPreview() {
    SettingsScreenPreviewContent(ThemeMode.Light)
}

@Preview(heightDp = 1400)
@Composable
private fun SettingsScreenDarkPreview() {
    SettingsScreenPreviewContent(ThemeMode.Dark)
}

@Preview(heightDp = 1400, locale = "de")
@Composable
private fun SettingsScreenGermanPreview() {
    SettingsScreenPreviewContent(ThemeMode.Light)
}

@Preview(heightDp = 2400, fontScale = 2f)
@Composable
private fun SettingsScreenLargeFontPreview() {
    SettingsScreenPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun SettingsScreenNothingAvailablePreview() {
    SettingsScreenPreviewContent(ThemeMode.Light, canUseBiometric = false, canUseNotifications = false)
}

@Composable
private fun SettingsScreenPreviewContent(
    themeMode: ThemeMode,
    canUseBiometric: Boolean = true,
    canUseNotifications: Boolean = true,
) {
    var checked by remember { mutableStateOf(false) }

    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface(modifier = Modifier.fillMaxSize()) {
            SettingsScreen(
                onClickTags = {},
                biometricsChecked = checked,
                canUseBiometric = canUseBiometric,
                canUseNotifications = canUseNotifications,
                hasNotificationPermission = false,
                onBiometricCheckedChange = { checked = it },
                requestNotificationPermission = {},
                navigateToPermissionsSettings = {},
                setTopAppBar = {},
                snackbarHostState = remember { SnackbarHostState() },
            )
        }
    }
}
