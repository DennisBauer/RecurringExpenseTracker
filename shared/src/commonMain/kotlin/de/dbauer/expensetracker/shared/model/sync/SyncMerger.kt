package de.dbauer.expensetracker.shared.model.sync

import de.dbauer.expensetracker.shared.model.backup.BackupContent
import de.dbauer.expensetracker.shared.model.backup.BackupDeletion
import de.dbauer.expensetracker.shared.model.backup.BackupExpense
import de.dbauer.expensetracker.shared.model.backup.BackupPaymentMark
import de.dbauer.expensetracker.shared.model.backup.BackupSyncInfo
import de.dbauer.expensetracker.shared.model.backup.BackupTag
import de.dbauer.expensetracker.shared.model.database.DeletionKind
import de.dbauer.expensetracker.shared.model.database.paymentDeletionKey
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** The version of the rules in [SyncMerger]. A file with a higher one is left alone. */
internal const val SYNC_VERSION = 2

private val never = Instant.fromEpochMilliseconds(0)

/**
 * Combines the data of this device with the data in the sync file.
 *
 * - Expenses and tags: the newest change wins. A deletion wins over a change that is not newer.
 * - Paid marks are merged one by one, a mark made after the last deletion of it stays. They never
 *   count as a change of the expense, but marking and unmarking do count against deleting it.
 * - Settings are not synced.
 *
 * Pure and without any I/O. For expenses, tags and deletions the result is the same in whichever
 * order the arguments are given, and merging the result with either input changes nothing again.
 */
internal object SyncMerger {
    fun merge(
        local: BackupContent,
        remote: BackupContent,
    ): BackupContent {
        val localSync = local.sync ?: BackupSyncInfo()
        val remoteSync = remote.sync ?: BackupSyncInfo()
        val deletions: Map<Pair<String, String>, Instant> =
            (localSync.deletions + remoteSync.deletions)
                .groupBy { it.kind to it.key }
                .mapValues { (_, all) -> all.maxOf { it.deletedAt } }

        val keptDeletions = mutableMapOf<Pair<String, String>, Instant>()

        val tags =
            (local.tags + remote.tags)
                .groupBy { it.uuid }
                .mapNotNull { (uuid, versions) ->
                    val winner = versions.maxWith(tagOrder)
                    val deletedAt = deletions[DeletionKind.TAG to uuid]
                    if (deletedAt != null && deletedAt >= (winner.modifiedAt ?: never)) {
                        keptDeletions[DeletionKind.TAG to uuid] = deletedAt
                        null
                    } else {
                        winner
                    }
                }
        val tagUuids = tags.map { it.uuid }.toSet()

        val expenseGroups = (local.expenses + remote.expenses).groupBy { it.uuid }
        val expenses =
            expenseGroups.mapNotNull { (uuid, versions) ->
                mergeExpense(uuid, versions, deletions, keptDeletions, tagUuids)
            }

        // A device that has never seen the item still has to learn that it was deleted.
        val knownTags = (local.tags + remote.tags).map { it.uuid }.toSet()
        deletions.forEach { (key, deletedAt) ->
            val (kind, entryKey) = key
            val unknown =
                when (kind) {
                    DeletionKind.TAG -> {
                        entryKey !in knownTags
                    }

                    DeletionKind.EXPENSE -> {
                        entryKey !in expenseGroups
                    }

                    DeletionKind.PAYMENT -> {
                        entryKey.substringBefore('|') !in expenseGroups
                    }

                    else -> {
                        true
                    }
                }
            if (unknown) keptDeletions[key] = deletedAt
        }

        return BackupContent(
            createdAt = maxOfOrNull(local.createdAt, remote.createdAt),
            appVersion = local.appVersion,
            expenses = expenses,
            tags = tags,
            sync =
                BackupSyncInfo(
                    syncVersion = maxOf(localSync.syncVersion, remoteSync.syncVersion, SYNC_VERSION),
                    deletions =
                        keptDeletions.map { (key, deletedAt) ->
                            BackupDeletion(key.first, key.second, deletedAt)
                        },
                ),
        ).normalized()
    }

