package de.dbauer.expensetracker.shared.model.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher

@Composable
actual fun rememberSyncFilePicker(
    onPickExisting: (PlatformFile?) -> Unit,
    onCreateNew: (PlatformFile?) -> Unit,
): SyncFilePicker {
    val chooser = rememberFilePickerLauncher(type = FileKitType.File()) { onPickExisting(it) }
    val creator =
        rememberFileSaverLauncher(dialogSettings = FileKitDialogSettings.createDefault()) {
            onCreateNew(it)
        }
    return remember(chooser, creator) {
        object : SyncFilePicker {
            override fun chooseExisting() = chooser.launch()

            override fun createNew(suggestedName: String) {
                val extension = suggestedName.substringAfterLast('.')
                creator.launch(
                    suggestedName = suggestedName.substringBeforeLast('.'),
                    defaultExtension = extension,
                    allowedExtensions = setOf(extension),
                )
            }
        }
    }
}
