package com.finora.app.di

import com.finora.app.core.ai.CoreIdentityEngine
import com.finora.app.core.ai.GeminiService
import com.finora.app.core.security.AndroidDeviceSecurity
import com.finora.app.core.security.DeviceSecurity
import com.finora.app.core.security.KeyVault
import com.finora.app.core.update.AppUpdater
import com.finora.app.core.update.UpdateViewModel
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.data.repository.BudgetRepositoryImpl
import com.finora.app.data.repository.CategoryRepositoryImpl
import com.finora.app.data.repository.DebtRepositoryImpl
import com.finora.app.data.repository.GoalRepositoryImpl
import com.finora.app.data.repository.HealthScoreHistoryRepositoryImpl
import com.finora.app.data.repository.MerchantCategoryLearningRepositoryImpl
import com.finora.app.data.repository.RecurringRuleRepositoryImpl
import com.finora.app.data.repository.TransactionRepositoryImpl
import com.finora.app.data.repository.WaveSuggestionRepositoryImpl
import com.finora.app.data.worker.AnalyticsRefreshWorker
import com.finora.app.data.worker.BehavioralReminderWorker
import com.finora.app.data.worker.DatabaseMaintenanceWorker
import com.finora.app.data.worker.RecurringDiscoveryWorker
import com.finora.app.data.worker.RecurringRulesWorker
import com.finora.app.data.worker.SpendingVelocityWorker
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.HealthScoreHistoryRepository
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.SimulationRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.domain.usecase.backup.CreateSnapshotUseCase
import com.finora.app.domain.usecase.backup.RestoreSnapshotUseCase
import com.finora.app.domain.usecase.backup.SnapshotStore
import com.finora.app.domain.usecase.category.DeleteCategoryUseCase
import com.finora.app.domain.usecase.category.MergeCategoriesUseCase
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.category.SuggestCategoryForMerchantUseCase
import com.finora.app.domain.usecase.debt.ComputeDebtMetricsUseCase
import com.finora.app.domain.usecase.debt.SuggestDebtReimbursementUseCase
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.forecast.PredictSalaryUseCase
import com.finora.app.domain.usecase.health.ComputeHealthScoreUseCase
import com.finora.app.domain.usecase.imports.ImportJsonUseCase
import com.finora.app.domain.usecase.health.ComputeSpendingCapacityUseCase
import com.finora.app.domain.usecase.insight.GenerateInsightsUseCase
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import com.finora.app.domain.usecase.transaction.DetectDuplicatesUseCase
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import com.finora.app.features.assistant.AssistantViewModel
import com.finora.app.features.bilan.BilanViewModel
import com.finora.app.features.budgets.BudgetHistoryViewModel
import com.finora.app.features.budgets.BudgetViewModel
import com.finora.app.features.capacity.CapacityViewModel
import com.finora.app.features.categories.CategoriesViewModel
import com.finora.app.features.debts.DebtDetailViewModel
import com.finora.app.features.debts.DebtPaymentSupport
import com.finora.app.features.debts.DebtsViewModel
import com.finora.app.features.goals.GoalDetailViewModel
import com.finora.app.features.goals.GoalsViewModel
import com.finora.app.features.home.HomeViewModel
import com.finora.app.features.onboarding.OnboardingCommitter
import com.finora.app.features.onboarding.OnboardingViewModel
import com.finora.app.features.plans.PlansViewModel
import com.finora.app.features.recurring.RecurringRulesViewModel
import com.finora.app.features.settings.SettingsViewModel
import com.finora.app.features.transactions.TransactionDetailViewModel
import com.finora.app.features.transactions.TransactionsViewModel
import com.finora.app.features.wave.WaveBookingService
import com.finora.app.features.wave.WaveInboxViewModel
import com.finora.app.ui.RootViewModel
import com.finora.app.core.platform.AssistantAi
import com.finora.app.core.platform.AutoBackup
import com.finora.app.core.platform.DbTransactionRunner
import com.finora.app.core.platform.WaveNotifications
import com.finora.app.data.local.datastore.DataStorePreferenceStore
import com.finora.app.data.local.datastore.PreferenceStore
import com.finora.app.platform.AndroidWaveNotifications
import com.finora.app.platform.RoomTransactionRunner
import com.finora.app.platform.SnapshotAutoBackup
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Android dependency graph (replaces the former Hilt modules). */
val appModule = module {
    // Database
    single { buildFinoraDatabase(androidContext()) }
    single { get<FinoraDatabase>().transactionDao() }
    single { get<FinoraDatabase>().budgetDao() }
    single { get<FinoraDatabase>().goalDao() }
    single { get<FinoraDatabase>().recurringRuleDao() }
    single { get<FinoraDatabase>().categoryDao() }
    single { get<FinoraDatabase>().merchantCategoryLearningDao() }
    single { get<FinoraDatabase>().waveSuggestionDao() }
    single { get<FinoraDatabase>().healthScoreHistoryDao() }
    single { get<FinoraDatabase>().debtDao() }

    // Repositories
    singleOf(::TransactionRepositoryImpl) { bind<TransactionRepository>() }
    singleOf(::BudgetRepositoryImpl) { bind<BudgetRepository>() }
    singleOf(::GoalRepositoryImpl) { bind<GoalRepository>() }
    singleOf(::RecurringRuleRepositoryImpl) { bind<RecurringRuleRepository>() }
    singleOf(::CategoryRepositoryImpl) { bind<CategoryRepository>() }
    singleOf(::MerchantCategoryLearningRepositoryImpl) { bind<MerchantCategoryLearningRepository>() }
    singleOf(::WaveSuggestionRepositoryImpl) { bind<WaveSuggestionRepository>() }
    singleOf(::HealthScoreHistoryRepositoryImpl) { bind<HealthScoreHistoryRepository>() }
    singleOf(::DebtRepositoryImpl) { bind<DebtRepository>() }
    singleOf(::SimulationRepository)

    // Platform services
    single<PreferenceStore> { DataStorePreferenceStore(androidContext()) }
    singleOf(::PreferenceManager)
    singleOf(::RoomTransactionRunner) { bind<DbTransactionRunner>() }
    singleOf(::SnapshotAutoBackup) { bind<AutoBackup>() }
    singleOf(::AndroidWaveNotifications) { bind<WaveNotifications>() }
    singleOf(::KeyVault)
    singleOf(::GeminiService) { bind<AssistantAi>() }
    singleOf(::CoreIdentityEngine)
    singleOf(::AppUpdater)
    singleOf(::AndroidDeviceSecurity) { bind<DeviceSecurity>() }
    singleOf(::SnapshotStore)
    singleOf(::OnboardingCommitter)
    singleOf(::WaveBookingService)

    // Use cases
    factoryOf(::CreateSnapshotUseCase)
    factoryOf(::RestoreSnapshotUseCase)
    factoryOf(::DeleteCategoryUseCase)
    factoryOf(::MergeCategoriesUseCase)
    factoryOf(::SuggestCategoryForMerchantUseCase)
    factoryOf(::ResolveDefaultCategoryIdUseCase)
    factoryOf(::SuggestDebtReimbursementUseCase)
    factoryOf(::ComputeDebtMetricsUseCase)
    factoryOf(::PredictSalaryUseCase)
    factoryOf(::ComputeForecastUseCase)
    factoryOf(::ComputeSpendingCapacityUseCase)
    factoryOf(::ComputeHealthScoreUseCase)
    factoryOf(::GenerateInsightsUseCase)
    factoryOf(::ProcessRecurringRulesUseCase)
    factoryOf(::DetectDuplicatesUseCase)
    factoryOf(::SanitizeMerchantUseCase)
    factoryOf(::DebtPaymentSupport)
    factory { ImportJsonUseCase(get(), get(), get<PreferenceManager>(), get()) }

    // View models
    viewModelOf(::RootViewModel)
    viewModelOf(::UpdateViewModel)
    viewModelOf(::AssistantViewModel)
    viewModelOf(::BilanViewModel)
    viewModelOf(::BudgetHistoryViewModel)
    viewModelOf(::BudgetViewModel)
    viewModelOf(::CapacityViewModel)
    viewModelOf(::CategoriesViewModel)
    viewModelOf(::DebtDetailViewModel)
    viewModelOf(::DebtsViewModel)
    viewModelOf(::GoalDetailViewModel)
    viewModelOf(::GoalsViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::OnboardingViewModel)
    viewModelOf(::PlansViewModel)
    viewModelOf(::RecurringRulesViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::TransactionDetailViewModel)
    viewModelOf(::TransactionsViewModel)
    viewModelOf(::WaveInboxViewModel)

    // Workers
    workerOf(::AnalyticsRefreshWorker)
    workerOf(::BehavioralReminderWorker)
    workerOf(::DatabaseMaintenanceWorker)
    workerOf(::RecurringDiscoveryWorker)
    workerOf(::RecurringRulesWorker)
    workerOf(::SpendingVelocityWorker)
}
