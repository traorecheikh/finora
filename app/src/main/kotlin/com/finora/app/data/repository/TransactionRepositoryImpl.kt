package com.finora.app.data.repository

import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.data.local.entities.TransactionEntity
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class TransactionRepositoryImpl @Inject constructor(
    private val dao: TransactionDao
) : TransactionRepository {

    override fun getAllTransactions(): Flow<List<Transaction>> {
        return dao.getAllTransactions().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun insertTransaction(transaction: Transaction) {
        dao.insertTransaction(transaction.toEntity())
    }

    override suspend fun deleteTransaction(transaction: Transaction) {
        dao.deleteTransaction(transaction.toEntity())
    }

    // Mapper extension functions
    private fun TransactionEntity.toDomain() = Transaction(
        id = id,
        occurredAt = occurredAt,
        amountPositive = amountPositive,
        type = TransactionType.valueOf(type),
        categoryId = categoryId,
        merchant = merchant,
        note = note,
        recurringRuleId = recurringRuleId,
        source = source
    )

    private fun Transaction.toEntity() = TransactionEntity(
        id = id,
        occurredAt = occurredAt,
        amountPositive = amountPositive,
        type = type.name,
        categoryId = categoryId,
        merchant = merchant,
        note = note,
        recurringRuleId = recurringRuleId,
        source = source
    )
}
