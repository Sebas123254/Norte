package com.sierracode.norte.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyParsingTest {

    @Test
    fun parsesDecimalCommaAndDot() {
        assertEquals(1234L, parseMoneyToCents("12.34"))
        assertEquals(1234L, parseMoneyToCents("12,34"))
    }

    @Test
    fun parsesGroupedAmountsInEitherLocale() {
        assertEquals(123456L, parseMoneyToCents("1,234.56"))
        assertEquals(123456L, parseMoneyToCents("1.234,56"))
        assertEquals(123400L, parseMoneyToCents("1,234"))
    }

    @Test
    fun sanitizesDecimalInputToOneSeparatorAndTwoFractionDigits() {
        assertEquals("12.34", sanitizeDecimalInput("12.345", maxFractionDigits = 2))
        assertEquals("12,34", sanitizeDecimalInput("12,34.56", maxFractionDigits = 2))
        assertEquals("0.0525", sanitizeDecimalInput("0.0525"))
        assertEquals("12.", sanitizeDecimalInput("1a2.3", maxFractionDigits = 0))
    }

    @Test
    fun rejectsPrecisionAndValuesThatDoNotFitInLong() {
        assertNull(parseMoneyToCents("1.234"))
        assertNull(parseMoneyToCents("999999999999999999999999"))
        assertNull(parseMoneyToCents("not an amount"))
    }
}
