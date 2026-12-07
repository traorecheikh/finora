package com.finora.app.data.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finora.app.data.local.FinoraDatabase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class DatabaseMaintenanceWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val database: FinoraDatabase
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        return@withContext runCatching {
            Log.d("DatabaseMaintenance", "Starting weekly maintenance (VACUUM/ANALYZE)...")
            database.runMaintenance()
            Log.d("DatabaseMaintenance", "Maintenance completed successfully.")
            Result.success()
        }.getOrElse { error ->
            Log.e("DatabaseMaintenance", "Maintenance failed", error)
            // Periodic work: just try again next week instead of retry-looping a heavy VACUUM.
            Result.failure()
        }
    }

    companion object {
        const val WORK_NAME = "database_maintenance_weekly"
    }
}
