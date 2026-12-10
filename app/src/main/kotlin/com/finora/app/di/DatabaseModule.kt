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
            // Pre-release app: no upgrade path from older installs; an old database is rebuilt.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    // Everyday French names (no "Business"/"Shopping"); the picker labels match these.
                    listOf(
                        Triple(1L,  "Sans catégorie",   null),
                        Triple(2L,  "Alimentation",     "icons/food.png"),
                        Triple(3L,  "Transport",        "icons/transport.png"),
                        Triple(4L,  "Logement",         "icons/rent.png"),
                        Triple(5L,  "Loisirs",          "icons/entertainment.png"),
                        Triple(6L,  "Santé",            "icons/health.png"),
                        Triple(7L,  "Salaire",          "icons/salary.png"),
                        Triple(8L,  "Restaurant",       "icons/restaurant.png"),
                        Triple(9L,  "Achats",           "icons/shopping.png"),
                        Triple(10L, "Courses",          "icons/groceries.png"),
                        Triple(11L, "Abonnements",      "icons/subscriptions.png"),
                        Triple(12L, "Factures",         "icons/bills.png"),
                        Triple(13L, "Eau et électricité", "icons/utilities.png"),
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
                        Triple(26L, "Dons",             "icons/charity.png"),
                        Triple(27L, "Animaux",          "icons/pets.png"),
                        Triple(28L, "Cadeaux",          "icons/gift.png"),
                        Triple(29L, "Remboursement",    "icons/refund.png"),
                        Triple(30L, "Activité pro",     "icons/business.png"),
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
