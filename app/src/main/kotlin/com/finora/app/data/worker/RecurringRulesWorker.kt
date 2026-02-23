package com.finora.app.data.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class RecurringRulesWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val processRecurringRulesUseCase: ProcessRecurringRulesUseCase,
    private val preferenceManager: PreferenceManager
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            processRecurringRulesUseCase()
            preferenceManager.clearRecurringLastFailure()
            Result.success()
        }.getOrElse { error ->
            Log.e(
                "RecurringRulesWorker",
                "Recurring processing failed (attempt=${runAttemptCount + 1})",
                error
            )
            val message = error.message
                ?.take(200)
                ?.ifBlank { null }
                ?: error::class.simpleName
                ?: "unknown recurring processing error"
            preferenceManager.setRecurringLastFailure(message)
            if (runAttemptCount >= 2) Result.failure() else Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "recurring_rules_daily"
    }
}
