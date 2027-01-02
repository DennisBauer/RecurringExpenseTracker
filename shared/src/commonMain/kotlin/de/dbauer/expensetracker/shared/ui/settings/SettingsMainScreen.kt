package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dbauer.expensetracker.shared.ui.DefaultTab
import de.dbauer.expensetracker.shared.ui.NavigationTarget
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.UpcomingHorizon
import de.dbauer.expensetracker.shared.ui.elements.TimePickerDialog
import de.dbauer.expensetracker.shared.ui.elements.centeredContent
import de.dbauer.expensetracker.shared.viewmodel.SettingsViewModel
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.bottom_nav_home
import recurringexpensetracker.shared.generated.resources.bottom_nav_upcoming
import recurringexpensetracker.shared.generated.resources.dialog_ok
import recurringexpensetracker.shared.generated.resources.ic_attach_money
import recurringexpensetracker.shared.generated.resources.ic_currency_exchange
import recurringexpensetracker.shared.generated.resources.ic_dark_mode
import recurringexpensetracker.shared.generated.resources.ic_date_range
import recurringexpensetracker.shared.generated.resources.ic_fingerprint
import recurringexpensetracker.shared.generated.resources.ic_hourglass_empty
import recurringexpensetracker.shared.generated.resources.ic_info
import recurringexpensetracker.shared.generated.resources.ic_notifications
import recurringexpensetracker.shared.generated.resources.ic_rocket
import recurringexpensetracker.shared.generated.resources.ic_schedule
import recurringexpensetracker.shared.generated.resources.ic_tag
import recurringexpensetracker.shared.generated.resources.settings_about
import recurringexpensetracker.shared.generated.resources.settings_about_app
import recurringexpensetracker.shared.generated.resources.settings_currency
import recurringexpensetracker.shared.generated.resources.settings_default_currency
import recurringexpensetracker.shared.generated.resources.settings_default_tab
import recurringexpensetracker.shared.generated.resources.settings_general
import recurringexpensetracker.shared.generated.resources.settings_notifications
import recurringexpensetracker.shared.generated.resources.settings_notifications_missing_permission_subtitle
import recurringexpensetracker.shared.generated.resources.settings_notifications_missing_permission_title
import recurringexpensetracker.shared.generated.resources.settings_notifications_schedule_days
import recurringexpensetracker.shared.generated.resources.settings_notifications_schedule_days_subtitle
import recurringexpensetracker.shared.generated.resources.settings_notifications_schedule_one_day_subtitle
import recurringexpensetracker.shared.generated.resources.settings_notifications_schedule_time
import recurringexpensetracker.shared.generated.resources.settings_notifications_subtitle
import recurringexpensetracker.shared.generated.resources.settings_notifications_upcoming
import recurringexpensetracker.shared.generated.resources.settings_security_biometric_lock
import recurringexpensetracker.shared.generated.resources.settings_show_converted_currency
import recurringexpensetracker.shared.generated.resources.settings_system_default
import recurringexpensetracker.shared.generated.resources.settings_theme_mode
import recurringexpensetracker.shared.generated.resources.settings_theme_mode_amoled
import recurringexpensetracker.shared.generated.resources.settings_theme_mode_dark
import recurringexpensetracker.shared.generated.resources.settings_theme_mode_follow_system
import recurringexpensetracker.shared.generated.resources.settings_theme_mode_light
import recurringexpensetracker.shared.generated.resources.settings_title_security
import recurringexpensetracker.shared.generated.resources.settings_upcoming_horizon
import recurringexpensetracker.shared.generated.resources.settings_upcoming_horizon_10_years
import recurringexpensetracker.shared.generated.resources.settings_upcoming_horizon_1_month
import recurringexpensetracker.shared.generated.resources.settings_upcoming_horizon_1_year
import recurringexpensetracker.shared.generated.resources.settings_upcoming_horizon_2_years
import recurringexpensetracker.shared.generated.resources.settings_upcoming_horizon_3_months
import recurringexpensetracker.shared.generated.resources.settings_upcoming_horizon_5_years
import recurringexpensetracker.shared.generated.resources.settings_upcoming_horizon_6_months
import recurringexpensetracker.shared.generated.resources.tags_screen_title

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsMainScreen(
    onClickTags: () -> Unit,
    biometricsChecked: Boolean,
    canUseBiometric: Boolean,
    canUseNotifications: Boolean,
    hasNotificationPermission: Boolean,
    onBiometricCheckedChange: (Boolean) -> Unit,
    requestNotificationPermission: () -> Unit,
    navigateToPermissionsSettings: () -> Unit,
    onClickDefaultCurrency: () -> Unit,
    onClickSync: () -> Unit,
    onClickAbout: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    openTarget: NavigationTarget? = null,
    viewModel: SettingsViewModel = koinViewModel<SettingsViewModel>(),
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .centeredContent()
                .padding(bottom = 16.dp),
    ) {
        GeneralSettings(onClickTags = onClickTags, isTagsOpen = openTarget == NavigationTarget.Tags)
        SettingsGroup(header = Res.string.settings_currency) {
            SettingsClickableElement(
                title = stringResource(Res.string.settings_default_currency),
                value =
                    viewModel.selectedCurrencyName.ifEmpty {
                        stringResource(Res.string.settings_system_default)
                    },
                onClick = onClickDefaultCurrency,
                icon = Res.drawable.ic_attach_money,
                isOpen = openTarget == NavigationTarget.DefaultCurrency,
            )
            SettingsClickableElementWithToggle(
                title = stringResource(Res.string.settings_show_converted_currency),
                checked = viewModel.showConvertedCurrency.collectAsStateWithLifecycle().value,
                icon = Res.drawable.ic_currency_exchange,
                onCheckedChange = viewModel::onShowConvertedCurrency,
            )
        }

        if (canUseBiometric) {
            SettingsGroup(header = Res.string.settings_title_security) {
                SettingsClickableElementWithToggle(
                    title = stringResource(Res.string.settings_security_biometric_lock),
                    checked = biometricsChecked,
                    onCheckedChange = onBiometricCheckedChange,
                    icon = Res.drawable.ic_fingerprint,
                )
            }
        }

        if (canUseNotifications) {
            NotificationSettings(
                hasNotificationPermission = hasNotificationPermission,
                requestNotificationPermission = requestNotificationPermission,
                navigateToPermissionsSettings = navigateToPermissionsSettings,
            )
        }

        BackupSettings(snackbarHostState = snackbarHostState)
        SyncSettings(onClick = onClickSync, isOpen = openTarget == NavigationTarget.Sync)
        SettingsGroup(header = Res.string.settings_about) {
            SettingsClickableElement(
                title = stringResource(Res.string.settings_about_app),
                onClick = onClickAbout,
                icon = Res.drawable.ic_info,
                isOpen = openTarget == NavigationTarget.About,
            )
        }
    }
    if (viewModel.showThemeSelectionDialog) {
        val selectedTheme by viewModel.selectedThemeMode.collectAsStateWithLifecycle(ThemeMode.FollowSystem)
        SettingsChoiceSheet(
            title = stringResource(Res.string.settings_theme_mode),
            options = listOf(ThemeMode.FollowSystem, ThemeMode.Dark, ThemeMode.Light, ThemeMode.Amoled),
            selected = selectedTheme,
            label = { stringResource(it.labelRes()) },
            onSelect = viewModel::onSelectTheme,
            onDismiss = viewModel::onDismissThemeSelectionDialog,
        )
    } else if (viewModel.showDefaultTabSelectionDialog) {
        val defaultTab by viewModel.selectedDefaultTab.collectAsStateWithLifecycle(DefaultTab.Home)
        SettingsChoiceSheet(
            title = stringResource(Res.string.settings_default_tab),
            options = listOf(DefaultTab.Home, DefaultTab.Upcoming),
            selected = defaultTab,
            label = { stringResource(it.labelRes()) },
            onSelect = viewModel::onSelectDefaultTab,
            onDismiss = viewModel::onDismissDefaultTabSelectionDialog,
        )
    } else if (viewModel.showUpcomingHorizonSelectionDialog) {
        val upcomingHorizon by viewModel.selectedUpcomingHorizon
            .collectAsStateWithLifecycle(UpcomingHorizon.TenYears)
        SettingsChoiceSheet(
            title = stringResource(Res.string.settings_upcoming_horizon),
            options = UpcomingHorizon.entries,
            selected = upcomingHorizon,
            label = { stringResource(it.labelRes()) },
            onSelect = viewModel::onSelectUpcomingHorizon,
            onDismiss = viewModel::onDismissUpcomingHorizonSelectionDialog,
        )
    } else if (viewModel.upcomingPaymentNotificationTimePickerDialog) {
        val timePickerState =
            rememberTimePickerState(
                initialHour = 8,
                initialMinute = 0,
            )
        val upcomingPaymentNotificationTime by viewModel.upcomingPaymentNotificationTime
            .collectAsStateWithLifecycle()
        upcomingPaymentNotificationTime.takeIf { it >= 0 }?.let { initialTime ->
            timePickerState.hour = initialTime / 60
            timePickerState.minute = initialTime % 60
        }
        TimePickerDialog(
            onDismiss = viewModel::onDismissUpcomingPaymentNotificationTimePickerDialog,
            onConfirm = viewModel::onConfirmUpcomingPaymentNotificationTimePickerDialog,
            timePickerState = timePickerState,
        )
    } else if (viewModel.upcomingPaymentNotificationDaysAdvanceDialog) {
        val upcomingPaymentNotificationDaysAdvance by viewModel.upcomingPaymentNotificationDaysAdvance
            .collectAsStateWithLifecycle()
        var days by rememberSaveable { mutableStateOf("") }
        upcomingPaymentNotificationDaysAdvance.takeIf { it >= 0 }?.let { daysAdvance ->
            days = daysAdvance.toString()
        }
        var inputError by rememberSaveable { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = viewModel::onDismissUpcomingPaymentNotificationDaysAdvanceDialog,
            text = {
                TextField(
                    value = days,
                    onValueChange = {
                        if (it.matches(Regex("\\d{0,2}"))) {
                            days = it
                            inputError = false
                        }
                    },
                    label = {
                        Text(
                            text = stringResource(Res.string.settings_notifications_schedule_days),
                        )
                    },
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next,
                        ),
                    singleLine = true,
                    isError = inputError,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val daysOrNull = days.toIntOrNull()
                        if (daysOrNull != null && daysOrNull >= 0) {
                            viewModel.onConfirmUpcomingPaymentNotificationDaysAdvanceDialog(daysOrNull)
                        } else {
                            inputError = true
                        }
                    },
                ) {
                    Text(text = stringResource(Res.string.dialog_ok))
                }
            },
        )
    }
}

