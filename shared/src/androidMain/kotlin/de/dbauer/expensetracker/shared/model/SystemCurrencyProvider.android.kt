package de.dbauer.expensetracker.shared.model

import java.text.NumberFormat

/** ISO 4217 code for "no currency", used by locales without a region. */
private const val NO_CURRENCY_CODE = "XXX"

actual fun getSystemCurrencyCode(): String {
    val currencyCode = NumberFormat.getCurrencyInstance().currency?.currencyCode
    return currencyCode?.takeIf { it != NO_CURRENCY_CODE } ?: "USD"
}
