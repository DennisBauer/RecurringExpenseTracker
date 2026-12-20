package de.dbauer.expensetracker.shared.model.backup

import dev.whyoleg.cryptography.BinarySize.Companion.bytes
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.PBKDF2
import dev.whyoleg.cryptography.algorithms.SHA256
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.time.Duration.Companion.minutes

/**
 * Checks the cryptography provider of every platform against vectors generated with Node.js, so a
 * backup encrypted on one platform can be decrypted on all others.
 */
@OptIn(DelicateCryptographyApi::class)
class CryptographyLibraryTest {
    private val salt = "000102030405060708090a0b0c0d0e0f".hexToByteArray()
    private val nonce = "101112131415161718191a1b".hexToByteArray()
    private val header = "header-v1".encodeToByteArray()
    private val plaintext = "{\"hello\":\"wörld\"}"

    @Test
    fun asciiPasswordMatchesVector() =
        verifyVector(
            password = "correct horse battery",
            expectedKey = "bb06c8c0b1dd5bfd4e40f4e297a2d0e64da7ef94b4b8ec20989021c8b41536ad",
            expectedCiphertext = "3ba534ef898a0df51bcb91630e49d9790d467cadcc713125447961c5ce1934ca7d89",
        )

    @Test
    fun nonAsciiPasswordMatchesVector() =
        verifyVector(
            password = "Pässwörd-€-🔑",
            expectedKey = "5be7c592ec47040268edc27762128df5bd06a1666950dc254476dff34c4ab912",
            expectedCiphertext = "66627327c86be897529bc5baa04262127f176eb0d2351dae88911afad3952e1afbe1",
        )

    private fun verifyVector(
        password: String,
        expectedKey: String,
        expectedCiphertext: String,
    ) = runTest(timeout = 2.minutes) {
        val provider = CryptographyProvider.Default
        val keyBytes =
            provider
                .get(PBKDF2)
                .secretDerivation(SHA256, iterations = 600_000, outputSize = 32.bytes, salt = salt)
                .deriveSecretToByteArray(password.encodeToByteArray())
        assertEquals(expectedKey, keyBytes.toHexString())

        val cipher =
            provider
                .get(AES.GCM)
                .keyDecoder()
                .decodeFromByteArray(AES.Key.Format.RAW, keyBytes)
                .cipher()
        val ciphertext = cipher.encryptWithIv(nonce, plaintext.encodeToByteArray(), header)
        assertEquals(expectedCiphertext, ciphertext.toHexString())
        assertContentEquals(
            plaintext.encodeToByteArray(),
            cipher.decryptWithIv(nonce, ciphertext, header),
        )
        assertFails { cipher.decryptWithIv(nonce, ciphertext, "header-v2".encodeToByteArray()) }
    }
}
