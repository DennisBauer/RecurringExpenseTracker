package de.dbauer.expensetracker.shared.model.datastore

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import kotlinx.coroutines.flow.Flow

interface IUserPreferencesRepository {
    interface IPreference<T> {
        suspend fun save(value: T)

        fun get(): Flow<T>

        /** Only for places without a lifecycle, like the home screen widget. */
        @Composable
        fun collectAsState(): State<T>

        /** Pauses while the app isn't visible. */
        @Composable
        fun collectAsStateWithLifecycle(): State<T>
    }

    val gridMode: IPreference<Boolean>
    val showTagAmounts: IPreference<Boolean>
    val biometricSecurity: IPreference<Boolean>
    val defaultCurrency: IPreference<String>
    val showConvertedCurrency: IPreference<Boolean>
    val upcomingPaymentNotification: IPreference<Boolean>
    val themeMode: IPreference<Int>
    val defaultTab: IPreference<Int>
    val upcomingPaymentNotificationTime: IPreference<Int>
    val upcomingPaymentNotificationDaysAdvance: IPreference<Int>
    val widgetBackgroundTransparent: IPreference<Boolean>
    val whatsNewVersionShown: IPreference<Int>
    val upcomingPaymentHorizonMonths: IPreference<Int>
}
