package de.dbauer.expensetracker.shared.model.notification

import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.UpcomingPane
import de.dbauer.expensetracker.shared.model.DateTimeCalculator
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import org.jetbrains.compose.resources.getString
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.notification_expense_reminder_message_days
import recurringexpensetracker.shared.generated.resources.notification_expense_reminder_message_overdue_days
import recurringexpensetracker.shared.generated.resources.notification_expense_reminder_message_overdue_one_day
import recurringexpensetracker.shared.generated.resources.notification_expense_reminder_message_overdue_today
import recurringexpensetracker.shared.generated.resources.notification_expense_reminder_message_tomorrow
import kotlin.math.abs

open class ExpenseNotificationManager(
    private val expenseRepository: IExpenseRepository,
    private val userPreferencesRepository: IUserPreferencesRepository,
) {
    suspend fun getExpenseNotifications(): List<NotificationData> {
        val notifications = mutableListOf<NotificationData>()
        val expenses = expenseRepository.allRecurringExpenses.first()
        val defaultDaysAdvance = userPreferencesRepository.upcomingPaymentNotificationDaysAdvance.get().first()

        expenses.forEach { expense ->
            if (expense.notifyForExpense) {
                expense.getNextPaymentDay()?.let { nextPaymentDay ->
                    val daysToNextPayment = DateTimeCalculator.getDaysFromNowUntil(nextPaymentDay)

                    // For manual confirmation expenses, skip if the next payment is already marked as paid
                    if (expense.requireManualConfirmation) {
                        val paymentDateEpoch = nextPaymentDay.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
                        val paidDates = expenseRepository.getPaymentRecordsForExpense(expense.id).toSet()
                        if (paidDates.contains(paymentDateEpoch)) {
                            return@let
                        }
                    }

                    // If expense has custom reminders, use them
                    if (expense.reminders.isNotEmpty()) {
                        expense.reminders.forEach { reminder ->
                            val shouldNotify =
                                reminder.lastNotificationDate
                                    ?.let { lastDateNotifiedForInstant ->
                                        val nextPaymentInstant = nextPaymentDay.atStartOfDayIn(TimeZone.UTC)
                                        lastDateNotifiedForInstant.daysUntil(nextPaymentInstant, TimeZone.UTC) > 0
                                    } ?: true

                            if (shouldNotify && daysToNextPayment <= reminder.daysBeforePayment) {
                                // Only add one notification per expense (first matching reminder prevents duplicates)
                                if (notifications.none { it.id == expense.id }) {
                                    notifications.add(
                                        NotificationData(
                                            id = expense.id,
                                            title = expense.name,
                                            description = getNotificationDescription(daysToNextPayment),
                                            channel = NotificationChannel.ExpenseReminder,
                                            startRoute = UpcomingPane,
                                            expenseId = expense.id,
                                        ),
                                    )
                                }
                            }
                        }
                    } else {
                        if (daysToNextPayment <= defaultDaysAdvance) {
                            notifications.add(
                                NotificationData(
                                    id = expense.id,
                                    title = expense.name,
                                    description = getNotificationDescription(daysToNextPayment),
                                    channel = NotificationChannel.ExpenseReminder,
                                    startRoute = UpcomingPane,
                                    expenseId = expense.id,
                                ),
                            )
                        }
                    }
                }
            }
        }
        return notifications
    }

    suspend fun markNotificationAsShown(id: Int) {
        expenseRepository.getRecurringExpenseById(id)?.let { expense ->
            expense.getNextPaymentDay()?.let { nextPaymentDay ->
                val nextPaymentInstant = nextPaymentDay.atStartOfDayIn(TimeZone.UTC)
                val daysToNextPayment = DateTimeCalculator.getDaysFromNowUntil(nextPaymentDay)

                if (expense.reminders.isNotEmpty()) {
                    // Update ALL reminders that should have already triggered or are triggering now
                    val updatedReminders =
                        expense.reminders.map { reminder ->
                            // Mark as shown if the reminder's trigger point has passed or is now
                            if (reminder.daysBeforePayment >= daysToNextPayment) {
                                reminder.copy(lastNotificationDate = nextPaymentInstant)
                            } else {
                                reminder
                            }
                        }

                    expenseRepository.updateNotificationState(expense.id, updatedReminders)
                } else {
                    // No custom reminders - create a synthetic default reminder to track notification state
                    val defaultDaysAdvance =
                        userPreferencesRepository.upcomingPaymentNotificationDaysAdvance.get().first()
                    val defaultReminder =
                        Reminder(
                            id = 0,
                            daysBeforePayment = defaultDaysAdvance,
                            lastNotificationDate = nextPaymentInstant,
                        )
                    expenseRepository.updateNotificationState(expense.id, listOf(defaultReminder))
                }
            }
        }
    }

    protected open suspend fun getNotificationDescription(daysToNextPayment: Int): String {
        return when {
            daysToNextPayment == -1 -> {
                getString(Res.string.notification_expense_reminder_message_overdue_one_day)
            }

            daysToNextPayment < 0 -> {
                getString(
                    Res.string.notification_expense_reminder_message_overdue_days,
                    abs(daysToNextPayment),
                )
            }

            daysToNextPayment == 0 -> {
                getString(Res.string.notification_expense_reminder_message_overdue_today)
            }

            daysToNextPayment == 1 -> {
                getString(Res.string.notification_expense_reminder_message_tomorrow)
            }

            else -> {
                getString(Res.string.notification_expense_reminder_message_days, daysToNextPayment)
            }
        }
    }
}
