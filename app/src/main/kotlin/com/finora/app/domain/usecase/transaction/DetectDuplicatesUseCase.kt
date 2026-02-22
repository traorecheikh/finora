package com.finora.app.domain.usecase.transaction

import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.TransactionRepository
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

class DetectDuplicatesUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository
) {
    suspend operator fun invoke(newTransaction: Transaction, existingTransactions: List<Transaction>): Boolean {
        return existingTransactions.any { existing ->
            Math.abs(existing.amountPositive - newTransaction.amountPositive) < 0.01 &&
            existing.type == newTransaction.type &&
            Math.abs(existing.occurredAt - newTransaction.occurredAt) < Duration.ofHours(2).toMillis()
        }
    }
}
