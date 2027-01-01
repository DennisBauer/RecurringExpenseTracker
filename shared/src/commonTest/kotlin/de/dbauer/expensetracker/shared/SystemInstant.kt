package de.dbauer.expensetracker.shared

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.time.Instant

fun LocalDateTime.toSystemInstant(): Instant = toInstant(systemTimeZone(), TransitionHandler.USE_OFFSET_BEFORE)
