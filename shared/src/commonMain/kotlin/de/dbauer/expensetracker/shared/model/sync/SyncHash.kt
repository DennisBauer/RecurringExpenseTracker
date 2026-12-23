package de.dbauer.expensetracker.shared.model.sync

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.SHA256

internal suspend fun sha256Hex(bytes: ByteArray): String =
    CryptographyProvider.Default
        .get(SHA256)
        .hasher()
        .hash(bytes)
        .joinToString("") { it.toUByte().toString(16).padStart(2, '0') }
