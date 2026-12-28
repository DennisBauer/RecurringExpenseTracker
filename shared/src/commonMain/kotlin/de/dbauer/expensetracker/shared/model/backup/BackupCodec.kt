package de.dbauer.expensetracker.shared.model.backup

import de.dbauer.expensetracker.shared.model.sync.normalized
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

internal sealed interface DecodedBackup {
    data class Content(val content: BackupContent) : DecodedBackup

    /** The file is encrypted and no password was given. */
    data object PasswordRequired : DecodedBackup

    data object WrongPassword : DecodedBackup

    /** The file was written by a newer app version that changed the format. */
    data object TooNew : DecodedBackup

    data object Invalid : DecodedBackup
}

/** Converts between [BackupContent] and the backup file. See BackupModels.kt for the rules. */
internal object BackupCodec {
    const val FORMAT = "recurring-expense-tracker-backup"
    const val FORMAT_VERSION = 2

    /** Converts the content of the format version used as key to the following version. */
    private val migrations: Map<Int, (JsonObject) -> JsonObject> =
        mapOf(
            // Version 2 added price changes. Files without them stay as they are, but older apps would
            // silently show the first price, so they must not read newer files.
            1 to { content -> content },
        )

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }

    suspend fun encode(
        content: BackupContent,
        password: String?,
    ): String {
        val file =
            if (password == null) {
                BackupFile(
                    format = FORMAT,
                    formatVersion = FORMAT_VERSION,
                    content = json.encodeToJsonElement(content),
                )
            } else {
                val (encryption, ciphertext) =
                    BackupCrypto.encrypt(json.encodeToString(content), password, FORMAT_VERSION)
                BackupFile(
                    format = FORMAT,
                    formatVersion = FORMAT_VERSION,
                    encryption = encryption,
                    content = JsonPrimitive(ciphertext),
                )
            }
        return json.encodeToString(file)
    }

    /** Null if the text isn't a backup file at all. */
    fun isEncrypted(text: String): Boolean? =
        try {
            val root = json.parseToJsonElement(text) as? JsonObject
            if ((root?.get("format") as? JsonPrimitive)?.content != FORMAT) {
                null
            } else {
                root["encryption"].let { it != null && it !is JsonNull }
            }
        } catch (_: IllegalArgumentException) {
            null
        }

    /** The same text for the same data on every device. Used to find out whether anything changed. */
    fun canonicalText(content: BackupContent): String =
        json.encodeToString(content.copy(createdAt = null, appVersion = null).normalized())

    suspend fun decode(
        text: String,
        password: String?,
    ): DecodedBackup =
        try {
            decodeFile(json.parseToJsonElement(text) as JsonObject, password)
        } catch (_: IllegalArgumentException) {
            // Includes SerializationException and malformed Base64.
            DecodedBackup.Invalid
        } catch (_: ClassCastException) {
            DecodedBackup.Invalid
        }

    private suspend fun decodeFile(
        root: JsonObject,
        password: String?,
    ): DecodedBackup {
        // Checked before decoding the rest, which a newer format may have changed.
        if ((root["format"] as? JsonPrimitive)?.content != FORMAT) return DecodedBackup.Invalid
        val version = (root["formatVersion"] as? JsonPrimitive)?.content?.toIntOrNull()
        if (version == null || version < 1) return DecodedBackup.Invalid
        if (version > FORMAT_VERSION) return DecodedBackup.TooNew

        val file = json.decodeFromJsonElement<BackupFile>(root)
        val contentElement =
            if (file.encryption == null) {
                file.content
            } else {
                if (!BackupCrypto.isSupported(file.encryption)) return DecodedBackup.TooNew
                if (password == null) return DecodedBackup.PasswordRequired
                val ciphertext = (file.content as? JsonPrimitive)?.content ?: return DecodedBackup.Invalid
                val plaintext =
                    BackupCrypto.decrypt(file.encryption, ciphertext, password, version)
                        ?: return DecodedBackup.WrongPassword
                json.parseToJsonElement(plaintext)
            }
        var content = contentElement as? JsonObject ?: return DecodedBackup.Invalid
        for (fromVersion in version until FORMAT_VERSION) {
            content = migrations.getValue(fromVersion)(content)
        }
        return DecodedBackup.Content(json.decodeFromJsonElement<BackupContent>(content))
    }
}
