package com.finora.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.finora.app.data.local.dao.BudgetDao
import com.finora.app.data.local.dao.GoalDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.data.local.entities.*

@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        RecurringRuleEntity::class,
        BudgetEntity::class,
        GoalEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FinoraDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun goalDao(): GoalDao
    abstract fun recurringRuleDao(): RecurringRuleDao
}