    /**
     * The data of this device becomes the truth: everything it has is stamped as changed now and
     * everything only the file has is marked as deleted, so other devices follow.
     */
    fun overwrite(
        local: BackupContent,
        remote: BackupContent,
        now: Instant,
    ): BackupContent {
        // Newer than both sides, also if the clock of this device is behind.
        val latestChange = listOfNotNull(local.latestChange(), remote.latestChange()).maxOrNull()
        val newest = listOfNotNull(now, latestChange?.plus(1.milliseconds)).max()
        val localSync = local.sync ?: BackupSyncInfo()
        val localExpenses = local.expenses.associateBy { it.uuid }
        val localTagUuids = local.tags.map { it.uuid }.toSet()

        val removed = mutableListOf<BackupDeletion>()
        remote.tags.filter { it.uuid !in localTagUuids }.forEach {
            removed += BackupDeletion(DeletionKind.TAG, it.uuid, newest)
        }
        remote.expenses.forEach { expense ->
            val mine = localExpenses[expense.uuid]
            if (mine == null) {
                removed += BackupDeletion(DeletionKind.EXPENSE, expense.uuid, newest)
            } else {
                val myDates = mine.payments.toSet()
                expense.payments.filter { it !in myDates }.forEach {
                    val key = paymentDeletionKey(expense.uuid, it.toEpochMilliseconds())
                    removed += BackupDeletion(DeletionKind.PAYMENT, key, newest)
                }
            }
        }

        val stamped =
            local.copy(
                expenses =
                    local.expenses.map { expense ->
                        expense.copy(
                            modifiedAt = newest,
                            paymentMarks = expense.payments.map { BackupPaymentMark(it, newest) },
                        )
                    },
                tags = local.tags.map { it.copy(modifiedAt = newest) },
                sync =
                    localSync.copy(deletions = localSync.deletions + removed),
            )
        return merge(stamped, remote)
    }

    /**
     * Like [merge], but expenses of this device that were deleted elsewhere stay, together with
     * their tags. They count as changed now, so they come back on the other devices as well.
     */
    fun mergeKeepingLocal(
        local: BackupContent,
        remote: BackupContent,
        now: Instant,
    ): BackupContent {
        val merged = merge(local, remote)
        val newest = listOfNotNull(now, merged.latestChange()?.plus(1.milliseconds)).max()
        val remaining = merged.expenses.map { it.uuid }.toSet()
        val kept = local.expenses.filter { it.uuid !in remaining }
        val keptTags = kept.flatMap { it.tagUuids }.toSet() - merged.tags.map { it.uuid }.toSet()
        return merge(
            local.copy(
                expenses = local.expenses.map { if (it in kept) it.copy(modifiedAt = newest) else it },
                tags = local.tags.map { if (it.uuid in keptTags) it.copy(modifiedAt = newest) else it },
            ),
            remote,
        )
    }

