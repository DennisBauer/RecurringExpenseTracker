package de.dbauer.expensetracker.shared.model

import androidx.annotation.VisibleForTesting
import kotlinx.datetime.DateTimeArithmeticException
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

object DateTimeCalculator {
    /** Stands for an occurrence so far away that it can't be represented as a date. */
    private val lastSupportedDay = LocalDate(9999, 12, 31)

    fun getDaysFromNowUntil(until: LocalDate): Int {
        return getDaysFromUntil(getCurrentLocalDate(), until)
    }

    fun getDaysFromUntil(
        from: LocalDate,
        until: LocalDate,
    ): Int {
        val fromStartOfDay = from.atStartOfDayIn(TimeZone.UTC)
        return fromStartOfDay.daysUntil(until.atStartOfDayIn(TimeZone.UTC), TimeZone.UTC)
    }

    fun getDayOfNextOccurrenceFromNow(
        from: Instant,
        everyXRecurrence: Int,
        recurrence: DateTimeUnit.DateBased,
    ): LocalDate {
        return getDayOfNextOccurrence(getCurrentLocalDate(), from, everyXRecurrence, recurrence)
    }

    fun getDayOfNextOccurrence(
        afterDay: LocalDate,
        first: Instant,
        everyXRecurrence: Int,
        recurrence: DateTimeUnit.DateBased,
    ): LocalDate {
        var nextOccurrence = first.toLocalDateTime(TimeZone.UTC).date

        while (afterDay.isInDaysAfter(nextOccurrence) && !afterDay.isSameDay(nextOccurrence)) {
            nextOccurrence = nextOccurrence.plusOrNull(everyXRecurrence, recurrence) ?: return lastSupportedDay
        }
        return nextOccurrence
    }

    /**
     * Returns all occurrences inside [[rangeStart], [rangeEndExclusive]) with a single walk from
     * [first]. The occurrences are produced by the same repeated addition as
     * [getDayOfNextOccurrence], so the dates are identical to calling it once per occurrence.
     *
     * @param lastAllowedDay occurrences after this day are dropped (inclusive bound), if set.
     */
    fun getOccurrencesBetween(
        first: Instant,
        everyXRecurrence: Int,
        recurrence: DateTimeUnit.DateBased,
        rangeStart: LocalDate,
        rangeEndExclusive: LocalDate,
        lastAllowedDay: LocalDate? = null,
    ): List<LocalDate> {
        val occurrences = mutableListOf<LocalDate>()
        var occurrence = first.toLocalDateTime(TimeZone.UTC).date
        while (occurrence < rangeEndExclusive && (lastAllowedDay == null || occurrence <= lastAllowedDay)) {
            if (occurrence >= rangeStart) occurrences.add(occurrence)
            // A non-positive step would never advance
            if (everyXRecurrence <= 0) break
            occurrence = occurrence.plusOrNull(everyXRecurrence, recurrence) ?: break
        }
        return occurrences
    }

    fun getCurrentLocalDate(
        @VisibleForTesting
        now: Instant = Clock.System.now(),
    ): LocalDate {
        return now.toLocalDateTime(TimeZone.currentSystemDefault()).date
    }

    /** Returns null if the interval is so long that the result is outside of the supported dates. */
    private fun LocalDate.plusOrNull(
        value: Int,
        unit: DateTimeUnit.DateBased,
    ): LocalDate? =
        try {
            plus(value, unit)
        } catch (_: DateTimeArithmeticException) {
            null
        }

    private fun LocalDate.isSameDay(other: LocalDate): Boolean {
        return this.year == other.year &&
            this.month == other.month &&
            this.day == other.day
    }

    private fun LocalDate.isInDaysAfter(other: LocalDate): Boolean {
        if (this.year > other.year) {
            return true
        } else if (this.year == other.year &&
            this.month > other.month
        ) {
            return true
        } else if (this.year == other.year &&
            this.month == other.month &&
            this.day > other.day
        ) {
            return true
        }
        return false
    }
}
