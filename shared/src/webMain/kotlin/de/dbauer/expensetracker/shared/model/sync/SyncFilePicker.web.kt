package de.dbauer.expensetracker.shared.model.sync

import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.PlatformFile

/** A browser can't keep a file to write to, sync is not offered there. */
@Composable
actual fun rememberSyncFilePicker(
    onPickExisting: (PlatformFile?) -> Unit,
    onCreateNew: (PlatformFile?) -> Unit,
): SyncFilePicker =
    object : SyncFilePicker {
        override fun chooseExisting() = onPickExisting(null)

        override fun createNew(suggestedName: String) = onCreateNew(null)
    }
