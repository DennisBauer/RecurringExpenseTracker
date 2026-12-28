package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.model.database.AutoArchiveCandidate
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlin.time.Clock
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
        combine(expenseRepository.allRecurringExpenses, currentDateFlow(now)) { _, _ -> }
            .cancellable()
            .collect {
                // Leaving the app must not lose the result, because these expenses are not found again.
                val archived = withContext(NonCancellable) { expenseRepository.autoArchiveExpired(now()) }
                if (archived.isNotEmpty()) onArchived(archived)
            }
    }
}
