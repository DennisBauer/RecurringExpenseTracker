package de.dbauer.expensetracker.shared.model.backup

import eu.anifantakis.lib.ksafe.KSafe
import eu.anifantakis.lib.ksafe.KSafeWriteMode
import kotlinx.coroutines.flow.Flow

/** Keeps the password used to encrypt new backups on this device. It is never part of a backup. */
interface BackupPasswordStore {
    /** Whether the user wants backups to be encrypted. */
    val isEncryptionEnabled: Flow<Boolean>

    /**
     * Returns null if no password is set or if it can't be read anymore. Check
     * [isEncryptionEnabled] to tell these apart, so backups are never unencrypted by accident.
     */
    suspend fun getPassword(): String?

    suspend fun setPassword(password: String)

    suspend fun removePassword()
}

class KSafeBackupPasswordStore(
    private val ksafe: KSafe,
) : BackupPasswordStore {
    // Stored separately and unencrypted: KSafe returns the default value when decryption fails, for
    // example after the key store of the device was reset.
    override val isEncryptionEnabled: Flow<Boolean> = ksafe.getFlow(KEY_ENABLED, false)

    override suspend fun getPassword(): String? = ksafe.get(KEY_PASSWORD, "").ifEmpty { null }

    override suspend fun setPassword(password: String) {
        require(password.isNotEmpty()) { "The password must not be empty" }
        ksafe.put(KEY_PASSWORD, password, KSafeWriteMode.Encrypted())
        ksafe.put(KEY_ENABLED, true, KSafeWriteMode.Plain)
    }

    override suspend fun removePassword() {
        // In this order the password can't stay behind unnoticed if deleting it fails.
        ksafe.delete(KEY_PASSWORD)
        ksafe.put(KEY_ENABLED, false, KSafeWriteMode.Plain)
    }

    private companion object {
        const val KEY_ENABLED = "BACKUP_ENCRYPTION_ENABLED"
        const val KEY_PASSWORD = "BACKUP_PASSWORD"
    }
}
