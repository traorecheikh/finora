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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import dagger.Lazy

@AndroidEntryPoint
class WaveListenerService : NotificationListenerService() {

    @Inject lateinit var waveSuggestionRepository: Lazy<WaveSuggestionRepository>

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Wave listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "Wave listener disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!isWavePackage(sbn.packageName)) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()

        val body = bigText.ifBlank { text }
        val combined = listOf(title, body)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val candidates = listOf(combined, body, text, title)
            .map { compact(it) }
            .filter { it.isNotBlank() }
            .distinct()

        if (candidates.isEmpty()) {
            Log.d(TAG, "Skipped blank Wave content")
            return
        }

        var draft: WaveDraftTransaction? = null
        for (candidate in candidates) {
            draft = WaveParser.parse(candidate)
            if (draft != null) break
        }

        if (draft == null) {
            // Never log notification content: it holds amounts, names and phone numbers.
            Log.d(TAG, "Wave parser miss (len=${combined.length})")
            return
        }
        val parsedDraft = draft
        if (parsedDraft.isOwnAccountMove) {
            // Cash in/out and moves to the user's own wallet are neither income nor spending.
            Log.i(TAG, "Skipped own-account Wave movement kind=${parsedDraft.kind}")
            return
        }
        Log.d(TAG, "Wave parser hit kind=${parsedDraft.kind}")

        CoroutineScope(Dispatchers.IO).launch {
            val repository = waveSuggestionRepository.get()
            // Check-then-insert under one lock so two copies of the same notification
            // (posted/updated within milliseconds) cannot both pass the duplicate check.
            val suggestionId = dedupMutex.withLock {
                val detectedAt = System.currentTimeMillis()
                val minDetectedAt = detectedAt - DUPLICATE_WINDOW_MS
                if (repository.existsRecentDuplicate(parsedDraft.rawText, minDetectedAt)) {
                    Log.i(TAG, "Skipped duplicate Wave suggestion")
                    return@withLock null
                }
                repository.insert(
                    WaveSuggestion(
                        amount = parsedDraft.amount,
                        type = parsedDraft.type,
                        counterparty = parsedDraft.counterparty,
                        fee = parsedDraft.fee,
                        waveBalance = parsedDraft.waveBalance,
                        rawText = parsedDraft.rawText,
                        detectedAt = detectedAt
                    )
                )
            } ?: return@launch
            Log.i(TAG, "Stored Wave suggestion id=$suggestionId")
            postFinoraNotification(suggestionId, parsedDraft)
        }
    }

    /** Exact package names only: a "com.wave.*" prefix check would accept any app using that name. */
    private fun isWavePackage(packageName: String): Boolean = packageName in WAVE_PACKAGES

    private fun compact(raw: String): String {
        // Bounded before any regex work; the parser rejects anything longer than its own limit.
        return raw.take(WaveParser.MAX_INPUT_LENGTH + 1).replace(WHITESPACE, " ").trim()
    }

    private fun postFinoraNotification(suggestionId: Long, draft: WaveDraftTransaction) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(nm)

        // "Payé 5 000 FCFA à Awa" / "Reçu 5 000 FCFA de Awa": a sentence, not a code.
        val who = draft.counterparty.trim()
        val contentText = when {
            draft.type == TransactionType.INCOME && who.isNotEmpty() -> "Reçu ${draft.amount.formatFcfa()} de $who"
            draft.type == TransactionType.INCOME -> "Reçu ${draft.amount.formatFcfa()}"
            who.isNotEmpty() -> "Payé ${draft.amount.formatFcfa()} à $who"
            else -> "Payé ${draft.amount.formatFcfa()}"
        }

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
        // Opens the app directly: Android 12+ blocks starting an activity from a broadcast
        // fired by a notification, so a receiver "trampoline" here would do nothing.
        val editPi = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            putExtra(WaveActionReceiver.EXTRA_SUGGESTION_ID, suggestionId)
            putExtra(WaveActionReceiver.EXTRA_OPEN_EDIT, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }?.let { PendingIntent.getActivity(this, suggestionId.toInt() * 10 + 1, it, flags) }
            ?: PendingIntent.getBroadcast(this, suggestionId.toInt() * 10 + 1, editIntent, flags)
        val ignorePi = PendingIntent.getBroadcast(this, suggestionId.toInt() * 10 + 2, ignoreIntent, flags)

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Opération Wave")
            .setContentText(contentText)
            // Tapping the notification itself opens it for review.
            .setContentIntent(editPi)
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
                    "Opérations Wave",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Propose d'enregistrer chaque paiement Wave détecté."
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val WAVE_PACKAGE = "com.wave.personal"
        /** Wave consumer app and Wave Business app. */
        val WAVE_PACKAGES = setOf(WAVE_PACKAGE, "com.wave.business")
        private val dedupMutex = Mutex()
        private val WHITESPACE = Regex("""\s+""")
        const val CHANNEL_ID = "wave_transactions"
        const val NOTIF_TAG = "wave_suggestion"

        private const val TAG = "WaveListenerService"
        private const val DUPLICATE_WINDOW_MS = 2 * 60 * 1000L
    }
}
