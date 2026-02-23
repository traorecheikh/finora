package com.finora.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrencyExtensionsTest {

    @Test
    fun `parses integer fcfa strings`() {
        assertEquals(500L, "500 FCFA".toMoneyAmountOrNull())
        assertEquals(1_500L, "1 500".toMoneyAmountOrNull())
        assertEquals(1_500L, "1,500".toMoneyAmountOrNull())
    }

    @Test
    fun `parses decimal amounts with rounding`() {
        assertEquals(1_000L, "1000.4".toMoneyAmountOrNull())
        assertEquals(1_001L, "1000.5".toMoneyAmountOrNull())
        assertEquals(1_001L, "1000,5".toMoneyAmountOrNull())
    }

    @Test
    fun `returns null for invalid money`() {
        assertNull("abc".toMoneyAmountOrNull())
        assertNull("".toMoneyAmountOrNull())
    }
}
