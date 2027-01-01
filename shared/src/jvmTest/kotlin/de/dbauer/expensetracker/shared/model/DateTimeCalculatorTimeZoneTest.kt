package de.dbauer.expensetracker.shared.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** Not in commonTest, because the web targets only know UTC and the time zone of the system. */
class DateTimeCalculatorTimeZoneTest {
    private val berlin = TimeZoneContext.System.get("Europe/Berlin")

    private fun assertNextTime(
        expected: String,
        time: LocalTime,
        now: String,
    ) = assertEquals(
        Instant.parse(expected),
        DateTimeCalculator.getNextTimeOfDay(time, Instant.parse(now), berlin),
    )

    @Test
    fun nextTimeOfDayIsTodayOrTomorrow() {
        val time = LocalTime(8, 0)
        assertNextTime("2026-01-10T07:00:00Z", time, now = "2026-01-10T06:59:59Z")
        assertNextTime("2026-01-11T07:00:00Z", time, now = "2026-01-10T07:00:00Z")
        // In Berlin it is already the next day.
        assertNextTime("2026-01-11T07:00:00Z", time, now = "2026-01-10T23:30:00Z")
    }

    @Test
    fun nextTimeOfDayStaysTheSameOnTheClockWhenSummerTimeChanges() {
        val time = LocalTime(8, 0)
        assertNextTime("2026-03-29T06:00:00Z", time, now = "2026-03-28T07:00:00Z")
        assertNextTime("2026-10-25T07:00:00Z", time, now = "2026-10-24T06:00:00Z")
    }

    @Test
    fun nextTimeOfDayIsLaterIfTheClockSkipsIt() {
        // 2:30 doesn't exist, so it is 3:30 in summer time.
        assertNextTime("2026-03-29T01:30:00Z", LocalTime(2, 30), now = "2026-03-28T12:00:00Z")
        assertNextTime("2026-03-30T00:30:00Z", LocalTime(2, 30), now = "2026-03-29T01:30:00Z")
    }

    @Test
    fun nextTimeOfDayIsOnlyOnceIfTheClockShowsItTwice() {
        assertNextTime("2026-10-25T00:30:00Z", LocalTime(2, 30), now = "2026-10-24T12:00:00Z")
        assertNextTime("2026-10-26T01:30:00Z", LocalTime(2, 30), now = "2026-10-25T00:30:00Z")
    }

    @Test
    fun currentDateDependsOnTheTimeZone() {
        // One day later in Berlin, in winter as well as in summer.
        listOf("2026-03-28T23:30:00Z" to LocalDate(2026, 3, 29), "2026-03-29T22:30:00Z" to LocalDate(2026, 3, 30))
            .forEach { (now, expected) ->
                assertEquals(expected, DateTimeCalculator.getCurrentLocalDate(Instant.parse(now), berlin))
                assertEquals(
                    expected.atStartOfDayIn(TimeZone.UTC),
                    DateTimeCalculator.getEndDateCutoff(Instant.parse(now), berlin),
                )
            }
    }
}
