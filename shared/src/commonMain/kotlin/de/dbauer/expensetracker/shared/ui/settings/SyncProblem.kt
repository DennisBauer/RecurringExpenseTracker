package de.dbauer.expensetracker.shared.ui.settings

import de.dbauer.expensetracker.shared.model.sync.SyncError
import de.dbauer.expensetracker.shared.model.sync.SyncState
import org.jetbrains.compose.resources.StringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.sync_banner_confirm
import recurringexpensetracker.shared.generated.resources.sync_banner_needs_join
import recurringexpensetracker.shared.generated.resources.sync_banner_password
import recurringexpensetracker.shared.generated.resources.sync_banner_password_removed
import recurringexpensetracker.shared.generated.resources.sync_error_denied
import recurringexpensetracker.shared.generated.resources.sync_error_invalid
import recurringexpensetracker.shared.generated.resources.sync_error_missing
import recurringexpensetracker.shared.generated.resources.sync_error_too_new
import recurringexpensetracker.shared.generated.resources.sync_error_unreadable
import recurringexpensetracker.shared.generated.resources.sync_error_write

/** Solves itself with one of the next syncs, usually. */
val SyncState.isTemporaryProblem: Boolean
    get() = this is SyncState.Failed && (error == SyncError.Unreadable || error == SyncError.WriteFailed)

/** What the user has to know when sync is not working. Null if it is working or off. */
fun SyncState.problemMessage(): StringResource? =
    when (this) {
        SyncState.Off, is SyncState.Active -> {
            null
        }

        is SyncState.NeedsJoinChoice -> {
            Res.string.sync_banner_needs_join
        }

        is SyncState.NeedsConfirmation -> {
            Res.string.sync_banner_confirm
        }

        is SyncState.NeedsPassword -> {
            Res.string.sync_banner_password
        }

        SyncState.EncryptionRemoved -> {
            Res.string.sync_banner_password_removed
        }

        is SyncState.Failed -> {
            when (error) {
                SyncError.FileMissing -> Res.string.sync_error_missing
                SyncError.AccessDenied -> Res.string.sync_error_denied
                SyncError.Unreadable -> Res.string.sync_error_unreadable
                SyncError.Invalid -> Res.string.sync_error_invalid
                SyncError.TooNew -> Res.string.sync_error_too_new
                SyncError.WriteFailed -> Res.string.sync_error_write
            }
        }
    }