    private fun mergeExpense(
        uuid: String,
        versions: List<BackupExpense>,
        deletions: Map<Pair<String, String>, Instant>,
        keptDeletions: MutableMap<Pair<String, String>, Instant>,
        tagUuids: Set<String>,
    ): BackupExpense? {
        val winner = versions.maxWith(expenseOrder)

        val marks = mutableMapOf<Instant, Instant>()
        versions.forEach { version ->
            val explicit = version.paymentMarks.associate { it.date to it.markedAt }
            version.payments.forEach { date ->
                val markedAt = explicit[date] ?: never
                marks[date] = maxOf(marks[date] ?: never, markedAt)
            }
        }
        val paymentDeletions = mutableMapOf<Pair<String, String>, Instant>()
        val payments = mutableListOf<BackupPaymentMark>()
        marks.forEach { (date, markedAt) ->
            val key = DeletionKind.PAYMENT to paymentDeletionKey(uuid, date.toEpochMilliseconds())
            val deletedAt = deletions[key]
            if (deletedAt != null && deletedAt >= markedAt) {
                paymentDeletions[key] = deletedAt
            } else {
                payments += BackupPaymentMark(date, markedAt)
            }
        }
        // Deletions of paid marks that were never known to this expense are kept as well.
        deletions
            .filterKeys { it.first == DeletionKind.PAYMENT && it.second.startsWith("$uuid|") }
            .forEach { (key, deletedAt) -> if (key !in paymentDeletions) paymentDeletions[key] = deletedAt }

        // Unmarking counts like marking. Otherwise the result would depend on the order of merging.
        val lastActivity =
            (listOf(winner.modifiedAt ?: never) + payments.map { it.markedAt } + paymentDeletions.values).max()
        val deletedAt = deletions[DeletionKind.EXPENSE to uuid]
        if (deletedAt != null && deletedAt >= lastActivity) {
            keptDeletions[DeletionKind.EXPENSE to uuid] = deletedAt
            // A later edit on another device may bring the expense back, together with old paid marks.
            keptDeletions.putAll(paymentDeletions)
            return null
        }

        // Only these paid marks can still be brought back by another device, so only they are kept.
        keptDeletions.putAll(paymentDeletions.filterKeys { key -> payments.none { it.matches(uuid, key.second) } })
        return winner.copy(
            tagUuids = winner.tagUuids.filter { it in tagUuids },
            payments = payments.map { it.date },
            paymentMarks = payments,
        )
    }

    private fun BackupPaymentMark.matches(
        uuid: String,
        key: String,
    ): Boolean = key == paymentDeletionKey(uuid, date.toEpochMilliseconds())

    private fun BackupContent.latestChange(): Instant? =
        (
            expenses.flatMap { listOfNotNull(it.modifiedAt) + it.paymentMarks.map { mark -> mark.markedAt } } +
                tags.mapNotNull { it.modifiedAt } +
                sync?.deletions.orEmpty().map { it.deletedAt }
        ).maxOrNull()

    private fun maxOfOrNull(
        first: Instant?,
        second: Instant?,
    ): Instant? = listOfNotNull(first, second).maxOrNull()

    // Ties are broken by the content, so that every device ends up with the same data.
    private val tagOrder: Comparator<BackupTag> =
        compareBy<BackupTag> { it.modifiedAt ?: never }.thenBy { it.title }.thenBy { it.color }

    private val expenseOrder: Comparator<BackupExpense> =
        compareBy<BackupExpense> { it.modifiedAt ?: never }
            // Archiving an ended expense automatically doesn't count as a change, but has to stay.
            .thenBy { it.archivedDate ?: Instant.DISTANT_PAST }
            // Neither does the reminder that remembers a dismissed notification, see ExpenseNotificationManager.
            .thenBy { it.reminders.size }
            .thenBy { it.contentKey() }

    private fun BackupExpense.contentKey(): String =
        copy(
            tagUuids = tagUuids.sorted(),
            reminders = reminders.sortedBy { it.daysBefore },
            priceChanges = priceChanges.sortedBy { it.startDate },
            payments = emptyList(),
            paymentMarks = emptyList(),
        ).toString()
}

/** The same data in a fixed order, so that two copies can be compared and hashed. */
internal fun BackupContent.normalized(): BackupContent =
    copy(
        expenses =
            expenses
                .map {
                    it.copy(
                        tagUuids = it.tagUuids.distinct().sorted(),
                        reminders = it.reminders.sortedBy { reminder -> reminder.daysBefore },
                        priceChanges = it.priceChanges.sortedBy { change -> change.startDate },
                        payments = it.payments.distinct().sorted(),
                        paymentMarks = it.paymentMarks.sortedBy { mark -> mark.date },
                    )
                }.sortedBy { it.uuid },
        tags = tags.sortedBy { it.uuid },
        sync = sync?.copy(deletions = sync.deletions.sortedWith(compareBy({ it.kind }, { it.key }))),
    )
