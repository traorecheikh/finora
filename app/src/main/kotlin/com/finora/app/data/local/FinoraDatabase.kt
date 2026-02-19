package com.finora.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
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
}
