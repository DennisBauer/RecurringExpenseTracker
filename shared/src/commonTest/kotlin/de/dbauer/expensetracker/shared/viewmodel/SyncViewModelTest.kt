package de.dbauer.expensetracker.shared.viewmodel

import de.dbauer.expensetracker.shared.model.sync.FakeSyncService
import de.dbauer.expensetracker.shared.model.sync.ISyncService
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
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SyncViewModelTest {
    private class FakeService(
        private val isConnected: Boolean,
    ) : ISyncService by FakeSyncService(isSupported = true) {
        override suspend fun hasFile() = isConnected
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun aNewFileAfterAFailedSetUpAsksForThePasswordAgain() =
        runTest {
            val viewModel = SyncViewModel(FakeService(isConnected = false))
            viewModel.onClickCreateReplacement()
            assertEquals(SyncDialog.SetUpPassword, viewModel.dialog)
        }

    @Test
    fun aReplacementForAConnectedFileKeepsItsPassword() =
        runTest {
            val viewModel = SyncViewModel(FakeService(isConnected = true))
            viewModel.onClickCreateReplacement()
            assertNull(viewModel.dialog)
            assertEquals(SyncEvent.PickNewFile, viewModel.events.first())
        }
}
