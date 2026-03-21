package com.finora.app.domain.repository

import com.finora.app.domain.model.Debt
import kotlinx.coroutines.flow.Flow

interface DebtRepository {
    fun getAllDebts(): Flow<List<Debt>>
    fun getActiveDebts(): Flow<List<Debt>>
    suspend fun getDebtById(id: Long): Debt?
    suspend fun insertDebt(debt: Debt): Long
    suspend fun deleteDebt(debt: Debt)
    suspend fun updateProgress(id: Long, remaining: Long, completed: Boolean)
    suspend fun deleteAll()
}
