package com.finora.app.data.worker

import com.finora.app.core.ui.frTypo
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finora.app.R
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId

@HiltWorker
class SpendingVelocityWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            if (!preferenceManager.notificationsEnabled.first()) return@runCatching Result.success()

            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val payday = preferenceManager.paydayDay.first().coerceIn(1, 31)

            val budgets = budgetRepository.getAllBudgets().first()
            // Budget periods start at most ~1 month ago: only load that window.
            val windowStartMs = today.minusDays(35).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val transactions = transactionRepository.getTransactionsSince(windowStartMs)
            val categories = categoryRepository.getAllCategories().first().associateBy { it.id }

            val alerts = mutableListOf<String>()

            budgets.forEach { budget ->
                val periodStart = when (budget.period) {
                    BudgetPeriod.WEEKLY -> today.minusDays(today.dayOfWeek.value.toLong() - 1)
                    BudgetPeriod.MONTHLY -> {
                        val paydayDate = if (payday <= today.lengthOfMonth()) today.withDayOfMonth(payday)
                        else today.withDayOfMonth(today.lengthOfMonth())
                        if (today.isBefore(paydayDate)) paydayDate.minusMonths(1) else paydayDate
                    }
                }
                val periodStartMs = periodStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val dayInPeriod = java.time.temporal.ChronoUnit.DAYS.between(periodStart, today).toInt() + 1
                val periodLength = when (budget.period) {
                    BudgetPeriod.WEEKLY -> 7
                    BudgetPeriod.MONTHLY -> today.lengthOfMonth()
                }
                val midpoint = periodLength / 2

                if (dayInPeriod > midpoint) return@forEach
                if (budget.limitAmount <= 0L) return@forEach

                val spent = transactions
                    .filter { it.type == TransactionType.EXPENSE && it.occurredAt >= periodStartMs }
                    .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                    .sumOf { it.amountPositive }

                val ratio = spent.toDouble() / budget.limitAmount.toDouble()
                if (ratio >= 0.5) {
                    val label = if (budget.scope == BudgetScope.GLOBAL) "Budget global"
                    else categories[budget.categoryId]?.name ?: "Budget"
                    val when_ = if (budget.period == BudgetPeriod.WEEKLY) "avant la mi-semaine" else "avant la mi-mois"
                    alerts.add("$label : ${(ratio * 100).toInt()} % déjà dépensé $when_.".frTypo())
                }
            }

            if (alerts.isNotEmpty()) {
                ensureChannel()
                val text = alerts.joinToString("\n")
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(if (alerts.size == 1) "Un budget part vite" else "${alerts.size} budgets partent vite")
                    // Tapping opens the budgets, not nothing.
                    .setContentIntent(
                        android.app.PendingIntent.getActivity(
                            applicationContext, NOTIFICATION_ID,
                            android.content.Intent(applicationContext, com.finora.app.MainActivity::class.java)
                                .putExtra(com.finora.app.MainActivity.EXTRA_DEEPLINK, "budgets")
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP),
                            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                        )
                    )
                    .setContentText(alerts.first())
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
            }
            Result.success()
        }.getOrElse { Result.retry() }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Alertes de budget", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Prévient quand la moitié d'un budget est dépensée avant la moitié de la période." }
        )
    }

    companion object {
        const val WORK_NAME = "spending_velocity_daily"
        private const val CHANNEL_ID = "finora_spending_velocity"
        private const val NOTIFICATION_ID = 4203
    }
}
