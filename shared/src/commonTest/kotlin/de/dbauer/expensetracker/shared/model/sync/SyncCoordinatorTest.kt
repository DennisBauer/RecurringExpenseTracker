package de.dbauer.expensetracker.shared.model.sync

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class SyncCoordinatorTest {
    private class SlowSyncService : ISyncService by FakeSyncService(isSupported = true) {
        override val state = MutableStateFlow<SyncState>(SyncState.Off)
        val data = MutableStateFlow(0)
        val synced = mutableListOf<Int>()

        override fun localChanges(): Flow<Unit> = data.map { }

        override suspend fun sync(userInitiated: Boolean) {
            synced += data.value
            delay(1_000)
        }
    }

    @Test
    fun aChangeDuringTheFirstSyncIsSyncedAfterwards() =
        runTest {
            val service = SlowSyncService()
            val job = launch { SyncCoordinator(service, backgroundScope).run() }
            runCurrent()
            assertEquals(listOf(0), service.synced)

            service.data.value = 1
            advanceTimeBy(10_000)
            assertEquals(listOf(0, 1), service.synced)
            job.cancel()
        }

    @Test
    fun leavingTheAppSyncsWhatWasJustChanged() =
        runTest {
            val service = SlowSyncService()
            val job = launch { SyncCoordinator(service, backgroundScope).run() }
            advanceTimeBy(2_000)
            service.data.value = 1
            runCurrent()
            job.cancel()
            job.join()
            assertEquals(listOf(0, 1), service.synced)
        }

    @Test
    fun leavingTheAppRetriesASyncThatFailed() =
        runTest {
            val service = SlowSyncService()
            val job = launch { SyncCoordinator(service, backgroundScope).run() }
            advanceTimeBy(2_000)
            service.data.value = 1
            service.state.value = SyncState.Failed(SyncError.WriteFailed, null)
            advanceTimeBy(10_000)
            assertEquals(listOf(0, 1), service.synced)
            job.cancel()
            job.join()
            assertEquals(listOf(0, 1, 1), service.synced)
        }

    @Test
    fun syncsEveryFiveMinutesWhileVisible() =
        runTest {
            val service = SlowSyncService()
            val job = launch { SyncCoordinator(service, backgroundScope).run() }
            advanceTimeBy(4.minutes)
            assertEquals(1, service.synced.size)
            advanceTimeBy(7.minutes)
            assertEquals(3, service.synced.size)

            job.cancel()
            advanceTimeBy(20.minutes)
            // Nothing changed, so leaving the app doesn't sync either.
            assertEquals(3, service.synced.size)
        }

    @Test
    fun leavingTheAppDuringASyncFinishesIt() =
        runTest {
            val service = SlowSyncService()
            val job = launch { SyncCoordinator(service, backgroundScope).run() }
            advanceTimeBy(2_000)
            service.data.value = 1
            advanceTimeBy(5_500)
            assertEquals(listOf(0, 1), service.synced)
            job.cancel()
            job.join()
            assertEquals(listOf(0, 1, 1), service.synced)
        }

    @Test
    fun closingDoesNotWaitForAFileThatDoesNotRespond() =
        runTest {
            val started = CompletableDeferred<Unit>()
            val service =
                object : ISyncService by FakeSyncService(isSupported = true) {
                    override suspend fun sync(userInitiated: Boolean) {
                        started.complete(Unit)
                        withContext(NonCancellable) { awaitCancellation() }
                    }
                }
            // On a real dispatcher, so that the limit is real time as well.
            withContext(Dispatchers.Default) { SyncCoordinator(service).flush(limit = 200.milliseconds) }
            assertTrue(started.isCompleted)
        }

    /** Like a network drive that stopped responding, until [respond] is completed. */
    private class StuckSyncService : ISyncService by FakeSyncService(isSupported = true) {
        val data = MutableStateFlow(0)
        val respond = CompletableDeferred<Unit>()
        var isStuck = false

        override fun localChanges(): Flow<Unit> = data.map { }

        override suspend fun sync(userInitiated: Boolean) {
            if (isStuck) withContext(NonCancellable) { respond.await() }
        }
    }

    @Test
    fun closingAfterAnEditEndsAlthoughTheFileDoesNotRespond() =
        runTest {
            val service = StuckSyncService()
            val coordinator = SyncCoordinator(service, backgroundScope)
            val job = launch { coordinator.run() }
            advanceTimeBy(1_000)
            service.isStuck = true
            service.data.value = 1
            runCurrent()

            coordinator.flush()
            job.cancel()
            val ended = withTimeoutOrNull(1.minutes) { job.join() }
            service.respond.complete(Unit)
            assertNotNull(ended)
        }

    @Test
    fun leavingDuringASyncThatDoesNotRespondEnds() =
        runTest {
            val service = StuckSyncService()
            service.isStuck = true
            val job = launch { SyncCoordinator(service, backgroundScope).run() }
            advanceTimeBy(1_000)

            job.cancel()
            val ended = withTimeoutOrNull(1.minutes) { job.join() }
            service.respond.complete(Unit)
            assertNotNull(ended)
        }

    @Test
    fun closingWaitsForTheSync() =
        runTest {
            val service = SlowSyncService()
            var done = false
            val slow =
                object : ISyncService by service {
                    override suspend fun sync(userInitiated: Boolean) {
                        delay(50)
                        done = true
                    }
                }
            withContext(Dispatchers.Default) { SyncCoordinator(slow).flush() }
            assertTrue(done)
        }
}
