package de.dbauer.expensetracker.shared.model

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val DATE_CHECK_INTERVAL = 1.minutes

/** Emits the current date and again whenever a new day starts. */
fun currentDateFlow(now: () -> Instant = { Clock.System.now() }): Flow<LocalDate> =
    flow {
        // Waiting until midnight would be wrong after the device slept or changed its time zone.
        while (true) {
            emit(DateTimeCalculator.getCurrentLocalDate(now()))
            delay(DATE_CHECK_INTERVAL)
        }
    }.distinctUntilChanged()