@Composable
private fun GeneralSettings(
    onClickTags: () -> Unit,
    isTagsOpen: Boolean,
    viewModel: SettingsViewModel = koinViewModel<SettingsViewModel>(),
) {
    val selectedTheme by viewModel.selectedThemeMode.collectAsStateWithLifecycle(ThemeMode.FollowSystem)
    val defaultTab by viewModel.selectedDefaultTab.collectAsStateWithLifecycle(DefaultTab.Home)
    val upcomingHorizon by viewModel.selectedUpcomingHorizon.collectAsStateWithLifecycle(UpcomingHorizon.TenYears)
    val tagCount by viewModel.tagCount.collectAsStateWithLifecycle(null)

    SettingsGroup(header = Res.string.settings_general) {
        SettingsClickableElement(
            title = stringResource(Res.string.settings_theme_mode),
            value = stringResource(selectedTheme.labelRes()),
            onClick = viewModel::onClickThemeSelection,
            icon = Res.drawable.ic_dark_mode,
        )
        SettingsClickableElement(
            title = stringResource(Res.string.settings_default_tab),
            value = stringResource(defaultTab.labelRes()),
            onClick = viewModel::onClickDefaultTabSelection,
            icon = Res.drawable.ic_rocket,
        )
        SettingsClickableElement(
            title = stringResource(Res.string.settings_upcoming_horizon),
            value = stringResource(upcomingHorizon.labelRes()),
            onClick = viewModel::onClickUpcomingHorizonSelection,
            icon = Res.drawable.ic_hourglass_empty,
        )
        SettingsClickableElement(
            title = stringResource(Res.string.tags_screen_title),
            value = tagCount?.toString().orEmpty(),
            onClick = onClickTags,
            icon = Res.drawable.ic_tag,
            isOpen = isTagsOpen,
        )
    }
}

