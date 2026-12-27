package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.model.database.AutoArchiveCandidate
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Archives expenses once their end date is over: when the app is opened, when expenses change and
 * when a new day starts. Run [run] while the app is visible.
 */
class ExpenseAutoArchiver(
    private val expenseRepository: IExpenseRepository,
    private val now: () -> Instant = { Clock.System.now() },
) {
    /** [onArchived] gets the expenses that were archived together. It is never called with an empty list. */
    suspend fun run(onArchived: (List<AutoArchiveCandidate>) -> Unit) {
        combine(expenseRepository.allRecurringExpenses, currentDate()) { _, _ -> }
            .cancellable()
            .collect {
                // Leaving the app must not lose the result, because these expenses are not found again.
                val archived = withContext(NonCancellable) { expenseRepository.autoArchiveExpired(now()) }
                if (archived.isNotEmpty()) onArchived(archived)
            }
    }

    // Waiting until midnight would be wrong after the device slept or changed its time zone.
    private fun currentDate(): Flow<LocalDate> =
        flow {
            while (true) {
                emit(DateTimeCalculator.getCurrentLocalDate(now()))
                delay(DATE_CHECK_INTERVAL)
            }
        }.distinctUntilChanged()

    private companion object {
        val DATE_CHECK_INTERVAL = 1.minutes
    }
}
