package de.dbauer.expensetracker.shared.data

import de.dbauer.expensetracker.shared.toCurrencyString

data class CurrencyValue(val value: Float, val currencyCode: String, val isExchanged: Boolean = false) {
    fun toCurrencyString(): String {
        val prefix = if (isExchanged) "~" else ""
        return prefix + value.toCurrencyString(currencyCode)
    }
}

/** A sum of many prices. A Float would be off by some cents for large sums. */
data class CurrencyTotal(val value: Double, val currencyCode: String, val isExchanged: Boolean = false) {
    fun toCurrencyString(): String {
        val prefix = if (isExchanged) "~" else ""
        return prefix + value.toCurrencyString(currencyCode)
    }
}
