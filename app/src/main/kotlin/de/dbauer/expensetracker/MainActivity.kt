package de.dbauer.expensetracker

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import de.dbauer.expensetracker.model.notification.NotificationLoopReceiver
import de.dbauer.expensetracker.model.notification.startAlarmLooper
import de.dbauer.expensetracker.security.BiometricResult
import de.dbauer.expensetracker.security.allowedAuthenticators
import de.dbauer.expensetracker.security.canUseBiometric
import de.dbauer.expensetracker.security.rememberBiometricPrompt
import de.dbauer.expensetracker.shared.data.MainNavRoute
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.notification.ExpenseNotificationManager
import de.dbauer.expensetracker.shared.model.sync.SyncCoordinator
import de.dbauer.expensetracker.shared.ui.MainContent
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.getDefaultTabRoute
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerTheme
import de.dbauer.expensetracker.viewmodel.MainActivityViewModel
import de.dbauer.expensetracker.widget.UpcomingPaymentsWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.stringResource
import org.koin.android.ext.android.get
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.biometric_prompt_manager_unlock

class MainActivity : ComponentActivity() {
    private val userPreferencesRepository = get<IUserPreferencesRepository>()
    private val expenseNotificationManager = get<ExpenseNotificationManager>()
    private val syncCoordinator = get<SyncCoordinator>()
    private val mainActivityViewModel: MainActivityViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val canUseBiometric = canUseBiometric(this)
        val startRoute: MainNavRoute =
            IntentCompat
                .getSerializableExtra(intent, EXTRA_START_ROUTE, String::class.java)
                ?.let { jsonString ->
                    Json.decodeFromString(jsonString)
                }
                ?: runBlocking { userPreferencesRepository.getDefaultTabRoute() }

        val invalidExpenseId = -1
        val expenseId = intent.getIntExtra(EXTRA_EXPENSE_ID, invalidExpenseId)
        if (expenseId != invalidExpenseId) {
            lifecycleScope.launch {
                expenseNotificationManager.markNotificationAsShown(expenseId)
            }
        }

        val openExpenseId =
            intent.getIntExtra(EXTRA_OPEN_EXPENSE_ID, invalidExpenseId).takeIf { it != invalidExpenseId }

