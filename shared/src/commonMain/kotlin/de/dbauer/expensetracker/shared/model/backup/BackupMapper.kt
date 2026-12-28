package de.dbauer.expensetracker.shared.model.backup

import de.dbauer.expensetracker.shared.model.database.BackupSnapshot
import de.dbauer.expensetracker.shared.model.database.ExpenseToRestore
import de.dbauer.expensetracker.shared.model.database.PaymentRecordEntry
import de.dbauer.expensetracker.shared.model.database.PriceChangeEntry
import de.dbauer.expensetracker.shared.model.database.RecurrenceDatabase
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseEntry
import de.dbauer.expensetracker.shared.model.database.ReminderEntry
import de.dbauer.expensetracker.shared.model.database.TagEntry
import de.dbauer.expensetracker.shared.ui.DefaultTab
import de.dbauer.expensetracker.shared.ui.ThemeMode
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

// These names are part of the file format and must never change.
private val recurrenceNames =
    mapOf(
        RecurrenceDatabase.Daily.value to "daily",
        RecurrenceDatabase.Weekly.value to "weekly",
        RecurrenceDatabase.Monthly.value to "monthly",
        RecurrenceDatabase.Yearly.value to "yearly",
    )
private val themeModeNames =
    mapOf(
        ThemeMode.FollowSystem.value to "followSystem",
        ThemeMode.Dark.value to "dark",
        ThemeMode.Light.value to "light",
        ThemeMode.Amoled.value to "amoled",
    )
private val defaultTabNames =
    mapOf(
        DefaultTab.Home.value to "home",
        DefaultTab.Upcoming.value to "upcoming",
    )

// Wide enough for every date the app lets users pick. Walking from dates further away to today takes
// forever, and not every platform can format them.
private val supportedDates = Instant.parse("0001-01-01T00:00:00Z")..Instant.parse("9999-12-31T23:59:59Z")

private fun Long.toSupportedDate(): Instant? = Instant.fromEpochMilliseconds(this).takeIf { it in supportedDates }

private fun Instant.toUtcDate(): LocalDate = toLocalDateTime(TimeZone.UTC).date

private fun Map<Int, String>.valueOf(name: String?): Int? = entries.firstOrNull { it.value == name }?.key

internal fun themeModeToName(value: Int): String? = themeModeNames[value]

internal fun themeModeFromName(name: String?): Int? = themeModeNames.valueOf(name)

internal fun defaultTabToName(value: Int): String? = defaultTabNames[value]

internal fun defaultTabFromName(name: String?): Int? = defaultTabNames.valueOf(name)

/**
 * Corrects values the app tolerates in its database but [isValid] rejects, so that a backup the
 * app creates can always be restored.
 */
internal fun BackupSnapshot.toBackupExpenses(
    defaultCurrencyCode: String,
    forSync: Boolean = false,
): List<BackupExpense> {
    val paymentsByExpense = payments.groupBy { it.expenseId }
    return expenses.map { (expense, tags, reminders, priceChanges) ->
        BackupExpense(
            uuid = expense.uuid,
            modifiedAt = Instant.fromEpochMilliseconds(expense.modifiedAt),
            name = expense.name.orEmpty(),
            description = expense.description.orEmpty(),
            price = expense.price?.takeIf { it.isFinite() } ?: 0f,
            priceChanges =
                priceChanges.sortedBy { it.startDate }.mapNotNull { change ->
                    change.startDate
                        .toSupportedDate()
                        ?.takeIf { change.price.isFinite() }
                        ?.let { BackupPriceChange(startDate = it, price = change.price) }
                },
            currency = expense.currencyCode.ifBlank { defaultCurrencyCode },
            every = expense.getInterval(),
            recurrence =
                recurrenceNames[expense.recurrence]
                    ?: recurrenceNames.getValue(RecurrenceDatabase.Monthly.value),
            firstPayment = expense.firstPayment?.toSupportedDate(),
            endDate = expense.endDate?.toSupportedDate(),
            archivedDate = expense.archivedDate?.toSupportedDate(),
            notify = expense.notifyForExpense,
            requireManualConfirmation = expense.requireManualConfirmation,
            tagUuids = tags.map { it.uuid },
            reminders =
                reminders.map { reminder ->
                    BackupReminder(
                        daysBefore = reminder.daysBeforePayment.coerceAtLeast(0),
                        // When a reminder was shown is a matter of each device.
                        lastNotification =
                            reminder.lastNotificationDate
                                ?.let(Instant::fromEpochMilliseconds)
                                ?.takeUnless { forSync },
                    )
                },
            payments =
                paymentsByExpense[expense.id].orEmpty().mapNotNull { it.paymentDate.toSupportedDate() },
            paymentMarks =
                if (forSync) {
                    paymentsByExpense[expense.id].orEmpty().mapNotNull { payment ->
                        payment.paymentDate.toSupportedDate()?.let {
                            BackupPaymentMark(it, Instant.fromEpochMilliseconds(payment.markedAt))
                        }
                    }
                } else {
                    emptyList()
                },
        )
    }
}

