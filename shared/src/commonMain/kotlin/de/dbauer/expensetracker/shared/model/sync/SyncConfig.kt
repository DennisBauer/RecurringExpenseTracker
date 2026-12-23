package de.dbauer.expensetracker.shared.model.sync

import eu.anifantakis.lib.ksafe.KSafe
import eu.anifantakis.lib.ksafe.KSafeWriteMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What this device knows about the sync file. Never part of a backup or of the sync file. */
@Serializable
data class SyncConfig(
    val fileReference: String? = null,
    val fileName: String? = null,
    /** False until the user decided how to start with a file that already has data. */
    val joined: Boolean = false,
    /** The user picked the file again after it was missing, instead of starting with another one. */
    val relinking: Boolean = false,
    /** Hash of the file as this device read or wrote it the last time. */
    val lastFileHash: String? = null,
    /** Hash of the data in the file, independent of encryption. */
    val lastContentHash: String? = null,
    /**
     * Whether the file has a password. Stored apart from it, because the password may become
     * unreadable, for example after the key store of the device was reset.
     */
    val encrypted: Boolean = false,
    val lastSyncAt: Long? = null,
)

interface SyncConfigStore {
    val config: Flow<SyncConfig>

    suspend fun get(): SyncConfig

    suspend fun set(config: SyncConfig)

    /** The password of the sync file. It has nothing to do with the one for backups. */
    suspend fun getPassword(): String?

    suspend fun setPassword(password: String?)

    suspend fun clear()
}

class KSafeSyncConfigStore(
    private val ksafe: KSafe,
) : SyncConfigStore {
    private val json = Json { ignoreUnknownKeys = true }

    override val config: Flow<SyncConfig> = ksafe.getFlow(KEY_CONFIG, "").map(::decode)

    override suspend fun get(): SyncConfig = decode(ksafe.get(KEY_CONFIG, ""))

    override suspend fun set(config: SyncConfig) {
        ksafe.put(KEY_CONFIG, json.encodeToString(config), KSafeWriteMode.Plain)
    }

    override suspend fun getPassword(): String? = ksafe.get(KEY_FILE_PASSWORD, "").ifEmpty { null }

    override suspend fun setPassword(password: String?) {
        if (password == null) {
            ksafe.delete(KEY_FILE_PASSWORD)
        } else {
            ksafe.put(KEY_FILE_PASSWORD, password, KSafeWriteMode.Encrypted())
        }
    }

    override suspend fun clear() {
        ksafe.delete(KEY_FILE_PASSWORD)
        ksafe.delete(KEY_CONFIG)
    }

    private fun decode(text: String): SyncConfig =
        if (text.isEmpty()) {
            SyncConfig()
        } else {
            try {
                json.decodeFromString(text)
            } catch (_: IllegalArgumentException) {
                SyncConfig()
            }
        }

    private companion object {
        const val KEY_CONFIG = "SYNC_CONFIG"
        const val KEY_FILE_PASSWORD = "SYNC_FILE_PASSWORD"
    }
}
