package com.finora.app.platform

import android.app.NotificationManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.room.withTransaction
import com.finora.app.core.platform.AutoBackup
import com.finora.app.core.platform.DbTransactionRunner
import com.finora.app.core.platform.PlatformUi
import com.finora.app.core.platform.SettingsNavigation
import com.finora.app.core.platform.WaveNotifications
import com.finora.app.core.update.UpdatePrompt
import com.finora.app.core.update.UpdateViewModel
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.domain.usecase.backup.CreateSnapshotUseCase
import com.finora.app.features.settings.SettingsScreen
import com.finora.app.features.wave.WaveListenerService
import org.koin.compose.viewmodel.koinViewModel

class RoomTransactionRunner(private val database: FinoraDatabase) : DbTransactionRunner {
    override suspend fun <R> inTransaction(block: suspend () -> R): R = database.withTransaction { block() }
}

class SnapshotAutoBackup(private val createSnapshot: CreateSnapshotUseCase) : AutoBackup {
    override suspend fun createSnapshot(): Result<Unit> = createSnapshot.invoke().map { }
}

class AndroidWaveNotifications(private val context: Context) : WaveNotifications {
    override fun cancel(suggestionId: Long) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(WaveListenerService.NOTIF_TAG, suggestionId.toInt())
    }
}

/** Android screens behind the shared navigation: APK updates and the full Settings screen. */
object AndroidPlatformUi : PlatformUi {
    @Composable
    override fun UpdatePrompt() {
        // Checks GitHub Releases on launch (every 6 h at most) and offers the update.
        UpdatePrompt(koinViewModel<UpdateViewModel>(), autoCheck = true)
    }

    @Composable
    override fun SettingsScreen(navigation: SettingsNavigation) {
        SettingsScreen(
            onNavigateBack = navigation.onNavigateBack,
            onNavigateToBudgets = navigation.onNavigateToBudgets,
            onNavigateToRecurringRules = navigation.onNavigateToRecurringRules,
            onNavigateToCategories = navigation.onNavigateToCategories,
            onNavigateToWaveInbox = navigation.onNavigateToWaveInbox,
        )
    }
}
