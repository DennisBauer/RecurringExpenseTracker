package de.dbauer.expensetracker

import android.app.Application
import android.os.Build
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import de.dbauer.expensetracker.di.appModule
import de.dbauer.expensetracker.shared.di.platformModule
import de.dbauer.expensetracker.shared.di.sharedModule
import de.dbauer.expensetracker.shared.model.sync.ISyncService
import de.dbauer.expensetracker.widget.UpcomingPaymentsWidget
import de.dbauer.expensetracker.widget.UpcomingPaymentsWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class ExpenseTrackerApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidContext(this@ExpenseTrackerApplication)
            modules(
                sharedModule,
                platformModule,
                appModule,
            )
        }
        // Not in the activity: a sync may finish while the app is locked or after it was left.
        applicationScope.launch {
            get<ISyncService>().changesApplied.collect {
                UpcomingPaymentsWidget().updateAll(applicationContext)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val mainScope = MainScope()
            mainScope
                .launch {
                    GlanceAppWidgetManager(
                        applicationContext,
                    ).setWidgetPreviews(UpcomingPaymentsWidgetReceiver::class)
                }.invokeOnCompletion {
                    mainScope.cancel()
                }
        }
    }
}
