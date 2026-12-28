package de.dbauer.expensetracker.shared.model.database

import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.PriceHistory
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal fun RecurringExpenseWithTagsEntry.toPriceHistory(): PriceHistory =
    PriceHistory(
        initialPrice = expense.price!!,
        changes =
            priceChanges
                .map {
                    PriceChange(
                        startDate = Instant.fromEpochMilliseconds(it.startDate).toLocalDateTime(TimeZone.UTC).date,
                        price = it.price,
                    )
                }.sortedBy { it.startDate },
    )

internal fun PriceHistory.toPriceChangeEntries(expenseId: Int): List<PriceChangeEntry> =
    changes.map {
        PriceChangeEntry(
            expenseId = expenseId,
            startDate = it.startDate.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
            price = it.price,
        )
    }
