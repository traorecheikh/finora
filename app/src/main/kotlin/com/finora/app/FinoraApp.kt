package com.finora.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.BackoffPolicy
import com.finora.app.data.worker.AnalyticsRefreshWorker
import com.finora.app.data.worker.BehavioralReminderWorker
import com.finora.app.data.worker.DatabaseMaintenanceWorker
import com.finora.app.data.worker.RecurringDiscoveryWorker
import com.finora.app.data.worker.RecurringRulesWorker
import com.finora.app.data.worker.SpendingVelocityWorker
import java.util.concurrent.TimeUnit
import com.finora.app.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.factory.KoinWorkerFactory
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.core.context.startKoin

class FinoraApp : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(KoinWorkerFactory()).build()

    override fun onCreate() {
        super.onCreate()
        com.finora.app.core.platform.BuildInfo.isDebug = BuildConfig.DEBUG
        com.finora.app.core.platform.BuildInfo.versionName = BuildConfig.VERSION_NAME
        com.finora.app.core.platform.AndroidWaveListener.isEnabled = { com.finora.app.features.wave.isWaveListenerEnabled(it) }
        com.finora.app.core.platform.AndroidWaveListener.openSettings = { com.finora.app.features.wave.openNotificationListenerSettings(it) }
        startKoin {
            androidContext(this@FinoraApp)
            modules(appModule)
        }
        createWaveNotificationChannel()
        scheduleRecurringRules()
        scheduleRecurringDiscovery()
        scheduleAnalyticsRefresh()
        scheduleBehavioralReminders()
        scheduleSpendingVelocity()
        scheduleDatabaseMaintenance()
    }

    /** Weekly VACUUM/ANALYZE, only while charging and idle so it never competes with the user. */
    private fun scheduleDatabaseMaintenance() {
        val request = PeriodicWorkRequestBuilder<DatabaseMaintenanceWorker>(7, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresCharging(true)
                    .setRequiresDeviceIdle(true)
                    .setRequiresStorageNotLow(true)
                    .build()
            )
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            DatabaseMaintenanceWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun createWaveNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "wave_transactions",
                "Opérations Wave",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Propose d'enregistrer chaque paiement Wave détecté."
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun scheduleRecurringRules() {
        val request = PeriodicWorkRequestBuilder<RecurringRulesWorker>(1, TimeUnit.DAYS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            RecurringRulesWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun scheduleRecurringDiscovery() {
        val request = PeriodicWorkRequestBuilder<RecurringDiscoveryWorker>(1, TimeUnit.DAYS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            RecurringDiscoveryWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun scheduleAnalyticsRefresh() {
        val request = PeriodicWorkRequestBuilder<AnalyticsRefreshWorker>(1, TimeUnit.DAYS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            AnalyticsRefreshWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun scheduleBehavioralReminders() {
        val request = PeriodicWorkRequestBuilder<BehavioralReminderWorker>(1, TimeUnit.DAYS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            BehavioralReminderWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun scheduleSpendingVelocity() {
        val request = PeriodicWorkRequestBuilder<SpendingVelocityWorker>(1, TimeUnit.DAYS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            SpendingVelocityWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