internal fun BackupSnapshot.toBackupDeletions(): List<BackupDeletion> =
    deletions.map { BackupDeletion(it.kind, it.entryKey, Instant.fromEpochMilliseconds(it.deletedAt)) }

internal fun BackupSnapshot.toBackupTags(): List<BackupTag> =
    tags.map { tag ->
        BackupTag(
            uuid = tag.uuid,
            modifiedAt = Instant.fromEpochMilliseconds(tag.modifiedAt),
            title = tag.title,
            color = tag.color,
        )
    }

/** The price changes as they are restored, in whichever order the file lists them. */
internal fun BackupExpense.pricesByDay(): Map<LocalDate, Float> =
    priceChanges.associate { it.startDate.toUtcDate() to it.price }

/** Checks everything that would otherwise fail halfway through a restore or break the app later. */
internal fun BackupContent.isValid(): Boolean {
    val expenseUuids = expenses.map { it.uuid }
    val tagUuids = tags.map { it.uuid }
    return expenseUuids.none { it.isBlank() } &&
        tagUuids.none { it.isBlank() } &&
        expenseUuids.toSet().size == expenseUuids.size &&
        tagUuids.toSet().size == tagUuids.size &&
        expenses.all { expense ->
            expense.price.isFinite() &&
                expense.priceChanges.all { it.price.isFinite() && it.startDate in supportedDates } &&
                expense.priceChanges.distinctBy { it.startDate.toUtcDate() }.size == expense.priceChanges.size &&
                expense.every >= 1 &&
                recurrenceNames.valueOf(expense.recurrence) != null &&
                expense.reminders.all { it.daysBefore >= 0 } &&
                listOfNotNull(expense.firstPayment, expense.endDate, expense.archivedDate)
                    .plus(expense.payments)
                    .all { it in supportedDates }
        }
}

/** Requires [isValid]. */
internal fun BackupContent.toExpensesToRestore(now: Long): List<ExpenseToRestore> =
    expenses.map { expense ->
        ExpenseToRestore(
            expense =
                RecurringExpenseEntry(
                    id = 0,
                    name = expense.name,
                    description = expense.description,
                    price = expense.price,
                    everyXRecurrence = expense.every,
                    recurrence = recurrenceNames.valueOf(expense.recurrence),
                    firstPayment = expense.firstPayment?.toEpochMilliseconds(),
                    currencyCode = expense.currency,
                    notifyForExpense = expense.notify,
                    requireManualConfirmation = expense.requireManualConfirmation,
                    endDate = expense.endDate?.toEpochMilliseconds(),
                    archivedDate = expense.archivedDate?.toEpochMilliseconds(),
                    uuid = expense.uuid,
                    modifiedAt = expense.modifiedAt?.toEpochMilliseconds() ?: now,
                ),
            tagUuids = expense.tagUuids.distinct(),
            priceChanges =
                expense.priceChanges.map { change ->
                    PriceChangeEntry(
                        expenseId = 0,
                        startDate =
                            change.startDate
                                .toUtcDate()
                                .atStartOfDayIn(TimeZone.UTC)
                                .toEpochMilliseconds(),
                        price = change.price,
                    )
                },
            reminders =
                expense.reminders.map { reminder ->
                    ReminderEntry(
                        expenseId = 0,
                        daysBeforePayment = reminder.daysBefore,
                        lastNotificationDate = reminder.lastNotification?.toEpochMilliseconds(),
                    )
                },
            payments =
                expense.payments.distinct().map { payment ->
                    PaymentRecordEntry(
                        expenseId = 0,
                        paymentDate = payment.toEpochMilliseconds(),
                        markedAt =
                            expense.paymentMarks
                                .firstOrNull { it.date == payment }
                                ?.markedAt
                                ?.toEpochMilliseconds() ?: 0,
                    )
                },
        )
    }

internal fun BackupContent.toTagsToRestore(now: Long): List<TagEntry> =
    tags.map { tag ->
        TagEntry(
            title = tag.title,
            color = tag.color,
            uuid = tag.uuid,
            modifiedAt = tag.modifiedAt?.toEpochMilliseconds() ?: now,
        )
    }
