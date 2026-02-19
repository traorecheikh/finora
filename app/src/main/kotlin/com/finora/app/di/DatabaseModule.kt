package com.finora.app.di

import android.content.Context
import androidx.room.Room
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.dao.BudgetDao
import com.finora.app.data.local.dao.GoalDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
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
        return Room.databaseBuilder(
            context,
            FinoraDatabase::class.java,
            "finora_db"
        ).build()
    }

    @Provides
    fun provideTransactionDao(database: FinoraDatabase): TransactionDao {
        return database.transactionDao()
    }

    @Provides
    fun provideBudgetDao(database: FinoraDatabase): BudgetDao {
        return database.budgetDao()
    }

    @Provides
    fun provideGoalDao(database: FinoraDatabase): GoalDao {
        return database.goalDao()
    }

    @Provides
    fun provideRecurringRuleDao(database: FinoraDatabase): RecurringRuleDao {
        return database.recurringRuleDao()
    }
}
