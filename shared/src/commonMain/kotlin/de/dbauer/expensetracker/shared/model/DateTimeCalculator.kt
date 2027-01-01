package de.dbauer.expensetracker.shared.model

import androidx.annotation.VisibleForTesting
import de.dbauer.expensetracker.shared.systemTimeZone
import kotlinx.datetime.DateTimeArithmeticException
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

object DateTimeCalculator {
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
    ): LocalDate? {
        return getDayOfNextOccurrence(getCurrentLocalDate(), from, everyXRecurrence, recurrence)
    }

    /** Returns null if there is no next occurrence that can be represented as a date. */
    fun getDayOfNextOccurrence(
        afterDay: LocalDate,
        first: Instant,
        everyXRecurrence: Int,
        recurrence: DateTimeUnit.DateBased,
    ): LocalDate? {
        var nextOccurrence = first.toLocalDateTime(TimeZone.UTC).date

        while (afterDay.isInDaysAfter(nextOccurrence) && !afterDay.isSameDay(nextOccurrence)) {
            nextOccurrence = nextOccurrence.plusOrNull(everyXRecurrence, recurrence) ?: return null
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
            occurrence = occurrence.plusOrNull(everyXRecurrence, recurrence) ?: break
        }
        return occurrences
    }

    fun getCurrentLocalDate(
        @VisibleForTesting
        now: Instant = Clock.System.now(),
        timeZone: TimeZone = systemTimeZone(),
    ): LocalDate {
        return now.toLocalDateTime(timeZone).date
    }

    /**
     * End dates before this are over. The end date itself is still an active day for the user, but it
     * is stored as the start of that day in UTC, so it can't be compared with [now] directly.
     */
    fun getEndDateCutoff(
        now: Instant,
        timeZone: TimeZone = systemTimeZone(),
    ): Instant {
        return getCurrentLocalDate(now, timeZone).atStartOfDayIn(TimeZone.UTC)
    }

    /**
     * The next moment after [now] when the clock shows [time]. If the clock skips it, for example at the beginning of
     * summer time, it is later by the skipped time. If the clock shows it twice, it is the first one.
     */
    fun getNextTimeOfDay(
        time: LocalTime,
        now: Instant,
        timeZone: TimeZone,
    ): Instant {
        val today = getCurrentLocalDate(now, timeZone)
        return today
            .atTime(time)
            .toInstant(timeZone, TransitionHandler.USE_OFFSET_BEFORE)
            .takeIf { it > now }
            ?: today.plus(1, DateTimeUnit.DAY).atTime(time).toInstant(
                timeZone,
                TransitionHandler.USE_OFFSET_BEFORE,
            )
    }

    /**
     * Returns null if there is no later date, because the interval isn't positive or so long that the
     * result is outside of the supported dates.
     */
    private fun LocalDate.plusOrNull(
        value: Int,
        unit: DateTimeUnit.DateBased,
    ): LocalDate? {
        if (value <= 0) return null
        return try {
            plus(value, unit)
        } catch (_: DateTimeArithmeticException) {
            null
        }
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
