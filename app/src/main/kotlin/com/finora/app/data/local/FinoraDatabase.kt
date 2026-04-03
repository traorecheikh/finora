package com.finora.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.finora.app.data.local.dao.BudgetDao
import com.finora.app.data.local.dao.CategoryDao
import com.finora.app.data.local.dao.DebtDao
import com.finora.app.data.local.dao.GoalDao
import com.finora.app.data.local.dao.MerchantCategoryLearningDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.data.local.dao.TransactionTemplateDao
import com.finora.app.data.local.dao.WaveSuggestionDao
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.HealthScoreHistory
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionTemplate
import com.finora.app.domain.model.WaveSuggestion

@Database(
    entities = [
        Transaction::class,
        Category::class,
        RecurringRule::class,
        Budget::class,
        Goal::class,
        TransactionTemplate::class,
        MerchantCategoryLearning::class,
        WaveSuggestion::class,
        HealthScoreHistory::class,
        Debt::class
    ],
    version = 15,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class FinoraDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun goalDao(): GoalDao
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionTemplateDao(): TransactionTemplateDao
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

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS transactions_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        occurredAt INTEGER NOT NULL,
                        amountPositive INTEGER NOT NULL,
                        type TEXT NOT NULL,
                        categoryId INTEGER NOT NULL,
                        merchant TEXT,
                        normalizedMerchant TEXT,
                        note TEXT,
                        recurringRuleId INTEGER,
                        source TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    INSERT INTO transactions_new (
                        id, occurredAt, amountPositive, type, categoryId, merchant, normalizedMerchant, note, recurringRuleId, source
                    )
                    SELECT
                        id,
                        occurredAt,
                        CAST(ROUND(amountPositive) AS INTEGER),
                        type,
                        categoryId,
                        merchant,
                        CASE
                            WHEN merchant IS NULL OR TRIM(merchant) = '' THEN NULL
                            ELSE LOWER(TRIM(merchant))
                        END,
                        note,
                        recurringRuleId,
                        source
                    FROM transactions
                    """.trimIndent()
                )
                database.execSQL("DROP TABLE transactions")
                database.execSQL("ALTER TABLE transactions_new RENAME TO transactions")
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_transactions_recurringRuleId_occurredAt ON transactions(recurringRuleId, occurredAt)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_occurredAt ON transactions(occurredAt)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_type_occurredAt ON transactions(type, occurredAt)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_categoryId_occurredAt ON transactions(categoryId, occurredAt)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_normalizedMerchant ON transactions(normalizedMerchant)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_normalizedMerchant_type_amountPositive_occurredAt ON transactions(normalizedMerchant, type, amountPositive, occurredAt)"
                )

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS recurring_rules_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        label TEXT NOT NULL,
                        type TEXT NOT NULL,
                        amountPositive INTEGER NOT NULL,
                        cadence TEXT NOT NULL,
                        nextDate INTEGER NOT NULL,
                        categoryId INTEGER,
                        isActive INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    INSERT INTO recurring_rules_new (
                        id, label, type, amountPositive, cadence, nextDate, categoryId, isActive
                    )
                    SELECT
                        id,
                        label,
                        type,
                        CAST(ROUND(amountPositive) AS INTEGER),
                        cadence,
                        nextDate,
                        categoryId,
                        isActive
                    FROM recurring_rules
                    """.trimIndent()
                )
                database.execSQL("DROP TABLE recurring_rules")
                database.execSQL("ALTER TABLE recurring_rules_new RENAME TO recurring_rules")

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS budgets_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        period TEXT NOT NULL,
                        scope TEXT NOT NULL,
                        categoryId INTEGER,
                        limitAmount INTEGER NOT NULL,
                        rolloverPolicy TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    INSERT INTO budgets_new (
                        id, period, scope, categoryId, limitAmount, rolloverPolicy
                    )
                    SELECT
                        id,
                        period,
                        scope,
                        categoryId,
                        CAST(ROUND(limitAmount) AS INTEGER),
                        rolloverPolicy
                    FROM budgets
                    """.trimIndent()
                )
                database.execSQL("DROP TABLE budgets")
                database.execSQL("ALTER TABLE budgets_new RENAME TO budgets")

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS goals_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        targetAmount INTEGER NOT NULL,
                        currentAmount INTEGER NOT NULL,
                        deadline INTEGER,
                        isCompleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    INSERT INTO goals_new (
                        id, name, targetAmount, currentAmount, deadline, isCompleted
                    )
                    SELECT
                        id,
                        name,
                        CAST(ROUND(targetAmount) AS INTEGER),
                        CAST(ROUND(currentAmount) AS INTEGER),
                        deadline,
                        isCompleted
                    FROM goals
                    """.trimIndent()
                )
                database.execSQL("DROP TABLE goals")
                database.execSQL("ALTER TABLE goals_new RENAME TO goals")

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS transaction_templates (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        amountPositive INTEGER NOT NULL,
                        type TEXT NOT NULL,
                        categoryId INTEGER,
                        merchant TEXT,
                        note TEXT,
                        usageCount INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transaction_templates_updatedAt ON transaction_templates(updatedAt)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transaction_templates_categoryId ON transaction_templates(categoryId)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_normalizedMerchant_type_amountPositive_occurredAt ON transactions(normalizedMerchant, type, amountPositive, occurredAt)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS merchant_category_learning (
                        normalizedMerchant TEXT NOT NULL,
                        categoryId INTEGER NOT NULL,
                        usageCount INTEGER NOT NULL,
                        lastUsedAt INTEGER NOT NULL,
                        PRIMARY KEY(normalizedMerchant, categoryId)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_merchant_category_learning_normalizedMerchant ON merchant_category_learning(normalizedMerchant)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_merchant_category_learning_categoryId ON merchant_category_learning(categoryId)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_merchant_category_learning_lastUsedAt ON merchant_category_learning(lastUsedAt)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS wave_suggestions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        amount INTEGER NOT NULL,
                        type TEXT NOT NULL,
                        counterparty TEXT NOT NULL,
                        fee INTEGER,
                        waveBalance INTEGER,
                        rawText TEXT NOT NULL,
                        detectedAt INTEGER NOT NULL,
                        status TEXT NOT NULL DEFAULT 'pending'
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_wave_suggestions_status ON wave_suggestions(status)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_wave_suggestions_detectedAt ON wave_suggestions(detectedAt)"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS health_score_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        score INTEGER NOT NULL,
                        recordedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_10 = object : Migration(8, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transactions ADD COLUMN metadata TEXT")
                database.execSQL("ALTER TABLE goals ADD COLUMN kind TEXT NOT NULL DEFAULT 'SAVINGS'")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transactions ADD COLUMN metadata TEXT")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE goals ADD COLUMN kind TEXT NOT NULL DEFAULT 'SAVINGS'")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE goals ADD COLUMN streakCount INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE goals ADD COLUMN lastContributionMonth INTEGER")
                database.execSQL("ALTER TABLE goals ADD COLUMN priority INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE recurring_rules ADD COLUMN echeanceDate INTEGER")
                database.execSQL("ALTER TABLE recurring_rules ADD COLUMN hypothesisAnnualGrowthRatePct REAL")
                database.execSQL("ALTER TABLE recurring_rules ADD COLUMN promotionEventsJson TEXT")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE goals ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE debts ADD COLUMN interestRatePercent REAL DEFAULT NULL")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS debts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        label TEXT NOT NULL,
                        counterparty TEXT NOT NULL,
                        direction TEXT NOT NULL,
                        originalAmount INTEGER NOT NULL,
                        remainingAmount INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        deadlineDate INTEGER,
                        notes TEXT,
                        isCompleted INTEGER NOT NULL DEFAULT 0,
                        recurringRuleId INTEGER,
                        categoryId INTEGER
                    )
                """.trimIndent())
                database.execSQL("ALTER TABLE recurring_rules ADD COLUMN debtId INTEGER")
            }
        }
    }
}
