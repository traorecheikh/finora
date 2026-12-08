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
    version = 17,
    exportSchema = true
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
                database.addColumnIfMissing("recurring_rules", "categoryId", "INTEGER")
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
        // Entity/domain merge + TypeConverters. Category.color and Transaction.source were added to
        // the entities in this version without SQL; add them if missing so MIGRATION_3_4 can run.
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.addColumnIfMissing("categories", "color", "INTEGER")
                database.addColumnIfMissing("transactions", "source", "TEXT NOT NULL DEFAULT 'manual'")
            }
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
                database.addColumnIfMissing("transactions", "metadata", "TEXT")
                database.addColumnIfMissing("goals", "kind", "TEXT NOT NULL DEFAULT 'SAVINGS'")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.addColumnIfMissing("transactions", "metadata", "TEXT")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.addColumnIfMissing("goals", "kind", "TEXT NOT NULL DEFAULT 'SAVINGS'")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // These goal columns were added to the entity while still at version 10, so fresh
                // installs of that build already have them: add only if missing.
                database.addColumnIfMissing("goals", "streakCount", "INTEGER NOT NULL DEFAULT 0")
                database.addColumnIfMissing("goals", "lastContributionMonth", "INTEGER")
                database.addColumnIfMissing("goals", "priority", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.addColumnIfMissing("recurring_rules", "echeanceDate", "INTEGER")
                database.addColumnIfMissing("recurring_rules", "hypothesisAnnualGrowthRatePct", "REAL")
                database.addColumnIfMissing("recurring_rules", "promotionEventsJson", "TEXT")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.addColumnIfMissing("goals", "createdAt", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.addColumnIfMissing("debts", "interestRatePercent", "REAL DEFAULT NULL")
            }
        }

        /**
         * Repairs schema drift accumulated by entity changes shipped without a version bump
         * (notably Budget.createdAt, added at v10 with no migration and dropped by the v3->4
         * rebuild). Every statement is conditional, so it is safe on any v15 database whether it
         * was upgraded or freshly created. Never destructive.
         */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(database: SupportSQLiteDatabase) {
                ensureFullSchema(database, nowMs = System.currentTimeMillis())
            }
        }

        /**
         * Gives recurring rules a real anchorDay column. The anchor used to be encoded in the
         * milliseconds of nextDate (start of day + 1..31 ms); it is moved to the column and nextDate
         * is stripped back to start of day. Other rules get the anchor their nextDate implied.
         */
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.addColumnIfMissing("recurring_rules", "anchorDay", "INTEGER")
                RecurringAnchorBackfill.apply(database, ZoneId.systemDefault())
            }
        }

        /** Creates missing tables, columns and indices for the current entities. Idempotent. */
        fun ensureFullSchema(db: SupportSQLiteDatabase, nowMs: Long) {
            db.execSQL("CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, icon TEXT, color INTEGER)")
            db.addColumnIfMissing("categories", "icon", "TEXT")
            db.addColumnIfMissing("categories", "color", "INTEGER")

            db.execSQL("CREATE TABLE IF NOT EXISTS transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, occurredAt INTEGER NOT NULL, amountPositive INTEGER NOT NULL, type TEXT NOT NULL, categoryId INTEGER NOT NULL, merchant TEXT, normalizedMerchant TEXT, note TEXT, recurringRuleId INTEGER, source TEXT NOT NULL, metadata TEXT)")
            db.addColumnIfMissing("transactions", "merchant", "TEXT")
            db.addColumnIfMissing("transactions", "normalizedMerchant", "TEXT")
            db.addColumnIfMissing("transactions", "note", "TEXT")
            db.addColumnIfMissing("transactions", "recurringRuleId", "INTEGER")
            db.addColumnIfMissing("transactions", "source", "TEXT NOT NULL DEFAULT 'manual'")
            db.addColumnIfMissing("transactions", "metadata", "TEXT")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_transactions_recurringRuleId_occurredAt ON transactions(recurringRuleId, occurredAt)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_occurredAt ON transactions(occurredAt)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_type_occurredAt ON transactions(type, occurredAt)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_categoryId_occurredAt ON transactions(categoryId, occurredAt)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_normalizedMerchant ON transactions(normalizedMerchant)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_normalizedMerchant_type_amountPositive_occurredAt ON transactions(normalizedMerchant, type, amountPositive, occurredAt)")

            db.execSQL("CREATE TABLE IF NOT EXISTS recurring_rules (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, label TEXT NOT NULL, type TEXT NOT NULL, amountPositive INTEGER NOT NULL, cadence TEXT NOT NULL, nextDate INTEGER NOT NULL, echeanceDate INTEGER, hypothesisAnnualGrowthRatePct REAL, promotionEventsJson TEXT, categoryId INTEGER, isActive INTEGER NOT NULL, debtId INTEGER)")
            db.addColumnIfMissing("recurring_rules", "echeanceDate", "INTEGER")
            db.addColumnIfMissing("recurring_rules", "hypothesisAnnualGrowthRatePct", "REAL")
            db.addColumnIfMissing("recurring_rules", "promotionEventsJson", "TEXT")
            db.addColumnIfMissing("recurring_rules", "categoryId", "INTEGER")
            db.addColumnIfMissing("recurring_rules", "isActive", "INTEGER NOT NULL DEFAULT 1")
            db.addColumnIfMissing("recurring_rules", "debtId", "INTEGER")

            db.execSQL("CREATE TABLE IF NOT EXISTS budgets (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, period TEXT NOT NULL, scope TEXT NOT NULL, categoryId INTEGER, limitAmount INTEGER NOT NULL, rolloverPolicy TEXT NOT NULL, createdAt INTEGER NOT NULL)")
            db.addColumnIfMissing("budgets", "rolloverPolicy", "TEXT NOT NULL DEFAULT 'none'")
            if (db.addColumnIfMissing("budgets", "createdAt", "INTEGER NOT NULL DEFAULT 0")) {
                // createdAt drives carry-over maths: 0 (1970) would invent decades of rollover.
                // Existing budgets start their history at upgrade time.
                db.execSQL("UPDATE budgets SET createdAt = ? WHERE createdAt = 0", arrayOf<Any>(nowMs))
            }

            db.execSQL("CREATE TABLE IF NOT EXISTS goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, targetAmount INTEGER NOT NULL, currentAmount INTEGER NOT NULL, deadline INTEGER, isCompleted INTEGER NOT NULL, kind TEXT NOT NULL, streakCount INTEGER NOT NULL, lastContributionMonth INTEGER, priority INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
            db.addColumnIfMissing("goals", "deadline", "INTEGER")
            db.addColumnIfMissing("goals", "kind", "TEXT NOT NULL DEFAULT 'SAVINGS'")
            db.addColumnIfMissing("goals", "streakCount", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("goals", "lastContributionMonth", "INTEGER")
            db.addColumnIfMissing("goals", "priority", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("goals", "createdAt", "INTEGER NOT NULL DEFAULT 0")

            db.execSQL("CREATE TABLE IF NOT EXISTS transaction_templates (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, amountPositive INTEGER NOT NULL, type TEXT NOT NULL, categoryId INTEGER, merchant TEXT, note TEXT, usageCount INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_templates_updatedAt ON transaction_templates(updatedAt)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_templates_categoryId ON transaction_templates(categoryId)")

            db.execSQL("CREATE TABLE IF NOT EXISTS merchant_category_learning (normalizedMerchant TEXT NOT NULL, categoryId INTEGER NOT NULL, usageCount INTEGER NOT NULL, lastUsedAt INTEGER NOT NULL, PRIMARY KEY(normalizedMerchant, categoryId))")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_merchant_category_learning_normalizedMerchant ON merchant_category_learning(normalizedMerchant)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_merchant_category_learning_categoryId ON merchant_category_learning(categoryId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_merchant_category_learning_lastUsedAt ON merchant_category_learning(lastUsedAt)")

            db.execSQL("CREATE TABLE IF NOT EXISTS wave_suggestions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, amount INTEGER NOT NULL, type TEXT NOT NULL, counterparty TEXT NOT NULL, fee INTEGER, waveBalance INTEGER, rawText TEXT NOT NULL, detectedAt INTEGER NOT NULL, status TEXT NOT NULL)")
            db.addColumnIfMissing("wave_suggestions", "fee", "INTEGER")
            db.addColumnIfMissing("wave_suggestions", "waveBalance", "INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_wave_suggestions_status ON wave_suggestions(status)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_wave_suggestions_detectedAt ON wave_suggestions(detectedAt)")

            db.execSQL("CREATE TABLE IF NOT EXISTS health_score_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, score INTEGER NOT NULL, recordedAt INTEGER NOT NULL)")

            db.execSQL("CREATE TABLE IF NOT EXISTS debts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, label TEXT NOT NULL, counterparty TEXT NOT NULL, direction TEXT NOT NULL, originalAmount INTEGER NOT NULL, remainingAmount INTEGER NOT NULL, createdAt INTEGER NOT NULL, deadlineDate INTEGER, notes TEXT, isCompleted INTEGER NOT NULL, recurringRuleId INTEGER, categoryId INTEGER, interestRatePercent REAL)")
            db.addColumnIfMissing("debts", "recurringRuleId", "INTEGER")
            db.addColumnIfMissing("debts", "categoryId", "INTEGER")
            db.addColumnIfMissing("debts", "interestRatePercent", "REAL DEFAULT NULL")
        }

        /** Column names of [table], read with PRAGMA table_info. */
        fun SupportSQLiteDatabase.columnNames(table: String): Set<String> {
            val names = mutableSetOf<String>()
            query("PRAGMA table_info(`$table`)").use { c ->
                val idx = c.getColumnIndex("name")
                while (c.moveToNext()) names += c.getString(idx)
            }
            return names
        }

        /** Adds [column] to [table] only if the table exists and lacks it. Returns true if added. */
        fun SupportSQLiteDatabase.addColumnIfMissing(table: String, column: String, definition: String): Boolean {
            val existing = columnNames(table)
            if (existing.isEmpty() || column in existing) return false
            execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
            return true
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
                database.addColumnIfMissing("recurring_rules", "debtId", "INTEGER")
            }
        }
    }
}
