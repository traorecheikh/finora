package com.finora.app.data.repository

import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class TransactionRepositoryImpl @Inject constructor(
    private val dao: TransactionDao
) : TransactionRepository {
    override fun getAllTransactions(): Flow<List<Transaction>> = dao.getAllTransactions()
    override suspend fun insertTransaction(transaction: Transaction) = dao.insertTransaction(transaction)
    override suspend fun updateTransaction(transaction: Transaction) = dao.updateTransaction(transaction)
    override suspend fun deleteTransaction(transaction: Transaction) = dao.deleteTransaction(transaction)
}
