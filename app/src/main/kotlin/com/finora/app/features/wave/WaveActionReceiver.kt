package com.finora.app.features.wave

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class WaveActionReceiver : BroadcastReceiver(), KoinComponent {

    private val waveBookingService: WaveBookingService by inject()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val suggestionId = intent.getLongExtra(EXTRA_SUGGESTION_ID, -1L)
        if (suggestionId == -1L) return

        waveBookingService.cancelNotification(suggestionId)

        val pendingResult = goAsync()

        scope.launch {
            try {
                when (intent.action) {
                    // accept/ignore are atomic "pending -> handled" transitions: a suggestion
                    // already handled in-app (or by a double tap) is never booked twice.
                    ACTION_ADD -> waveBookingService.accept(suggestionId)
                    ACTION_EDIT -> handleEdit(context, suggestionId)
                    ACTION_IGNORE -> waveBookingService.ignore(suggestionId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleEdit(context: Context, suggestionId: Long) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            putExtra(EXTRA_SUGGESTION_ID, suggestionId)
            putExtra(EXTRA_OPEN_EDIT, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (launchIntent != null) {
            context.startActivity(launchIntent)
        }
    }

    companion object {
        const val ACTION_ADD = "com.finora.app.WAVE_ADD"
        const val ACTION_EDIT = "com.finora.app.WAVE_EDIT"
        const val ACTION_IGNORE = "com.finora.app.WAVE_IGNORE"
        const val EXTRA_SUGGESTION_ID = "wave_suggestion_id"
        const val EXTRA_OPEN_EDIT = "wave_open_edit"
    }
}
