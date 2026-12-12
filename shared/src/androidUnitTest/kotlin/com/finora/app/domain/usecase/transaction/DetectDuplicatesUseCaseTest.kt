package com.finora.app.domain.usecase.transaction

import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DetectDuplicatesUseCaseTest {

    private val useCase = DetectDuplicatesUseCase()

    @Test
    fun `returns ask_confirmation in mid confidence band`() {
        val now = 1_700_000_000_000L
        val incoming = transaction(
            occurredAt = now,
            amountPositive = 10_000L,
            merchant = "Orange Money"
        )
        val existing = transaction(
            occurredAt = now - (72L * 60L * 60L * 1000L),
            amountPositive = 10_050L,
            merchant = "Orange Money"
        )

        val result = useCase(incoming, listOf(existing))

        assertNotNull(result)
        assertEquals(SuggestionAction.ASK_CONFIRMATION, result!!.action)
    }

    @Test
    fun `returns auto_prefill for very strong duplicate`() {
        val now = 1_700_000_000_000L
        val incoming = transaction(now, 10_000L, "Carrefour")
        val existing = transaction(now, 10_000L, "Carrefour")

        val result = useCase(incoming, listOf(existing))

        assertNotNull(result)
        assertEquals(SuggestionAction.AUTO_PREFILL, result!!.action)
    }

    @Test
    fun `returns null below 60 confidence`() {
        val now = 1_700_000_000_000L
        val incoming = transaction(now, 10_000L, "Uber")
        val existing = transaction(now, 50_000L, "Uber")

        val result = useCase(incoming, listOf(existing))

        assertNull(result)
    }

    private fun transaction(
        occurredAt: Long,
        amountPositive: Long,
        merchant: String
    ): Transaction = Transaction(
        occurredAt = occurredAt,
        amountPositive = amountPositive,
        type = TransactionType.EXPENSE,
        categoryId = 1L,
        merchant = merchant,
        normalizedMerchant = merchant.lowercase()
    )
}
