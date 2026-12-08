package com.finora.app.features.wave

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.ui.theme.FinoraSpacing

/**
 * Wave connection sheet. Bulk accept/ignore live in the Wave inbox (confirmation + undo);
 * [onAcceptPending] / [onIgnorePending] are kept for callers but no longer shown here.
 */
@Composable
fun WaveSettingsSheet(
    isConnected: Boolean,
    pendingCount: Int,
    acceptedCount: Int,
    canPostNotifications: Boolean,
    onDismiss: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onRequestPostNotificationsPermission: () -> Unit,
    onAcceptPending: () -> Unit,
    onIgnorePending: () -> Unit,
    onNavigateToInbox: () -> Unit
) {
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Wave") {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
            if (isConnected) {
                FinoraTag("Connecté")
                Text(
                    "$acceptedCount ajoutées · $pendingCount à valider",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (pendingCount > 0) {
                    FinoraButton(onClick = onNavigateToInbox, text = "Voir les opérations")
                }
                if (!canPostNotifications) {
                    FinoraButton(
                        onClick = onRequestPostNotificationsPermission,
                        text = "Activer les alertes",
                        variant = FinoraButtonVariant.Secondary
                    )
                }
                FinoraTextButton(text = "Gérer l'accès", onClick = onOpenSystemSettings)
            } else {
                Text("Finora lit vos notifications Wave, sur votre téléphone uniquement.")
                FinoraButton(onClick = onOpenSystemSettings, text = "Autoriser l'accès")
            }
        }
    }
}

fun isWaveListenerEnabled(context: Context): Boolean {
    val cn = ComponentName(context, WaveListenerService::class.java)
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        ?: return false
    return flat.split(":").any {
        val parsed = ComponentName.unflattenFromString(it)
        parsed != null && parsed == cn
    }
}

fun openNotificationListenerSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
}
