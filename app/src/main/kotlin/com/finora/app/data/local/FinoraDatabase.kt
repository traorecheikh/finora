package com.finora.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.ZoneId
import com.finora.app.data.local.dao.BudgetDao
import com.finora.app.data.local.dao.CategoryDao
import com.finora.app.data.local.dao.DebtDao
import com.finora.app.data.local.dao.GoalDao
import com.finora.app.data.local.dao.MerchantCategoryLearningDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.data.local.dao.WaveSuggestionDao
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.HealthScoreHistory
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.WaveSuggestion

@Database(
    entities = [
        Transaction::class,
        Category::class,
        RecurringRule::class,
        Budget::class,
        Goal::class,
        MerchantCategoryLearning::class,
        WaveSuggestion::class,
        HealthScoreHistory::class,
        Debt::class
    ],
    version = 18,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class FinoraDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun goalDao(): GoalDao
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun categoryDao(): CategoryDao
    abstract fun merchantCategoryLearningDao(): MerchantCategoryLearningDao
    abstract fun waveSuggestionDao(): WaveSuggestionDao
    abstract fun healthScoreHistoryDao(): com.finora.app.data.local.dao.HealthScoreHistoryDao
    abstract fun debtDao(): DebtDao

    fun runMaintenance() {
        val db = openHelper.writableDatabase
        db.execSQL("VACUUM")
        db.execSQL("ANALYZE")
    }

    companion object {
        fun SupportSQLiteDatabase.columnNames(table: String): Set<String> {
            val names = mutableSetOf<String>()
            query("PRAGMA table_info(`$table`)").use { c ->
                val idx = c.getColumnIndex("name")
                while (c.moveToNext()) names += c.getString(idx)
            }
            return names
        }
    }
}
