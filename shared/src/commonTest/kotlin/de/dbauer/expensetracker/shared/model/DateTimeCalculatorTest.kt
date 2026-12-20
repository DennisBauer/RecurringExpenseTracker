package de.dbauer.expensetracker.shared.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DateTimeCalculatorTest {
    @Test
    fun checkGetCurrentLocalDateWorksFromAnyTimeOfDay() {
        val expected = LocalDate(2024, 7, 21)

        for (hour in 0..23) {
            val actual =
                DateTimeCalculator.getCurrentLocalDate(
                    now = LocalDateTime(2024, 7, 21, hour, 0, 7, 10).toInstant(TimeZone.currentSystemDefault()),
                )

            assertEquals(expected, actual, "Failed the data calculation didn't work using hour $hour")
        }
    }

    @Test
    fun checkDayOfNextOccurrenceWithDailyRecurrence() {
        var expected = LocalDate(2024, 5, 25)
        var actual =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = LocalDate(2024, 5, 25),
                first =
                    LocalDateTime(2024, 4, 30, 0, 0, 0, 0)
                        .toInstant(TimeZone.UTC),
                everyXRecurrence = 1,
                recurrence = DateTimeUnit.DAY,
            )
        assertEquals(expected, actual)

        expected = LocalDate(2024, 5, 25)
        actual =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = LocalDate(2024, 5, 24),
                first =
                    LocalDateTime(2024, 4, 30, 0, 0, 0, 0)
                        .toInstant(TimeZone.UTC),
                everyXRecurrence = 5,
                recurrence = DateTimeUnit.DAY,
            )
        assertEquals(expected, actual)
    }

    @Test
    fun checkDayOfNextOccurrenceWithWeeklyRecurrence() {
        var expected = LocalDate(2024, 6, 20)
        var actual =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = LocalDate(2024, 6, 14),
                first =
                    LocalDateTime(2024, 5, 2, 0, 0, 0, 0)
                        .toInstant(TimeZone.UTC),
                everyXRecurrence = 1,
                recurrence = DateTimeUnit.WEEK,
            )
        assertEquals(expected, actual)

        expected = LocalDate(2024, 6, 27)
        actual =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = LocalDate(2024, 6, 14),
                first =
                    LocalDateTime(2024, 5, 2, 0, 0, 0, 0)
                        .toInstant(TimeZone.UTC),
                everyXRecurrence = 2,
                recurrence = DateTimeUnit.WEEK,
            )
        assertEquals(expected, actual)
    }

    @Test
    fun checkDayOfNextOccurrenceWithMonthlyRecurrence() {
        // Verify monthly edge case e.g. with February when defining a day which isn't available in the next month
        var expected = LocalDate(2024, 2, 29)
        var actual =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = LocalDate(2024, 2, 28),
                first =
                    LocalDateTime(2024, 1, 30, 0, 0, 0, 0)
                        .toInstant(TimeZone.UTC),
                everyXRecurrence = 1,
                recurrence = DateTimeUnit.MONTH,
            )
        assertEquals(expected, actual)

        expected = LocalDate(2024, 6, 15)
        actual =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = LocalDate(2024, 6, 15),
                first =
                    LocalDateTime(2023, 12, 15, 0, 0, 0, 0)
                        .toInstant(TimeZone.UTC),
                everyXRecurrence = 3,
                recurrence = DateTimeUnit.MONTH,
            )
        assertEquals(expected, actual)

        expected = LocalDate(2024, 6, 15)
        actual =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = LocalDate(2024, 5, 16),
                first =
                    LocalDateTime(2023, 12, 15, 0, 0, 0, 0)
                        .toInstant(TimeZone.UTC),
                everyXRecurrence = 3,
                recurrence = DateTimeUnit.MONTH,
            )
        assertEquals(expected, actual)
    }

    @Test
    fun checkDayOfNextOccurrenceWithYearlyRecurrence() {
        var expected = LocalDate(2024, 6, 1)
        var actual =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = LocalDate(2024, 5, 29),
                first =
                    LocalDateTime(2023, 6, 1, 0, 0, 0, 0)
                        .toInstant(TimeZone.UTC),
                everyXRecurrence = 1,
                recurrence = DateTimeUnit.YEAR,
            )
        assertEquals(expected, actual)

        expected = LocalDate(2026, 6, 1)
        actual =
            DateTimeCalculator.getDayOfNextOccurrence(
                afterDay = LocalDate(2024, 6, 2),
                first =
                    LocalDateTime(2022, 6, 1, 0, 0, 0, 0)
                        .toInstant(TimeZone.UTC),
                everyXRecurrence = 2,
                recurrence = DateTimeUnit.YEAR,
            )
        assertEquals(expected, actual)
    }

    @Test
    fun intervalsBeyondTheSupportedDatesDoNotCrash() {
        val first = LocalDate(2020, 1, 1)
        val units = listOf(DateTimeUnit.DAY, DateTimeUnit.WEEK, DateTimeUnit.MONTH, DateTimeUnit.YEAR)
        units.forEach { unit ->
            val next =
                DateTimeCalculator.getDayOfNextOccurrence(
                    afterDay = LocalDate(2026, 1, 1),
                    first = first.atStartOfDayIn(TimeZone.UTC),
                    everyXRecurrence = Int.MAX_VALUE,
                    recurrence = unit,
                )
            assertTrue(next == null || next > LocalDate(9999, 1, 1))
            assertEquals(
                listOf(first),
                DateTimeCalculator.getOccurrencesBetween(
                    first = first.atStartOfDayIn(TimeZone.UTC),
                    everyXRecurrence = Int.MAX_VALUE,
                    recurrence = unit,
                    rangeStart = first,
                    rangeEndExclusive = LocalDate(2030, 1, 1),
                ),
            )
        }
    }

    @Test
    fun intervalThatNeverAdvancesDoesNotRunForever() {
        listOf(0, -1).forEach { interval ->
            val next =
                DateTimeCalculator.getDayOfNextOccurrence(
                    afterDay = LocalDate(2026, 1, 1),
                    first = LocalDate(2020, 1, 1).atStartOfDayIn(TimeZone.UTC),
                    everyXRecurrence = interval,
                    recurrence = DateTimeUnit.MONTH,
                )
            assertNull(next)
        }
    }
}