@Composable
private fun NotificationSettings(
    hasNotificationPermission: Boolean,
    requestNotificationPermission: () -> Unit,
    navigateToPermissionsSettings: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel<SettingsViewModel>(),
) {
    val notificationsEnabled by viewModel.upcomingPaymentNotification.collectAsStateWithLifecycle()
    val notificationTime by viewModel.upcomingPaymentNotificationTime.collectAsStateWithLifecycle()
    val daysInAdvance by viewModel.upcomingPaymentNotificationDaysAdvance.collectAsStateWithLifecycle()

    SettingsGroup(header = Res.string.settings_notifications) {
        SettingsClickableElementWithToggle(
            title = stringResource(Res.string.settings_notifications_upcoming),
            subtitle = stringResource(Res.string.settings_notifications_subtitle),
            checked = notificationsEnabled,
            onCheckedChange = {
                viewModel.onUpcomingPaymentNotification(it)
                if (it && !hasNotificationPermission) {
                    requestNotificationPermission()
                }
            },
            icon = Res.drawable.ic_notifications,
        )
        AnimatedVisibility(notificationsEnabled) {
            Column {
                if (!hasNotificationPermission) {
                    SettingsMissingPermissionElement(
                        title = stringResource(Res.string.settings_notifications_missing_permission_title),
                        subtitle = stringResource(Res.string.settings_notifications_missing_permission_subtitle),
                        onClick = navigateToPermissionsSettings,
                    )
                }
                SettingsClickableElement(
                    title = stringResource(Res.string.settings_notifications_schedule_time),
                    value = LocalTime(notificationTime / 60, notificationTime % 60).toString(),
                    onClick = viewModel::onUpcomingPaymentNotificationTimeSelection,
                    icon = Res.drawable.ic_schedule,
                )
                SettingsClickableElement(
                    title = stringResource(Res.string.settings_notifications_schedule_days),
                    value =
                        if (daysInAdvance == 1) {
                            stringResource(Res.string.settings_notifications_schedule_one_day_subtitle)
                        } else {
                            stringResource(
                                Res.string.settings_notifications_schedule_days_subtitle,
                                daysInAdvance,
                            )
                        },
                    onClick = viewModel::onUpcomingPaymentNotificationDaysAdvanceSelection,
                    icon = Res.drawable.ic_date_range,
                )
            }
        }
    }
}