        // Syncs while the app is visible and once more when it is left.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                syncCoordinator.run()
            }
        }

        // Register on change for upcoming payment notification and reschedule alarm looper
        lifecycleScope.launch {
            userPreferencesRepository.upcomingPaymentNotification.get().collect {
                startAlarmLooper(NotificationLoopReceiver::class.java)
            }
        }
        lifecycleScope.launch {
            userPreferencesRepository.upcomingPaymentNotificationTime.get().collect {
                startAlarmLooper(NotificationLoopReceiver::class.java)
            }
        }

        setContent {
            val isGridMode by userPreferencesRepository.gridMode.collectAsStateWithLifecycle()
            val biometricSecurity by userPreferencesRepository.biometricSecurity.collectAsStateWithLifecycle()

            val notificationPermission = rememberNotificationPermission()
            val showBiometricPrompt = rememberUnlockPrompt()

            // Use theme based on user setting
            val selectedTheme by userPreferencesRepository.themeMode.collectAsStateWithLifecycle()
            val useDarkTheme =
                when (selectedTheme) {
                    ThemeMode.Dark.value, ThemeMode.Amoled.value -> true
                    ThemeMode.Light.value -> false
                    else -> isSystemInDarkTheme()
                }
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !useDarkTheme
                }
            }

            ExpenseTrackerTheme(themeMode = ThemeMode.fromInt(selectedTheme)) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    if (biometricSecurity && !mainActivityViewModel.isUnlocked) {
                        LaunchedEffect(Unit) {
                            if (!mainActivityViewModel.isPromptOpen) {
                                showBiometricPrompt()
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Button(onClick = showBiometricPrompt) {
                                Text(text = stringResource(Res.string.biometric_prompt_manager_unlock))
                            }
                        }
                    } else {
                        MainContent(
                            isGridMode = isGridMode,
                            biometricSecurity = biometricSecurity,
                            canUseBiometric = canUseBiometric,
                            canUseNotifications = true,
                            hasNotificationPermission = notificationPermission.isGranted,
                            toggleGridMode = {
                                lifecycleScope.launch {
                                    userPreferencesRepository.gridMode.save(!isGridMode)
                                }
                            },
                            onBiometricSecurityChange = {
                                lifecycleScope.launch {
                                    userPreferencesRepository.biometricSecurity.save(it)
                                }
                            },
                            requestNotificationPermission = notificationPermission.request,
                            navigateToPermissionsSettings = {
                                navigateToNotificationPermissionSettings()
                            },
                            updateWidget = {
                                lifecycleScope.launch(Dispatchers.Main.immediate) {
                                    GlanceAppWidgetManager(
                                        context = this@MainActivity,
                                    ).getGlanceIds(UpcomingPaymentsWidget::class.java).forEach {
                                        UpcomingPaymentsWidget().update(this@MainActivity, it)
                                    }
                                }
                            },
                            startRoute = startRoute,
                            openExpenseId = openExpenseId,
                        )
                    }
                }
            }
        }
    }

    /** Returns a function that asks the user to unlock the app, or to set up a lock if the device has none. */
    @Composable
    private fun rememberUnlockPrompt(): () -> Unit {
        // The setup and the prompt need each other.
        lateinit var showPrompt: () -> Unit
        val setup =
            rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                if (it.resultCode == FINISH_TASK_WITH_ACTIVITY) {
                    showPrompt()
                } else if (it.resultCode == RESULT_CANCELED) {
                    turnOffBiometricSecurity()
                }
            }
        val biometricPrompt =
            rememberBiometricPrompt { result ->
                mainActivityViewModel.isPromptOpen = result is BiometricResult.AuthenticationFailed
                when (result) {
                    is BiometricResult.AuthenticationError -> {
                        Log.e(TAG, result.error)
                    }

                    BiometricResult.AuthenticationFailed -> {
                        Log.e(TAG, "Authentication failed")
                    }

                    BiometricResult.AuthenticationNotSet -> {
                        openBiometricSetup(setup)
                    }

                    BiometricResult.AuthenticationSuccess -> {
                        Log.i(TAG, "Authentication Success")
                        mainActivityViewModel.isUnlocked = true
                    }

                    BiometricResult.FeatureUnavailable -> {
                        Log.i(TAG, "Authentication unavailable")
                    }

                    BiometricResult.HardwareUnavailable -> {
                        Log.i(TAG, "Hardware not available")
                    }
                }
            }
        showPrompt = {
            mainActivityViewModel.isPromptOpen = true
            biometricPrompt()
        }
        return showPrompt
    }

    private fun openBiometricSetup(setup: ActivityResultLauncher<Intent>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setup.launch(
                Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                    putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, allowedAuthenticators)
                },
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // open old setup settings dialog
            @Suppress("DEPRECATION")
            setup.launch(Intent(Settings.ACTION_FINGERPRINT_ENROLL))
        } else {
            // open security settings
            try {
                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (_: ActivityNotFoundException) {
            } finally {
                turnOffBiometricSecurity()
            }
        }
    }

    private fun turnOffBiometricSecurity() {
        lifecycleScope.launch {
            userPreferencesRepository.biometricSecurity.save(false)
        }
    }

    private fun navigateToNotificationPermissionSettings() {
        startActivity(
            Intent().apply {
                setAction(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            },
        )
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val FINISH_TASK_WITH_ACTIVITY = 2
        private const val EXTRA_EXPENSE_ID = "intent_expense_id"
        private const val EXTRA_OPEN_EXPENSE_ID = "intent_open_expense_id"
        private const val EXTRA_START_ROUTE = "intent_start_route"

        /**
         * @param notificationExpenseId the expense whose notification was opened, to not show it again
         * @param openExpenseId the expense to show the details of, on top of [startRoute]
         */
        fun newInstance(
            context: Context,
            startRoute: MainNavRoute?,
            notificationExpenseId: Int? = null,
            openExpenseId: Int? = null,
        ): Intent {
            return Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                notificationExpenseId?.let { putExtra(EXTRA_EXPENSE_ID, it) }
                openExpenseId?.let { putExtra(EXTRA_OPEN_EXPENSE_ID, it) }
                if (startRoute != null) {
                    putExtra(EXTRA_START_ROUTE, Json.encodeToString(startRoute))
                }
            }
        }
    }
}
