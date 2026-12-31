package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import de.dbauer.expensetracker.shared.ui.NavigationTarget
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.settings_title

/** @param openTarget what is shown beside the settings */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    onClickTags: () -> Unit,
    onClickDefaultCurrency: () -> Unit,
    onClickSync: () -> Unit,
    onClickAbout: () -> Unit,
    biometricsChecked: Boolean,
    canUseBiometric: Boolean,
    canUseNotifications: Boolean,
    hasNotificationPermission: Boolean,
    onBiometricCheckedChange: (Boolean) -> Unit,
    requestNotificationPermission: () -> Unit,
    navigateToPermissionsSettings: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    openTarget: NavigationTarget? = null,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(text = stringResource(Res.string.settings_title)) }) },
        modifier = modifier,
    ) { paddingValues ->
        SettingsMainScreen(
            onClickTags = onClickTags,
            biometricsChecked = biometricsChecked,
            canUseBiometric = canUseBiometric,
            canUseNotifications = canUseNotifications,
            hasNotificationPermission = hasNotificationPermission,
            onBiometricCheckedChange = onBiometricCheckedChange,
            requestNotificationPermission = requestNotificationPermission,
            navigateToPermissionsSettings = navigateToPermissionsSettings,
            onClickDefaultCurrency = onClickDefaultCurrency,
            onClickSync = onClickSync,
            onClickAbout = onClickAbout,
            snackbarHostState = snackbarHostState,
            openTarget = openTarget,
            modifier = Modifier.padding(paddingValues),
        )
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
                onClickDefaultCurrency = {},
                onClickSync = {},
                onClickAbout = {},
                snackbarHostState = remember { SnackbarHostState() },
                openTarget = NavigationTarget.Tags,
            )
        }
    }
}
