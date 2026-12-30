package de.dbauer.expensetracker.shared.viewmodel

import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.FakeCurrencyProvider
import de.dbauer.expensetracker.shared.model.TestExchangeRateProvider
import de.dbauer.expensetracker.shared.model.database.FakeExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.sync.FakeSyncService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val repository = FakeExpenseRepository()
    private lateinit var viewModel: SettingsViewModel

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel =
            SettingsViewModel(
                currencyProvider = FakeCurrencyProvider(),
                userPreferencesRepository = FakeUserPreferencesRepository(),
                exchangeRateProvider = TestExchangeRateProvider(),
                syncService = FakeSyncService(isSupported = true),
                expenseRepository = repository,
            )
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `tag count follows the tags`() =
        runTest {
            assertEquals(0, viewModel.tagCount.first())

            val phone = Tag("Phone", 0xFF22D3EE, id = 1)
            repository.insert(phone)
            repository.insert(Tag("Streaming", 0xFFF87171, id = 2))
            assertEquals(2, viewModel.tagCount.first())

            repository.delete(phone)
            assertEquals(1, viewModel.tagCount.first())
        }
}
