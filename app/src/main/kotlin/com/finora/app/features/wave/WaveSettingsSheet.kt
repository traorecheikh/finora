package com.finora.app.features.wave

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.ui.theme.FinoraBlue

@OptIn(ExperimentalMaterial3Api::class)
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
    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Wave"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isConnected) {
                Surface(
                    color = FinoraBlue.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "CONNECTE",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = FinoraBlue
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "$acceptedCount transaction${if (acceptedCount > 1) "s" else ""} importee${if (acceptedCount > 1) "s" else ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (pendingCount > 0) {
                            Text(
                                "$pendingCount en attente",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Text(
                    "Finora ecoute les notifications Wave et vous propose d'ajouter chaque transaction.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = onOpenSystemSettings,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Gerer l'acces aux notifications")
                }

                if (!canPostNotifications) {
                    FinoraButton(
                        onClick = onRequestPostNotificationsPermission,
                        text = "Activer notifications Finora"
                    )
                }

                if (pendingCount > 0) {
                    FinoraButton(
                        onClick = onNavigateToInbox,
                        text = "Voir les $pendingCount suggestions"
                    )
                    TextButton(
                        onClick = onAcceptPending,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Tout valider")
                    }
                    TextButton(
                        onClick = onIgnorePending,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Tout ignorer", color = MaterialTheme.colorScheme.error)
                    }
                }
            } else {
                Text(
                    "Finora peut detecter automatiquement vos transactions Wave (paiements, transferts, depots, retraits) en lisant les notifications.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Comment ca marche ?",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "1. Activez l'acces aux notifications pour Finora\n" +
                                "2. Wave envoie une notification apres chaque operation\n" +
                                "3. Finora la detecte et vous propose de l'ajouter\n" +
                                "4. Rien n'est sauvegarde sans votre accord",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Securite",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Seules les notifications de Wave (com.wave.personal) sont lues. Le texte est traite localement et jamais envoye a un serveur.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                FinoraButton(
                    onClick = onOpenSystemSettings,
                    text = "Activer Wave"
                )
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
