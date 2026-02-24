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
import kotlin.math.abs
import kotlin.math.roundToInt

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
                if (occurrences.size < 4) return@forEach
                
                val sorted = occurrences.sorted()
                val spanDays = ((sorted.last() - sorted.first()) / DAY_MS).toInt()
                
                val intervalsInDays = sorted.zipWithNext { a, b ->
                    ((b - a) / DAY_MS).toInt()
                }.filter { it > 0 }
                if (intervalsInDays.size < 3) return@forEach

                val median = intervalsInDays.sorted()[intervalsInDays.size / 2]
                if (spanDays < (median * 1.8).toInt()) return@forEach

                val baseScore = when {
                    median in 26..34 -> 90 
                    median in 13..15 -> 82 
                    median in 6..8 -> 85 
                    median in 1..2 -> 65 
                    else -> 0
                }
                if (baseScore == 0) return@forEach

                val avgDeviation = intervalsInDays
                    .map { abs(it - median).toDouble() }
                    .average()
                
                val consistencyPenalty = (avgDeviation * 4.0).roundToInt()
                val volumeBonus = (occurrences.size - 4) * 2
                val confidence = (baseScore - consistencyPenalty + volumeBonus).coerceIn(0, 100)

                if (confidence >= 70) {
                    candidateCount++
                }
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
