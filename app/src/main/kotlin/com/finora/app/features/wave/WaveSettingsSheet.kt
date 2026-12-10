package com.finora.app.features.wave

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.StatusDot
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.tabular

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
        WaveSettingsContent(
            isConnected = isConnected,
            pendingCount = pendingCount,
            acceptedCount = acceptedCount,
            canPostNotifications = canPostNotifications,
            onOpenSystemSettings = onOpenSystemSettings,
            onRequestPostNotificationsPermission = onRequestPostNotificationsPermission,
            onNavigateToInbox = onNavigateToInbox,
        )
    }
}

/** Sheet body: status with a word (never colour alone), two real counts, then actions by weight. */
@Composable
private fun WaveSettingsContent(
    isConnected: Boolean,
    pendingCount: Int,
    acceptedCount: Int,
    canPostNotifications: Boolean,
    onOpenSystemSettings: () -> Unit,
    onRequestPostNotificationsPermission: () -> Unit,
    onNavigateToInbox: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
        if (isConnected) {
            StatusDot("Connecté", FinoraTone.Positive)
            Row(
                Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
            ) {
                WaveCount(acceptedCount, if (acceptedCount > 1) "ajoutées" else "ajoutée", Modifier.weight(1f))
                WaveCount(pendingCount, "à valider", Modifier.weight(1f))
            }
            if (pendingCount > 0) {
                // Says the task and its size, not just "see".
                FinoraButton(onClick = onNavigateToInbox, text = if (pendingCount == 1) "Valider l'opération" else "Valider les $pendingCount opérations")
            }
            if (!canPostNotifications) {
                FinoraButton(
                    onClick = onRequestPostNotificationsPermission,
                    text = "Activer les alertes",
                    variant = FinoraButtonVariant.Secondary
                )
            }
            FinoraTextButton(
                text = "Gérer l'accès",
                onClick = onOpenSystemSettings,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        } else {
            StatusDot("Non connecté", FinoraTone.Neutral)
            Text(
                "Finora lit vos notifications Wave, sur votre téléphone uniquement.",
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant,
            )
            // What happens after the tap, so the system screen is not a surprise.
            Text(
                "Dans l'écran suivant, activez Finora, puis revenez ici.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
            )
            FinoraButton(onClick = onOpenSystemSettings, text = "Autoriser l'accès")
        }
    }
}

/** A count on a subdued tile: big tabular number, word below. Read as one phrase by TalkBack. */
@Composable
private fun WaveCount(value: Int, label: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier
            .background(cs.surfaceVariant, FinoraShapes.card)
            .padding(FinoraSpacing.card)
            .semantics(mergeDescendants = true) {},
    ) {
        Text("$value", style = MaterialTheme.typography.titleLarge.tabular, color = cs.onSurface, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun WaveSettingsContentPreview() = FinoraTheme {
    Column(Modifier.padding(FinoraSpacing.gutter)) {
        WaveSettingsContent(
            isConnected = true, pendingCount = 3, acceptedCount = 12, canPostNotifications = false,
            onOpenSystemSettings = {}, onRequestPostNotificationsPermission = {}, onNavigateToInbox = {},
        )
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
