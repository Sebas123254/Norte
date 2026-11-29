package com.sierracode.norte.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyConverterTest {
    @Test
    fun conversionPreviewUsesTargetCurrencyPerSourceCurrency() {
        assertEquals(500L, convertCurrencyCents(10_000L, 0.05))
    }

    @Test
    fun conversionRoundsToNearestCent() {
        assertEquals(62L, convertCurrencyCents(123L, 0.5))
    }
}
