package com.finora.app.domain.usecase.backup

import android.content.Context
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.*
import com.finora.app.domain.repository.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject

class CreateSnapshotUseCase @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val goalRepository: GoalRepository,
    private val preferenceManager: PreferenceManager
) {
    private val json = Json { 
        prettyPrint = true
        encodeDefaults = true 
    }

    suspend operator fun invoke(): Result<File> = runCatching {
        val snapshot = FinoraSnapshot(
            timestamp = System.currentTimeMillis(),
            transactions = transactionRepository.getAllTransactions().first().map { it.toTxSnapshot() },
            categories = categoryRepository.getAllCategories().first().map { it.toCatSnapshot() },
            recurringRules = recurringRuleRepository.getAllRecurringRules().first().map { it.toRuleSnapshot() },
            budgets = budgetRepository.getAllBudgets().first().map { it.toBudgetSnapshot() },
            goals = goalRepository.getAllGoals().first().map { it.toGoalSnapshot() }
        )
        
        val jsonStr = json.encodeToString(FinoraSnapshot.serializer(), snapshot)
        val backupDir = File(context.filesDir, "backups").also { it.mkdirs() }
        val file = File(backupDir, "finora_backup_${System.currentTimeMillis()}.json")
        file.writeText(jsonStr)

        // Prune: keep only the 5 most recent backups
        backupDir.listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(5)
            ?.forEach { it.delete() }

        preferenceManager.setLastBackupEpochMs(snapshot.timestamp)
        file
    }

    private fun Transaction.toTxSnapshot() = TransactionSnapshot(occurredAt, amountPositive, type, categoryId, merchant, note, source)
    private fun Category.toCatSnapshot() = CategorySnapshot(id, name, color, icon)
    private fun RecurringRule.toRuleSnapshot() = RecurringRuleSnapshot(
        label = label,
        type = type,
        amountPositive = amountPositive,
        cadence = cadence,
        nextDate = nextDate,
        echeanceDate = echeanceDate,
        hypothesisAnnualGrowthRatePct = hypothesisAnnualGrowthRatePct,
        promotionEventsJson = promotionEventsJson,
        categoryId = categoryId,
        isActive = isActive
    )
    private fun Budget.toBudgetSnapshot() = BudgetSnapshot(period, scope, categoryId, limitAmount, rolloverPolicy)
    private fun Goal.toGoalSnapshot() = GoalSnapshot(name, targetAmount, currentAmount, deadline, isCompleted, kind, priority)
}
