package de.dbauer.expensetracker.shared.model.backup

import dev.whyoleg.cryptography.BinarySize.Companion.bytes
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.PBKDF2
import dev.whyoleg.cryptography.algorithms.SHA256
import dev.whyoleg.cryptography.operations.IvAuthenticatedCipher
import dev.whyoleg.cryptography.random.CryptographyRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64

/** Password based encryption of the backup content: PBKDF2 derives the key for AES-GCM. */
internal object BackupCrypto {
    private const val CIPHER = "AES-256-GCM"
    private const val KDF = "PBKDF2-HMAC-SHA256"
    private const val ITERATIONS = 600_000
    private const val KEY_SIZE = 32
    private const val SALT_SIZE = 16
    private const val NONCE_SIZE = 12

    // Protects against files that would keep the app busy for minutes.
    private const val MAX_ITERATIONS = 10_000_000

    fun isSupported(encryption: BackupEncryption): Boolean = encryption.cipher == CIPHER && encryption.kdf == KDF

    suspend fun encrypt(
        plaintext: String,
        password: String,
        formatVersion: Int,
    ): Pair<BackupEncryption, String> =
        withContext(Dispatchers.Default) {
            val nonce = CryptographyRandom.nextBytes(NONCE_SIZE)
            val encryption =
                BackupEncryption(
                    cipher = CIPHER,
                    kdf = KDF,
                    iterations = ITERATIONS,
                    salt = Base64.encode(CryptographyRandom.nextBytes(SALT_SIZE)),
                    nonce = Base64.encode(nonce),
                )
            val ciphertext =
                createCipher(encryption, password).encryptWithNonce(
                    nonce = nonce,
                    plaintext = plaintext.encodeToByteArray(),
                    header = encryption.authenticatedHeader(formatVersion),
                )
            encryption to Base64.encode(ciphertext)
        }

    /**
     * Returns null if the password is wrong or the data was modified, which cannot be told apart.
     *
     * @throws IllegalArgumentException if the encryption parameters are invalid
     */
    suspend fun decrypt(
        encryption: BackupEncryption,
        ciphertext: String,
        password: String,
        formatVersion: Int,
    ): String? =
        withContext(Dispatchers.Default) {
            require(encryption.iterations in 1..MAX_ITERATIONS) { "Invalid iteration count" }
            val nonce = Base64.decode(encryption.nonce)
            require(nonce.size == NONCE_SIZE) { "Invalid nonce" }
            val ciphertextBytes = Base64.decode(ciphertext)
            val cipher = createCipher(encryption, password)
            try {
                cipher
                    .decryptWithNonce(nonce, ciphertextBytes, encryption.authenticatedHeader(formatVersion))
                    .decodeToString()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Each platform reports a failed authentication with a different exception type.
                null
            }
        }

    private suspend fun createCipher(
        encryption: BackupEncryption,
        password: String,
    ): IvAuthenticatedCipher {
        val provider = CryptographyProvider.Default
        val key =
            provider
                .get(PBKDF2)
                .secretDerivation(
                    digest = SHA256,
                    iterations = encryption.iterations,
                    outputSize = KEY_SIZE.bytes,
                    salt = Base64.decode(encryption.salt),
                ).deriveSecretToByteArray(password.encodeToByteArray())
        return provider
            .get(AES.GCM)
            .keyDecoder()
            .decodeFromByteArray(AES.Key.Format.RAW, key)
            .cipher()
    }

    // The nonce is stored in the header of the file. It is random and the key is derived from a new
    // salt for every file, so a key and nonce pair is never reused.
    @OptIn(DelicateCryptographyApi::class)
    private suspend fun IvAuthenticatedCipher.encryptWithNonce(
        nonce: ByteArray,
        plaintext: ByteArray,
        header: ByteArray,
    ): ByteArray = encryptWithIv(nonce, plaintext, header)

    @OptIn(DelicateCryptographyApi::class)
    private suspend fun IvAuthenticatedCipher.decryptWithNonce(
        nonce: ByteArray,
        ciphertext: ByteArray,
        header: ByteArray,
    ): ByteArray = decryptWithIv(nonce, ciphertext, header)

    /** Part of the file format: the readable header can't be changed without decryption failing. */
    private fun BackupEncryption.authenticatedHeader(formatVersion: Int): ByteArray =
        listOf(BackupCodec.FORMAT, formatVersion, cipher, kdf, iterations, salt, nonce)
            .joinToString("|")
            .encodeToByteArray()
}
