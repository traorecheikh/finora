package com.finora.app.di

import com.finora.app.data.repository.BudgetRepositoryImpl
import com.finora.app.data.repository.CategoryRepositoryImpl
import com.finora.app.data.repository.GoalRepositoryImpl
import com.finora.app.data.repository.MerchantCategoryLearningRepositoryImpl
import com.finora.app.data.repository.RecurringRuleRepositoryImpl
import com.finora.app.data.repository.TransactionRepositoryImpl
import com.finora.app.data.repository.TransactionTemplateRepositoryImpl
import com.finora.app.data.repository.WaveSuggestionRepositoryImpl
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.TransactionTemplateRepository
import com.finora.app.domain.repository.WaveSuggestionRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindTransactionRepository(
        impl: TransactionRepositoryImpl
    ): TransactionRepository

    @Binds
    @Singleton
    abstract fun bindBudgetRepository(
        impl: BudgetRepositoryImpl
    ): BudgetRepository

    @Binds
    @Singleton
    abstract fun bindGoalRepository(
        impl: GoalRepositoryImpl
    ): GoalRepository

    @Binds
    @Singleton
    abstract fun bindRecurringRuleRepository(
        impl: RecurringRuleRepositoryImpl
    ): RecurringRuleRepository

    @Binds
    @Singleton
    abstract fun bindCategoryRepository(
        impl: CategoryRepositoryImpl
    ): CategoryRepository

    @Binds
    @Singleton
    abstract fun bindTransactionTemplateRepository(
        impl: TransactionTemplateRepositoryImpl
    ): TransactionTemplateRepository

    @Binds
    @Singleton
    abstract fun bindMerchantCategoryLearningRepository(
        impl: MerchantCategoryLearningRepositoryImpl
    ): MerchantCategoryLearningRepository

    @Binds
    @Singleton
    abstract fun bindWaveSuggestionRepository(
        impl: WaveSuggestionRepositoryImpl
    ): WaveSuggestionRepository
}
