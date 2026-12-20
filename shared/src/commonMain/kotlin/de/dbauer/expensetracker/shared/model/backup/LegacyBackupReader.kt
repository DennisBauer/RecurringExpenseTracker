package de.dbauer.expensetracker.shared.model.backup

/**
 * Reads the backups of app versions before the JSON format, a ZIP file with the files of the SQLite
 * database. Only available on Android, the only platform that ever created them.
 */
interface LegacyBackupReader {
    suspend fun read(bytes: ByteArray): LegacyBackup
}

sealed interface LegacyBackup {
    data class Content(val content: BackupContent) : LegacyBackup

    data object TooNew : LegacyBackup

    data object Invalid : LegacyBackup
}

private val zipSignature = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

internal fun ByteArray.isLegacyBackup(): Boolean =
    size >= zipSignature.size && zipSignature.indices.all { this[it] == zipSignature[it] }
