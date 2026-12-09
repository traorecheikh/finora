package com.finora.app.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.insight.GenerateInsightsUseCase
import com.finora.app.domain.usecase.insight.InsightConfig
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

@HiltWorker
class AnalyticsRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager,
    private val generateInsightsUseCase: GenerateInsightsUseCase
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val transactions = transactionRepository.getTransactionsSince(TransactionRepository.historyStartMs())
            val balance = transactionRepository.getCurrentBalance()
            val categories = categoryRepository.getAllCategories().first()
            
            val config = combine(
                preferenceManager.anomalySensitivity,
                preferenceManager.discretionaryCategoryIds,
                preferenceManager.insightAnomalyRulesEnabled,
                preferenceManager.insightLifestyleInflationEnabled,
                preferenceManager.insightGhostSubscriptionEnabled
            ) { sensitivity, discretionary, anomaly, lifestyle, ghost ->
                InsightConfig(
                    anomalySensitivity = sensitivity,
                    discretionaryCategoryIds = discretionary,
                    anomalyRulesEnabled = anomaly,
                    lifestyleInflationEnabled = lifestyle,
                    ghostSubscriptionEnabled = ghost
                )
            }.first()

            val insights = generateInsightsUseCase.invokeSync(
                transactions = transactions,
                currentBalance = balance,
                categoriesById = categories.associateBy { it.id },
                config = config
            )

            preferenceManager.setAnalyticsRefreshSnapshot(insights.size)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "analytics_refresh_daily"
    }
}
