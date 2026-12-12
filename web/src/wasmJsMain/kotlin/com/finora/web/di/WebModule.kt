package com.finora.web.di

import com.finora.app.core.security.DeviceSecurity
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.data.local.datastore.PreferenceStore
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
import com.finora.app.domain.usecase.category.DeleteCategoryUseCase
import com.finora.app.domain.usecase.category.MergeCategoriesUseCase
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.category.SuggestCategoryForMerchantUseCase
import com.finora.app.domain.usecase.debt.ComputeDebtMetricsUseCase
import com.finora.app.domain.usecase.debt.SuggestDebtReimbursementUseCase
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.forecast.PredictSalaryUseCase
import com.finora.app.domain.usecase.health.ComputeHealthScoreUseCase
import com.finora.app.domain.usecase.health.ComputeSpendingCapacityUseCase
import com.finora.app.domain.usecase.imports.ImportJsonUseCase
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
import com.finora.app.features.transactions.TransactionDetailViewModel
import com.finora.app.features.transactions.TransactionsViewModel
import com.finora.app.features.wave.WaveBookingService
import com.finora.app.features.wave.WaveInboxViewModel
import com.finora.app.ui.RootViewModel
import com.finora.app.core.platform.AssistantAi
import com.finora.app.core.platform.AutoBackup
import com.finora.app.core.platform.DbTransactionRunner
import com.finora.app.core.platform.WaveNotifications
import com.finora.web.data.*
import com.finora.app.core.ai.CoreIdentityEngine
import com.finora.web.platform.*
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The web app's object graph: same use cases and screens as Android, browser storage below. */
val webModule = module {
    singleOf(::WebDatabase) { bind<DbTransactionRunner>() }
    singleOf(::WebTransactionRepository) { bind<TransactionRepository>() }
    singleOf(::WebBudgetRepository) { bind<BudgetRepository>() }
    singleOf(::WebGoalRepository) { bind<GoalRepository>() }
    singleOf(::WebRecurringRuleRepository) { bind<RecurringRuleRepository>() }
    singleOf(::WebCategoryRepository) { bind<CategoryRepository>() }
    singleOf(::WebMerchantCategoryLearningRepository) { bind<MerchantCategoryLearningRepository>() }
    singleOf(::WebWaveSuggestionRepository) { bind<WaveSuggestionRepository>() }
    singleOf(::WebHealthScoreHistoryRepository) { bind<HealthScoreHistoryRepository>() }
    singleOf(::WebDebtRepository) { bind<DebtRepository>() }
    singleOf(::SimulationRepository)

    single { LocalStoragePreferenceStore() }
    single<PreferenceStore> { get<LocalStoragePreferenceStore>() }
    singleOf(::PreferenceManager)
    single<AutoBackup> { WebAutoBackup }
    single<WaveNotifications> { WebWaveNotifications }
    single<AssistantAi> { WebAssistantAi }
    single<DeviceSecurity> { WebDeviceSecurity }
    singleOf(::CoreIdentityEngine)
    singleOf(::OnboardingCommitter)
    singleOf(::WaveBookingService)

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
    viewModelOf(::RootViewModel)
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
    viewModelOf(::TransactionDetailViewModel)
    viewModelOf(::TransactionsViewModel)
    viewModelOf(::WaveInboxViewModel)
}
