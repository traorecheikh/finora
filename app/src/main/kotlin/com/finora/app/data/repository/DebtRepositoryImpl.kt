package com.finora.app.data.repository

import com.finora.app.data.local.dao.DebtDao
import com.finora.app.domain.model.Debt
import com.finora.app.domain.repository.DebtRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DebtRepositoryImpl @Inject constructor(
    private val dao: DebtDao
) : DebtRepository {
    override fun getAllDebts(): Flow<List<Debt>> = dao.getAllDebts()
    override fun getActiveDebts(): Flow<List<Debt>> = dao.getActiveDebts()
    override suspend fun getDebtById(id: Long): Debt? = dao.getDebtById(id)
    override suspend fun insertDebt(debt: Debt): Long = dao.insertDebt(debt)
    override suspend fun deleteDebt(debt: Debt) = dao.deleteDebt(debt)
    override suspend fun updateProgress(id: Long, remaining: Long, completed: Boolean) =
        dao.updateProgress(id, remaining, completed)
    override suspend fun deleteAll() = dao.deleteAll()
}