private fun ThemeMode.labelRes() =
    when (this) {
        ThemeMode.FollowSystem -> Res.string.settings_theme_mode_follow_system
        ThemeMode.Dark -> Res.string.settings_theme_mode_dark
        ThemeMode.Light -> Res.string.settings_theme_mode_light
        ThemeMode.Amoled -> Res.string.settings_theme_mode_amoled
    }

private fun DefaultTab.labelRes() =
    when (this) {
        DefaultTab.Home -> Res.string.bottom_nav_home
        DefaultTab.Upcoming -> Res.string.bottom_nav_upcoming
    }

private fun UpcomingHorizon.labelRes() =
    when (this) {
        UpcomingHorizon.OneMonth -> Res.string.settings_upcoming_horizon_1_month
        UpcomingHorizon.ThreeMonths -> Res.string.settings_upcoming_horizon_3_months
        UpcomingHorizon.SixMonths -> Res.string.settings_upcoming_horizon_6_months
        UpcomingHorizon.OneYear -> Res.string.settings_upcoming_horizon_1_year
        UpcomingHorizon.TwoYears -> Res.string.settings_upcoming_horizon_2_years
        UpcomingHorizon.FiveYears -> Res.string.settings_upcoming_horizon_5_years
        UpcomingHorizon.TenYears -> Res.string.settings_upcoming_horizon_10_years
    }
