package de.dbauer.expensetracker.shared.model.sync

import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.PlatformFile

interface SyncFilePicker {
    /** Picks a file that already exists, e.g. the one another device uses. */
    fun chooseExisting()

    /** Asks where to create a new file. */
    fun createNew(suggestedName: String)
}

/**
 * The callbacks receive null if the user cancels. Unlike for backups the file has to stay usable, so
 * the system dialogs are used on Android and desktop. Nothing happens on other platforms.
 */
@Composable
expect fun rememberSyncFilePicker(
    onPickExisting: (PlatformFile?) -> Unit,
    onCreateNew: (PlatformFile?) -> Unit,
): SyncFilePicker
