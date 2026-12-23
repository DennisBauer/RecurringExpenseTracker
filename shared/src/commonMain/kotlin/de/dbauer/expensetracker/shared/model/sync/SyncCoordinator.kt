package de.dbauer.expensetracker.shared.model.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Decides when to sync: when the app is opened, shortly after the user changed something, every few
 * minutes to get changes of other devices, and once more when the app is left. Run [run] while the
 * app is visible.
 */
class SyncCoordinator(
    private val syncService: ISyncService,
    /** Outlives the caller, because reading and writing files can't be cancelled. */
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private var isClosing = false

    @OptIn(FlowPreview::class)
    suspend fun run() {
        if (!syncService.isSupported) return
        var changedSinceSync = false
        try {
            syncService.refresh()
            coroutineScope {
                launch {
                    while (true) {
                        delay(INTERVAL)
                        startSync().join()
                    }
                }
                var isFirst = true
                // The first value is the current data and starts the first sync. Listening before it
                // makes sure that changes made during that sync are not missed.
                syncService
                    .localChanges()
                    .onEach { changedSinceSync = true }
                    .debounce { if (isFirst) Duration.ZERO.also { isFirst = false } else DEBOUNCE }
                    .collect {
                        changedSinceSync = false
                        try {
                            startSync().join()
                            // Tried again when the app is left.
                            if (syncService.state.value is SyncState.Failed) changedSinceSync = true
                        } catch (e: CancellationException) {
                            // The app was left before the sync was done.
                            changedSinceSync = true
                            throw e
                        }
                    }
            }
        } finally {
            // Leaving the app must not lose what was changed shortly before.
            if (changedSinceSync && !isClosing) withContext(NonCancellable) { syncWithin(EXIT_LIMIT) }
        }
    }

    /** For when the user comes back to the app although it was visible all the time. */
    suspend fun onFocus() {
        if (syncService.isSupported) startSync().join()
    }

    /**
     * The last sync before the app is closed, [run] doesn't sync again afterwards. Gives up waiting
     * after [limit], because a file on a network drive may not respond. What is missing is synced
     * the next time.
     */
    suspend fun flush(limit: Duration = EXIT_LIMIT) {
        if (!syncService.isSupported) return
        isClosing = true
        syncWithin(limit)
    }

    private suspend fun syncWithin(limit: Duration) {
        val sync = startSync()
        withTimeoutOrNull(limit) { sync.join() }
    }

    // Never in the scope of the caller: closing the app would wait for a file that doesn't respond.
    private fun startSync(): Job = scope.launch { syncService.sync() }

    private companion object {
        val DEBOUNCE = 5.seconds
        val INTERVAL = 5.minutes
        val EXIT_LIMIT = 5.seconds
    }
}
