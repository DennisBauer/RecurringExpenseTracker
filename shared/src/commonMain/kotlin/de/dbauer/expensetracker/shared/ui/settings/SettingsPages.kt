package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.dbauer.expensetracker.shared.data.SettingsPaneAbout
import de.dbauer.expensetracker.shared.data.SettingsPaneDefaultCurrency
import de.dbauer.expensetracker.shared.data.SettingsPaneLibraries
import de.dbauer.expensetracker.shared.data.SettingsPaneSync
import de.dbauer.expensetracker.shared.ui.about.AboutLibrariesScreen
import de.dbauer.expensetracker.shared.ui.about.AboutScreen
import de.dbauer.expensetracker.shared.ui.closePage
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
import recurringexpensetracker.shared.generated.resources.sync_title
import recurringexpensetracker.shared.generated.resources.top_app_bar_navigate_up_content_desc

/**
 * The pages that are opened from the settings.
 *
 * @param bottomBar stays visible on these pages in narrow windows
 * @param closeAfterCurrencySelection false if the settings stay visible beside the page
 */
internal fun NavGraphBuilder.settingsPages(
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    bottomBar: @Composable () -> Unit,
    closeAfterCurrencySelection: Boolean,
) {
    composable<SettingsPaneSync> {
        SettingsPage(
            title = stringResource(Res.string.sync_title),
            onNavigateBack = navController::closePage,
            snackbarHostState = snackbarHostState,
            bottomBar = bottomBar,
        ) { SyncScreen(snackbarHostState = snackbarHostState, modifier = it) }
    }
    composable<SettingsPaneAbout> {
        SettingsPage(
            title = stringResource(Res.string.settings_about_app),
            onNavigateBack = navController::closePage,
            snackbarHostState = snackbarHostState,
            bottomBar = bottomBar,
        ) { AboutScreen(onLibrariesClick = { navController.navigate(SettingsPaneLibraries) }, modifier = it) }
    }
    composable<SettingsPaneLibraries> {
        SettingsPage(
            title = stringResource(Res.string.settings_about_libraries),
            onNavigateBack = navController::closePage,
            snackbarHostState = snackbarHostState,
            bottomBar = bottomBar,
        ) { AboutLibrariesScreen(modifier = it) }
    }
    composable<SettingsPaneDefaultCurrency> {
        DefaultCurrencyPage(
            onNavigateBack = navController::closePage,
            closeAfterSelection = closeAfterCurrencySelection,
            snackbarHostState = snackbarHostState,
            bottomBar = bottomBar,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(
    title: String,
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    bottomBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = title) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.top_app_bar_navigate_up_content_desc),
                        )
                    }
                },
            )
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        modifier = modifier,
    ) { paddingValues -> content(Modifier.padding(paddingValues)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DefaultCurrencyPage(
    onNavigateBack: () -> Unit,
    closeAfterSelection: Boolean,
    snackbarHostState: SnackbarHostState,
    bottomBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel<SettingsViewModel>(),
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(searchActive) {
        if (searchActive) {
            focusRequester.requestFocus()
        }
    }

    Scaffold(
        topBar = {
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
                            onNavigateBack()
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
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        modifier = modifier,
    ) { paddingValues ->
        // Gets the same view model, because it belongs to the page.
        SettingsDefaultCurrencyScreen(
            onCurrencySelected = {
                if (closeAfterSelection) {
                    searchActive = false
                    viewModel.clearCurrencySearch()
                    onNavigateBack()
                }
            },
            modifier = Modifier.padding(paddingValues),
        )
    }
}
