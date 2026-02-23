package com.finora.app.data.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.insight.GenerateInsightsUseCase
import com.finora.app.domain.usecase.insight.InsightConfig
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@HiltWorker
class AnalyticsRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val generateInsightsUseCase: GenerateInsightsUseCase,
    private val computeForecastUseCase: ComputeForecastUseCase,
    private val preferenceManager: PreferenceManager
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            withContext(Dispatchers.Default) {
                val transactions = transactionRepository.getAllTransactions().first()
                val categories = categoryRepository.getAllCategories().first()
                val recurringRules = recurringRuleRepository.getAllRecurringRules().first()
                val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
                val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
                val balance = income - expense

                // Warm-up heavy computations off the UI thread.
                computeForecastUseCase(
                    currentBalance = balance,
                    recentTransactions = transactions,
                    recurringRules = recurringRules
                )
                val insights = generateInsightsUseCase.invokeSync(
                    transactions,
                    categories.associateBy { it.id },
                    InsightConfig(
                        anomalySensitivity = preferenceManager.anomalySensitivity.first(),
                        discretionaryCategoryIds = preferenceManager.discretionaryCategoryIds.first(),
                        anomalyRulesEnabled = preferenceManager.insightAnomalyRulesEnabled.first(),
                        lifestyleInflationEnabled = preferenceManager.insightLifestyleInflationEnabled.first(),
                        ghostSubscriptionEnabled = preferenceManager.insightGhostSubscriptionEnabled.first()
                    )
                )
                preferenceManager.setAnalyticsRefreshSnapshot(insightCount = insights.size)
            }
            Result.success()
        }.getOrElse { error ->
            Log.e("AnalyticsRefreshWorker", "Analytics refresh failed (attempt=${runAttemptCount + 1})", error)
            if (runAttemptCount >= 2) Result.failure() else Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "analytics_refresh_daily"
    }
}
