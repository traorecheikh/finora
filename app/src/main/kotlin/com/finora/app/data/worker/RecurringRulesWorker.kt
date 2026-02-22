package com.finora.app.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class RecurringRulesWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val processRecurringRulesUseCase: ProcessRecurringRulesUseCase
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result = runCatching {
        processRecurringRulesUseCase()
    }.fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })

    companion object {
        const val WORK_NAME = "recurring_rules_daily"
    }
}
