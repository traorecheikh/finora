package com.finora.app.features.wave

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.ui.theme.positive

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
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (isConnected) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.positive)
                    Spacer(Modifier.width(8.dp))
                    Text("Connecté", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "$acceptedCount ajoutées · $pendingCount à valider",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (pendingCount > 0) {
                    FinoraButton(onClick = onNavigateToInbox, text = "Voir les opérations")
                }
                if (!canPostNotifications) {
                    OutlinedButton(onClick = onRequestPostNotificationsPermission, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Activer les alertes")
                    }
                }
                TextButton(onClick = onOpenSystemSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Gérer l'accès")
                }
            } else {
                Text("Finora lit vos notifications Wave et vous propose chaque opération.")
                Text(
                    "Tout reste sur votre téléphone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FinoraButton(onClick = onOpenSystemSettings, text = "Activer")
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
