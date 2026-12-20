package de.dbauer.expensetracker.shared.model.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.download

@Composable
actual fun rememberBackupTargetPicker(onPick: (BackupTarget?) -> Unit): BackupTargetPicker {
    val currentOnPick by rememberUpdatedState(onPick)
    return remember {
        BackupTargetPicker { fileName ->
            currentOnPick(BackupTarget { bytes -> FileKit.download(bytes = bytes, fileName = fileName) })
        }
    }
}
