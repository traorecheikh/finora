package com.finora.app.data.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.TransactionType
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class RecurringDiscoveryWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val transactionDao: TransactionDao,
    private val preferenceManager: PreferenceManager
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            val now = System.currentTimeMillis()
            val priorWatermark = preferenceManager.recurringDiscoveryScanWatermarkEpochMs.first()
            val fallbackLookback = now - DAYS_400_MS
            val scanFrom = priorWatermark
                ?.let { it - DAYS_120_MS }
                ?.coerceAtLeast(fallbackLookback)
                ?: fallbackLookback

            val grouped = HashMap<RecurringKey, MutableList<Long>>(512)
            var cursorOccurredAt = scanFrom - 1L
            var cursorId = 0L
            var maxSeenOccurredAt = priorWatermark ?: scanFrom

            while (!isStopped) {
                val batch = transactionDao.getRecurringDiscoveryBatch(
                    fromEpochMs = scanFrom,
                    afterOccurredAt = cursorOccurredAt,
                    afterId = cursorId,
                    limit = BATCH_SIZE
                )
                if (batch.isEmpty()) break

                batch.forEach { row ->
                    if (row.occurredAt > maxSeenOccurredAt) {
                        maxSeenOccurredAt = row.occurredAt
                    }
                    val merchant = row.normalizedMerchant?.trim().orEmpty()
                    if (merchant.isEmpty()) return@forEach
                    grouped.getOrPut(RecurringKey(merchant, row.type, row.amountPositive)) { mutableListOf() }
                        .add(row.occurredAt)
                }

                val last = batch.last()
                cursorOccurredAt = last.occurredAt
                cursorId = last.id
            }

            var candidateCount = 0
            grouped.forEach { (_, occurrences) ->
                if (isRecurringCadence(occurrences)) candidateCount++
            }

            val watermark = if (grouped.isEmpty()) now else maxSeenOccurredAt
            preferenceManager.setRecurringDiscoverySnapshot(
                candidateCount = candidateCount,
                runMs = now,
                scanWatermark = watermark
            )
            Result.success()
        }.getOrElse { error ->
            Log.e("RecurringDiscoveryWorker", "Discovery failed (attempt=${runAttemptCount + 1})", error)
            if (runAttemptCount >= 2) Result.failure() else Result.retry()
        }
    }

    companion object {
        /**
         * A real subscription/salary has a weekly, bi-weekly or monthly rhythm. Daily habits
         * (taxi rides, coffee at the same price) repeat amounts but have no such cadence and must
         * not be flagged. Requires >= 3 occurrences and >= 75% of gaps within tolerance of the cadence.
         */
        internal fun isRecurringCadence(occurrences: List<Long>): Boolean {
            if (occurrences.size < 3) return false
            val days = occurrences.map { it / DAY_MS }.distinct().sorted()
            if (days.size < 3) return false
            val gaps = days.zipWithNext { a, b -> (b - a).toInt() }
            val median = gaps.sorted()[gaps.size / 2]
            val (period, tolerance) = when (median) {
                in 6..8 -> 7 to 1
                in 13..15 -> 14 to 2
                in 26..34 -> 30 to 4
                else -> return false
            }
            val consistent = gaps.count { kotlin.math.abs(it - period) <= tolerance }
            return consistent * 4 >= gaps.size * 3
        }

        const val WORK_NAME = "recurring_discovery_daily"
        private const val BATCH_SIZE = 1_000
        private const val DAY_MS = 24L * 60L * 60L * 1000L
        private const val DAYS_120_MS = 120L * DAY_MS
        private const val DAYS_400_MS = 400L * DAY_MS
    }
}

private data class RecurringKey(
    val normalizedMerchant: String,
    val type: TransactionType,
    val amountPositive: Long
)
