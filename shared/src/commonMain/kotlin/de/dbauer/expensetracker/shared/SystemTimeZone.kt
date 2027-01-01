package de.dbauer.expensetracker.shared

import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext

/** Not stored anywhere, because it can change while the app is running, for example when travelling. */
fun systemTimeZone(): TimeZone = TimeZoneContext.System.currentTimeZone()
