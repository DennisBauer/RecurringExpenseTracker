package de.dbauer.expensetracker.shared.data

/** Common intervals that can be chosen with one tap. [Custom] stands for all others and has no values. */
enum class RecurrencePreset(
    val everyXRecurrence: Int?,
    val recurrence: Recurrence?,
) {
    Weekly(1, Recurrence.Weekly),
    Monthly(1, Recurrence.Monthly),
    Quarterly(3, Recurrence.Monthly),
    Yearly(1, Recurrence.Yearly),
    Custom(null, null),
}
