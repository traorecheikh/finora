package com.finora.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.dao.BudgetDao
import com.finora.app.data.local.dao.CategoryDao
import com.finora.app.data.local.dao.DebtDao
import com.finora.app.data.local.dao.GoalDao
import com.finora.app.data.local.dao.MerchantCategoryLearningDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.data.local.dao.TransactionTemplateDao
import com.finora.app.data.local.dao.WaveSuggestionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FinoraDatabase {
        return Room.databaseBuilder(context, FinoraDatabase::class.java, "finora_db")
            .addMigrations(
                FinoraDatabase.MIGRATION_1_2,
                FinoraDatabase.MIGRATION_2_3,
                FinoraDatabase.MIGRATION_3_4,
                FinoraDatabase.MIGRATION_4_5,
                FinoraDatabase.MIGRATION_5_6,
                FinoraDatabase.MIGRATION_6_7,
                FinoraDatabase.MIGRATION_7_8,
                FinoraDatabase.MIGRATION_8_9,
                FinoraDatabase.MIGRATION_9_10,
                FinoraDatabase.MIGRATION_8_10,
                FinoraDatabase.MIGRATION_10_11,
                FinoraDatabase.MIGRATION_11_12,
                FinoraDatabase.MIGRATION_12_13,
                FinoraDatabase.MIGRATION_13_14,
                FinoraDatabase.MIGRATION_14_15,
                FinoraDatabase.MIGRATION_15_16,
                FinoraDatabase.MIGRATION_16_17
            )
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    listOf(
                        Triple(1L,  "Sans catégorie",   null),
                        Triple(2L,  "Alimentation",     "icons/food.png"),
                        Triple(3L,  "Transport",        "icons/transport.png"),
                        Triple(4L,  "Logement",         "icons/rent.png"),
                        Triple(5L,  "Loisirs",          "icons/entertainment.png"),
                        Triple(6L,  "Santé",            "icons/health.png"),
                        Triple(7L,  "Salaire",          "icons/salary.png"),
                        Triple(8L,  "Restaurant",       "icons/restaurant.png"),
                        Triple(9L,  "Shopping",         "icons/shopping.png"),
                        Triple(10L, "Courses",          "icons/groceries.png"),
                        Triple(11L, "Abonnements",      "icons/subscriptions.png"),
                        Triple(12L, "Factures",         "icons/bills.png"),
                        Triple(13L, "Services",         "icons/utilities.png"),
                        Triple(14L, "Investissement",   "icons/investment.png"),
                        Triple(15L, "Freelance",        "icons/freelance.png"),
                        Triple(16L, "Bonus",            "icons/bonus.png"),
                        Triple(17L, "Éducation",        "icons/education.png"),
                        Triple(18L, "Sport",            "icons/fitness.png"),
                        Triple(19L, "Vêtements",        "icons/clothing.png"),
                        Triple(20L, "Beauté",           "icons/beauty.png"),
                        Triple(21L, "Technologie",      "icons/tech.png"),
                        Triple(22L, "Voyage",           "icons/travel.png"),
                        Triple(23L, "Assurance",        "icons/insurance.png"),
                        Triple(24L, "Entretien",        "icons/maintenance.png"),
                        Triple(25L, "Famille",          "icons/family.png"),
                        Triple(26L, "Charité",          "icons/charity.png"),
                        Triple(27L, "Animaux",          "icons/pets.png"),
                        Triple(28L, "Cadeaux",          "icons/gift.png"),
                        Triple(29L, "Remboursement",    "icons/refund.png"),
                        Triple(30L, "Business",         "icons/business.png"),
                        Triple(31L, "Autre",            "icons/other.png")
                    ).forEach { (id, name, icon) ->
                        val iconVal = if (icon != null) "'$icon'" else "NULL"
                        db.execSQL("INSERT INTO categories (id, name, icon, color) VALUES ($id, '$name', $iconVal, NULL)")
                    }
                }
            })
            .build()
    }

    @Provides @Singleton
    fun provideTransactionDao(db: FinoraDatabase): TransactionDao = db.transactionDao()

    @Provides @Singleton
    fun provideBudgetDao(db: FinoraDatabase): BudgetDao = db.budgetDao()

    @Provides @Singleton
    fun provideGoalDao(db: FinoraDatabase): GoalDao = db.goalDao()

    @Provides @Singleton
    fun provideRecurringRuleDao(db: FinoraDatabase): RecurringRuleDao = db.recurringRuleDao()

    @Provides @Singleton
    fun provideCategoryDao(db: FinoraDatabase): CategoryDao = db.categoryDao()

    @Provides @Singleton
    fun provideTransactionTemplateDao(db: FinoraDatabase): TransactionTemplateDao = db.transactionTemplateDao()

    @Provides @Singleton
    fun provideMerchantCategoryLearningDao(db: FinoraDatabase): MerchantCategoryLearningDao =
        db.merchantCategoryLearningDao()

    @Provides @Singleton
    fun provideWaveSuggestionDao(db: FinoraDatabase): WaveSuggestionDao =
        db.waveSuggestionDao()

    @Provides @Singleton
    fun provideHealthScoreHistoryDao(db: FinoraDatabase): com.finora.app.data.local.dao.HealthScoreHistoryDao =
        db.healthScoreHistoryDao()

    @Provides
    @Singleton
    fun provideHealthScoreHistoryRepository(
        dao: com.finora.app.data.local.dao.HealthScoreHistoryDao
    ): com.finora.app.domain.repository.HealthScoreHistoryRepository =
        com.finora.app.data.repository.HealthScoreHistoryRepositoryImpl(dao)

    @Provides @Singleton
    fun provideDebtDao(db: FinoraDatabase): DebtDao = db.debtDao()
}
