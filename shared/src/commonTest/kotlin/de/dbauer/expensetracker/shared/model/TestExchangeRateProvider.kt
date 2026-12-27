package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.data.CurrencyValue

/** Doubles every amount it converts, but has no rate for [currenciesWithoutRate]. */
class TestExchangeRateProvider(private vararg val currenciesWithoutRate: String) : IExchangeRateProvider {
    override suspend fun exchangeCurrencyValue(
        from: CurrencyValue,
        toCurrencyCode: String,
    ): CurrencyValue? {
        if (from.currencyCode == toCurrencyCode) return from
        if (from.currencyCode in currenciesWithoutRate || toCurrencyCode in currenciesWithoutRate) return null
        return CurrencyValue(from.value * 2, toCurrencyCode, isExchanged = true)
    }

    override suspend fun getLastUpdateInfo(): String = ""
}
