package com.finora.app.vm

import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.features.wave.WaveAmounts
import org.junit.Assert.assertEquals
import org.junit.Test

class WaveAmountsTest {

    private fun suggestion(type: TransactionType, amount: Long, fee: Long?) = WaveSuggestion(
        amount = amount, type = type, counterparty = "X", fee = fee, rawText = "", detectedAt = 0L
    )

    @Test
    fun `expense books amount plus fee`() {
        assertEquals(5_100L, WaveAmounts.bookedAmount(suggestion(TransactionType.EXPENSE, 5_000, 100)))
    }

    @Test
    fun `income books amount minus fee and never below zero`() {
        assertEquals(4_900L, WaveAmounts.bookedAmount(suggestion(TransactionType.INCOME, 5_000, 100)))
        assertEquals(0L, WaveAmounts.bookedAmount(TransactionType.INCOME, 50, 100))
    }

    @Test
    fun `missing fee books the plain amount`() {
        assertEquals(5_000L, WaveAmounts.bookedAmount(suggestion(TransactionType.EXPENSE, 5_000, null)))
    }

    @Test
    fun `note mentions the fee only when positive`() {
        assertEquals("Wave · X (frais : 100 FCFA)", WaveAmounts.note(suggestion(TransactionType.EXPENSE, 5_000, 100)))
        assertEquals("Wave · X", WaveAmounts.note(suggestion(TransactionType.EXPENSE, 5_000, 0)))
    }
}
