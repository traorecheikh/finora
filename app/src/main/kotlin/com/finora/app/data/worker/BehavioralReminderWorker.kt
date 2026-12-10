package com.finora.app.data.worker

import com.finora.app.core.ui.frTypo
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.TaskStackBuilder
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finora.app.R
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.MainActivity
import com.finora.app.domain.repository.TransactionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first

@HiltWorker
class BehavioralReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val transactionRepository: TransactionRepository,
    private val preferenceManager: PreferenceManager
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            if (!preferenceManager.notificationsEnabled.first()) {
                return@runCatching Result.success()
            }
            if (!hasNotificationPermission()) {
                return@runCatching Result.success()
            }

            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val weekStart = today.minusDays(today.dayOfWeek.value.toLong() - 1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
            val weeklyCount = transactionRepository.getTransactionsSince(weekStart).size
            val remaining = (WEEKLY_LOG_TARGET - weeklyCount).coerceAtLeast(0)

            val message = when {
                weeklyCount == 0 -> "Nouvelle semaine : notez votre première dépense, ça prend dix secondes."
                remaining == 1 -> "Encore 1 opération à noter cette semaine pour garder le rythme."
                remaining in 2..3 -> "Encore $remaining opérations à noter cette semaine pour garder le rythme."
                remaining > 3 -> "Pensez à noter vos dépenses du jour : vos chiffres restent justes."
                else -> "Belle semaine : vos opérations sont à jour. Continuez demain."
            }.frTypo()

            ensureChannel()
            if (NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) {
                val deepLinkIntent = TaskStackBuilder.create(applicationContext).run {
                    addNextIntentWithParentStack(
                        android.content.Intent(applicationContext, MainActivity::class.java).apply {
                            putExtra("deeplink_destination", "transactions")
                        }
                    )
                    getPendingIntent(REQUEST_CODE, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
                }
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("Finora")
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setContentIntent(deepLinkIntent)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
            }

            preferenceManager.setBehavioralReminderSnapshot(message = message)
            Result.success()
        }.getOrElse { error ->
            Log.e("BehavioralReminderWorker", "Reminder failed (attempt=${runAttemptCount + 1})", error)
            if (runAttemptCount >= 2) Result.failure() else Result.retry()
        }
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Rappels",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Un petit rappel pour noter vos dépenses."
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val WORK_NAME = "behavioral_reminder_daily"
        private const val WEEKLY_LOG_TARGET = 7
        private const val CHANNEL_ID = "finora_behavioral_reminders"
        private const val NOTIFICATION_ID = 4201
        private const val REQUEST_CODE = 4202
    }
}
