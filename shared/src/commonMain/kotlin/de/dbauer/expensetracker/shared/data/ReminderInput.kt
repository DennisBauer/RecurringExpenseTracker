package de.dbauer.expensetracker.shared.data

import kotlin.time.Instant

/** A [Reminder] while it's being edited. [daysInput] is exactly what the input field shows. */
data class ReminderInput(
    val id: Int,
    val daysInput: String,
    val lastNotificationDate: Instant? = null,
) {
    val daysBeforePayment: Int?
        get() = daysInput.toIntOrNull()
}
