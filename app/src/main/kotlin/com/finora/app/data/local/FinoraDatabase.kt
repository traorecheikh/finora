package com.finora.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.finora.app.data.local.dao.BudgetDao
import com.finora.app.data.local.dao.CategoryDao
import com.finora.app.data.local.dao.GoalDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction

@Database(
    entities = [
        Transaction::class,
        Category::class,
        RecurringRule::class,
        Budget::class,
        Goal::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class FinoraDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun goalDao(): GoalDao
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE recurring_rules ADD COLUMN categoryId INTEGER")
                database.execSQL(
                    """
                    DELETE FROM transactions
                    WHERE recurringRuleId IS NOT NULL
                      AND id NOT IN (
                        SELECT MIN(id)
                        FROM transactions
                        WHERE recurringRuleId IS NOT NULL
                        GROUP BY recurringRuleId, occurredAt
                      )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_transactions_recurringRuleId_occurredAt ON transactions(recurringRuleId, occurredAt)"
                )
            }
        }

        // Entity/domain merge + TypeConverters added — no schema column changes.
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) { }
        }
    }
}
