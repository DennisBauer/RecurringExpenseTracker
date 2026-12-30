package de.dbauer.expensetracker.shared.di

import de.dbauer.expensetracker.shared.model.CurrencyProvider
import de.dbauer.expensetracker.shared.model.ExchangeRateProvider
import de.dbauer.expensetracker.shared.model.ExpenseActions
import de.dbauer.expensetracker.shared.model.ExpenseAutoArchiver
import de.dbauer.expensetracker.shared.model.FakeExchangeRateProvider
import de.dbauer.expensetracker.shared.model.IExchangeRateProvider
import de.dbauer.expensetracker.shared.model.backup.BackupService
import de.dbauer.expensetracker.shared.model.backup.FakeBackupService
import de.dbauer.expensetracker.shared.model.backup.IBackupService
import de.dbauer.expensetracker.shared.model.backup.LegacyBackupReader
import de.dbauer.expensetracker.shared.model.database.ExpenseRepository
import de.dbauer.expensetracker.shared.model.database.FakePreviewExpenseRepository
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDao
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDatabase
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.notification.ExpenseNotificationManager
import de.dbauer.expensetracker.shared.model.sync.FakeSyncService
import de.dbauer.expensetracker.shared.model.sync.ISyncService
import de.dbauer.expensetracker.shared.model.sync.KSafeSyncConfigStore
import de.dbauer.expensetracker.shared.model.sync.SyncConfigStore
import de.dbauer.expensetracker.shared.model.sync.SyncCoordinator
import de.dbauer.expensetracker.shared.model.sync.SyncFileResolver
import de.dbauer.expensetracker.shared.model.sync.SyncService
import de.dbauer.expensetracker.shared.ui.whatsnew.FakeWhatsNew
import de.dbauer.expensetracker.shared.ui.whatsnew.IWhatsNew
import de.dbauer.expensetracker.shared.ui.whatsnew.WhatsNew
import de.dbauer.expensetracker.shared.viewmodel.BackupViewModel
import de.dbauer.expensetracker.shared.viewmodel.EditRecurringExpenseViewModel
import de.dbauer.expensetracker.shared.viewmodel.ExpenseDetailsViewModel
import de.dbauer.expensetracker.shared.viewmodel.MainNavigationViewModel
import de.dbauer.expensetracker.shared.viewmodel.RecurringExpenseViewModel
import de.dbauer.expensetracker.shared.viewmodel.SettingsViewModel
import de.dbauer.expensetracker.shared.viewmodel.SyncViewModel
import de.dbauer.expensetracker.shared.viewmodel.TagsScreenViewModel
import de.dbauer.expensetracker.shared.viewmodel.UpcomingPaymentsViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.bind
import org.koin.dsl.module

expect val platformModule: Module

val sharedModule =
    module {
        single<IExpenseRepository> { ExpenseRepository(get(), get()) }
        single {
            RecurringExpenseDatabase.getRecurringExpenseDatabase(get()).recurringExpenseDao()
        }.bind<RecurringExpenseDao>()
        viewModel { RecurringExpenseViewModel(get(), get(), get()) }
        viewModel { UpcomingPaymentsViewModel(get(), get(), get()) }
        viewModel { (expenseId: Int?, duplicateFromId: Int?) ->
            EditRecurringExpenseViewModel(expenseId, get(), get(), get(), duplicateFromId)
        }
        viewModel { (expenseId: Int) ->
            ExpenseDetailsViewModel(expenseId, get(), get(), get())
        }
        singleOf(::CurrencyProvider)
        viewModelOf(::SettingsViewModel)
        single<IExchangeRateProvider> { ExchangeRateProvider() }
        singleOf(::ExpenseNotificationManager)
        viewModelOf(::MainNavigationViewModel)
        viewModel { TagsScreenViewModel(get(), get(), get()) }
        viewModelOf(::BackupViewModel)
        viewModelOf(::SyncViewModel)
        single<SyncConfigStore> { KSafeSyncConfigStore(get()) }
        single<ISyncService> { SyncService(get(), get(), get(), getOrNull<SyncFileResolver>()) }
        single { SyncCoordinator(get()) }
        single { ExpenseAutoArchiver(get()) }
        single { ExpenseActions(get()) }
        single<IBackupService> { BackupService(get(), get(), getOrNull<LegacyBackupReader>()) }
        single<IWhatsNew> { WhatsNew(get()) }
    }

val previewModule =
    module {
        viewModel { RecurringExpenseViewModel(get(), get(), get()) }
        viewModelOf(::SettingsViewModel)
        viewModel { (expenseId: Int?, duplicateFromId: Int?) ->
            EditRecurringExpenseViewModel(expenseId, get(), get(), get(), duplicateFromId)
        }
        viewModel { (expenseId: Int) ->
            ExpenseDetailsViewModel(expenseId, get(), get(), get())
        }
        single<IExchangeRateProvider> { FakeExchangeRateProvider() }
        singleOf(::CurrencyProvider)
        single<IExpenseRepository> { FakePreviewExpenseRepository() }
        single { ExpenseAutoArchiver(get()) }
        single { ExpenseActions(get()) }
        single<IUserPreferencesRepository> { FakeUserPreferencesRepository() }
        viewModelOf(::MainNavigationViewModel)
        viewModel { TagsScreenViewModel(get(), get(), get()) }
        viewModelOf(::BackupViewModel)
        viewModelOf(::SyncViewModel)
        single<ISyncService> { FakeSyncService(isSupported = true) }
        single<IBackupService> { FakeBackupService() }
        single<IWhatsNew> { FakeWhatsNew() }
    }
