package com.finora.app.features.wave

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.finora.app.R
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.core.util.formatFcfa
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class WaveListenerService : NotificationListenerService() {

    @Inject lateinit var waveSuggestionRepository: WaveSuggestionRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName != WAVE_PACKAGE) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()

        val content = bigText.ifBlank { text }.ifBlank { title }
        if (content.isBlank()) return

        val draft = WaveParser.parse(content) ?: return

        serviceScope.launch {
            val suggestion = WaveSuggestion(
                amount = draft.amount,
                type = draft.type,
                counterparty = draft.counterparty,
                fee = draft.fee,
                waveBalance = draft.waveBalance,
                rawText = draft.rawText,
                detectedAt = System.currentTimeMillis()
            )
            val suggestionId = waveSuggestionRepository.insert(suggestion)
            postFinoraNotification(suggestionId, draft)
        }
    }

    private fun postFinoraNotification(suggestionId: Long, draft: WaveDraftTransaction) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(nm)

        val typeLabel = if (draft.type == TransactionType.INCOME) "Reçu" else "Payé"
        val contentText = "$typeLabel ${draft.amount.formatFcfa()} (${draft.counterparty})"

        val addIntent = Intent(this, WaveActionReceiver::class.java).apply {
            action = WaveActionReceiver.ACTION_ADD
            putExtra(WaveActionReceiver.EXTRA_SUGGESTION_ID, suggestionId)
        }
        val editIntent = Intent(this, WaveActionReceiver::class.java).apply {
            action = WaveActionReceiver.ACTION_EDIT
            putExtra(WaveActionReceiver.EXTRA_SUGGESTION_ID, suggestionId)
        }
        val ignoreIntent = Intent(this, WaveActionReceiver::class.java).apply {
            action = WaveActionReceiver.ACTION_IGNORE
            putExtra(WaveActionReceiver.EXTRA_SUGGESTION_ID, suggestionId)
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val addPi = PendingIntent.getBroadcast(this, suggestionId.toInt() * 10, addIntent, flags)
        val editPi = PendingIntent.getBroadcast(this, suggestionId.toInt() * 10 + 1, editIntent, flags)
        val ignorePi = PendingIntent.getBroadcast(this, suggestionId.toInt() * 10 + 2, ignoreIntent, flags)

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Transaction Wave")
            .setContentText(contentText)
            .setAutoCancel(true)
            .addAction(0, "Ajouter", addPi)
            .addAction(0, "Modifier", editPi)
            .addAction(0, "Ignorer", ignorePi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        nm.notify(NOTIF_TAG, suggestionId.toInt(), notification)
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Transactions Wave",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifications pour les transactions Wave"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        const val WAVE_PACKAGE = "com.wave.personal"
        const val CHANNEL_ID = "wave_transactions"
        const val NOTIF_TAG = "wave_suggestion"

        private const val TAG = "WaveListenerService"
    }
}
