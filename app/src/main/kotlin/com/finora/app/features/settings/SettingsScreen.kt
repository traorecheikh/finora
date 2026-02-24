package com.finora.app.features.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.domain.model.AnomalySensitivity
import com.finora.app.domain.model.Category
import com.finora.app.features.wave.WaveSettingsSheet
import com.finora.app.features.wave.isWaveListenerEnabled
import com.finora.app.features.wave.openNotificationListenerSettings
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToRecurringRules: () -> Unit = {},
    onNavigateToCategories: () -> Unit = {},
    onNavigateToWaveInbox: () -> Unit = {}
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Notifications Finora activees."
                else "Permission notifications refusee. Activez-la dans Parametres."
            )
        }
    }
    val canPostNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val requestPostNotificationsPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val isDarkMode by viewModel.isDarkMode.collectAsState()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val appLanguage by viewModel.appLanguage.collectAsState()
    val appLockEnabled by viewModel.appLockEnabled.collectAsState()
    val appLockTimeoutMinutes by viewModel.appLockTimeoutMinutes.collectAsState()
    val anomalySensitivity by viewModel.anomalySensitivity.collectAsState()
    val discretionaryCategoryIds by viewModel.discretionaryCategoryIds.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val insightAnomalyRulesEnabled by viewModel.insightAnomalyRulesEnabled.collectAsState()
    val insightLifestyleInflationEnabled by viewModel.insightLifestyleInflationEnabled.collectAsState()
    val insightGhostSubscriptionEnabled by viewModel.insightGhostSubscriptionEnabled.collectAsState()
    val transactionCount by viewModel.transactionCount.collectAsState()
    val recurringLastFailureMessage by viewModel.recurringLastFailureMessage.collectAsState()
    val recurringLastFailureEpochMs by viewModel.recurringLastFailureEpochMs.collectAsState()
    val lastJsonImportSummary by viewModel.lastJsonImportSummary.collectAsState()
    val analyticsRefreshLastRunEpochMs by viewModel.analyticsRefreshLastRunEpochMs.collectAsState()
    val reminderLastRunEpochMs by viewModel.reminderLastRunEpochMs.collectAsState()
    val userName by viewModel.userName.collectAsState()
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var showAnomalySheet by remember { mutableStateOf(false) }
    var showDiscretionarySheet by remember { mutableStateOf(false) }
    var showExportConfirmSheet by remember { mutableStateOf(false) }
    var exportInProgress by remember { mutableStateOf(false) }
    var showWaveSheet by remember { mutableStateOf(false) }
    val wavePendingCount by viewModel.wavePendingCount.collectAsState()
    val waveAcceptedCount by viewModel.waveAcceptedCount.collectAsState()
    val waveConnected = isWaveListenerEnabled(context)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            contentPadding = PaddingValues(top = 24.dp, bottom = 100.dp)
        ) {
            // Profile Header
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(FinoraBlue, FinoraGreen)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = "Profil",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(20.dp))
                    Column {
                        Text(
                            text = userName ?: "Utilisateur",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Finora Personnel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FinoraGreen
                        )
                    }
                }
            }

            item {
                SettingsGroup(title = "Finance") {
                    SettingsTile(
                        icon = Icons.Rounded.AccountBalance,
                        title = "Budgets",
                        subtitle = "Limites de dépenses",
                        iconColor = FinoraBlue,
                        onClick = onNavigateToBudgets
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Repeat,
                        title = "Récurrents",
                        subtitle = "Transactions auto",
                        iconColor = FinoraOrange,
                        onClick = onNavigateToRecurringRules
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Category,
                        title = "Catégories",
                        subtitle = "Gestion personnalisée",
                        iconColor = FinoraGreen,
                        onClick = onNavigateToCategories
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Sensors,
                        title = "Wave",
                        subtitle = if (waveConnected) {
                            buildString {
                                append("Actif")
                                if (wavePendingCount > 0) append(" — $wavePendingCount en attente")
                            }
                        } else {
                            "Connecter pour auto-détecter"
                        },
                        iconColor = Color(0xFF1DC3E0),
                        onClick = {
                            showWaveSheet = true
                            requestPostNotificationsPermission()
                        }
                    )
                }
            }

            item {
                SettingsGroup(title = "Données et application") {
                    SettingsTile(
                        icon = Icons.Rounded.Upload,
                        title = "Exporter CSV",
                        subtitle = if (transactionCount == 0) {
                            "Aucune transaction à exporter"
                        } else {
                            "$transactionCount transaction${if (transactionCount > 1) "s" else ""} prête${if (transactionCount > 1) "s" else ""}"
                        },
                        iconColor = MaterialTheme.colorScheme.primary,
                        enabled = transactionCount > 0,
                        onClick = { showExportConfirmSheet = true }
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Notifications,
                        title = "Notifications",
                        subtitle = if (notificationsEnabled) "Rappels activés" else "Rappels désactivés",
                        iconColor = FinoraOrange,
                        onClick = { viewModel.setNotificationsEnabled(!notificationsEnabled) },
                        trailing = {
                            Switch(
                                checked = notificationsEnabled,
                                onCheckedChange = { enabled -> viewModel.setNotificationsEnabled(enabled) }
                            )
                        }
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Language,
                        title = "Langue",
                        subtitle = if (appLanguage == "fr") "Français (FR)" else "Anglais (EN)",
                        iconColor = MaterialTheme.colorScheme.secondary,
                        onClick = { showLanguageSheet = true }
                    )
                    SettingsTile(
                        icon = Icons.Rounded.DarkMode,
                        title = "Apparence",
                        subtitle = if (isDarkMode) "Thème sombre activé" else "Thème clair",
                        iconColor = Color.DarkGray,
                        onClick = { showAppearanceSheet = true }
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Lock,
                        title = "Verrouillage",
                        subtitle = if (appLockEnabled) "Actif • ${appLockTimeoutMinutes} min" else "Désactivé",
                        iconColor = MaterialTheme.colorScheme.tertiary,
                        onClick = { showSecuritySheet = true },
                        trailing = {
                            Switch(
                                checked = appLockEnabled,
                                onCheckedChange = { enabled -> viewModel.setAppLockEnabled(enabled) }
                            )
                        }
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Analytics,
                        title = "Sensibilité anomalies",
                        subtitle = if (insightAnomalyRulesEnabled) anomalySensitivity.display else "Désactivé",
                        iconColor = FinoraBlue,
                        onClick = { if (insightAnomalyRulesEnabled) showAnomalySheet = true },
                        trailing = {
                            Switch(
                                checked = insightAnomalyRulesEnabled,
                                onCheckedChange = { enabled -> viewModel.setInsightAnomalyRulesEnabled(enabled) }
                            )
                        }
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Category,
                        title = "Profil discrétionnaire",
                        subtitle = discretionaryCategoryIds?.let {
                            "${it.size} catégorie(s) personnalisée(s)"
                        } ?: "Automatique (recommandé)",
                        iconColor = FinoraGreen,
                        enabled = insightLifestyleInflationEnabled,
                        onClick = { showDiscretionarySheet = true }
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Analytics,
                        title = "Inflation style de vie",
                        subtitle = if (insightLifestyleInflationEnabled) "Active" else "Désactivée",
                        iconColor = FinoraOrange,
                        onClick = { viewModel.setInsightLifestyleInflationEnabled(!insightLifestyleInflationEnabled) },
                        trailing = {
                            Switch(
                                checked = insightLifestyleInflationEnabled,
                                onCheckedChange = { enabled -> viewModel.setInsightLifestyleInflationEnabled(enabled) }
                            )
                        }
                    )
                    SettingsTile(
                        icon = Icons.Rounded.Analytics,
                        title = "Détection abonnements fantômes",
                        subtitle = if (insightGhostSubscriptionEnabled) "Active" else "Désactivée",
                        iconColor = FinoraBlue,
                        onClick = { viewModel.setInsightGhostSubscriptionEnabled(!insightGhostSubscriptionEnabled) },
                        trailing = {
                            Switch(
                                checked = insightGhostSubscriptionEnabled,
                                onCheckedChange = { enabled -> viewModel.setInsightGhostSubscriptionEnabled(enabled) }
                            )
                        }
                    )

                    recurringLastFailureMessage?.let { message ->
                        SettingsNoticeCard(
                            title = "Échec du traitement récurrent",
                            body = buildString {
                                append("Dernière erreur: ")
                                append(message)
                                recurringLastFailureEpochMs?.let { ts ->
                                    append(" (")
                                    append(formatSettingsTimestamp(ts))
                                    append(")")
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }

                    lastJsonImportSummary?.let { summary ->
                        if (summary.importedCount > 0 || summary.skippedInvalidDateCount > 0 || summary.skippedInvalidTypeCount > 0) {
                            SettingsNoticeCard(
                                title = "Dernier import JSON",
                                body = "${summary.importedCount} importée(s), ${summary.skippedInvalidDateCount} date(s) invalide(s), ${summary.skippedInvalidTypeCount} type(s) invalide(s) (${formatSettingsTimestamp(summary.runEpochMs)})",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            item {
                SettingsGroup(title = "IA & Transparence") {
                    SettingsNoticeCard(
                        title = "Catégorisation adaptative",
                        body = "Apprend localement vos corrections marchand→catégorie. Limite: faible confiance => demande explicite.",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    SettingsNoticeCard(
                        title = "Anomalies comportementales",
                        body = "Détecte dépenses week-end/nuit. Module: ${if (insightAnomalyRulesEnabled) "actif (${anomalySensitivity.display})" else "désactivé"}.",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    SettingsNoticeCard(
                        title = "Modules IA actifs",
                        body = "Inflation style de vie: ${if (insightLifestyleInflationEnabled) "oui" else "non"} • Ghost subscriptions: ${if (insightGhostSubscriptionEnabled) "oui" else "non"}.",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SettingsNoticeCard(
                        title = "Règle de confiance",
                        body = ">=85%: pré-remplissage, 60-84%: confirmation, <60%: pas de supposition.",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    SettingsNoticeCard(
                        title = "Fraîcheur IA",
                        body = buildString {
                            append("Analyses: ")
                            append(
                                analyticsRefreshLastRunEpochMs?.let { formatSettingsTimestamp(it) } ?: "jamais"
                            )
                            append(" • Rappels: ")
                            append(
                                reminderLastRunEpochMs?.let { formatSettingsTimestamp(it) } ?: "jamais"
                            )
                        },
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showAppearanceSheet) {
        AppearanceSheet(
            isDarkMode = isDarkMode,
            onSelectDarkMode = { enabled -> viewModel.setDarkMode(enabled) },
            onDismiss = { showAppearanceSheet = false }
        )
    }

    if (showLanguageSheet) {
        LanguageSheet(
            selectedLanguage = appLanguage,
            onSelect = { code -> viewModel.setAppLanguage(code) },
            onDismiss = { showLanguageSheet = false }
        )
    }

    if (showSecuritySheet) {
        SecuritySheet(
            enabled = appLockEnabled,
            timeoutMinutes = appLockTimeoutMinutes,
            onSelectTimeout = { minutes -> viewModel.setAppLockTimeoutMinutes(minutes) },
            onDismiss = { showSecuritySheet = false }
        )
    }

    if (showAnomalySheet) {
        AnomalySensitivitySheet(
            selected = anomalySensitivity,
            onSelect = { level -> viewModel.setAnomalySensitivity(level) },
            onDismiss = { showAnomalySheet = false }
        )
    }

    if (showDiscretionarySheet) {
        DiscretionaryProfileSheet(
            categories = categories,
            selectedIds = discretionaryCategoryIds,
            onUseAutomatic = { viewModel.setDiscretionaryCategoryProfile(null) },
            onSaveCustom = { ids -> viewModel.setDiscretionaryCategoryProfile(ids) },
            onDismiss = { showDiscretionarySheet = false }
        )
    }

    if (showWaveSheet) {
        WaveSettingsSheet(
            isConnected = waveConnected,
            pendingCount = wavePendingCount,
            acceptedCount = waveAcceptedCount,
            canPostNotifications = canPostNotifications,
            onDismiss = { showWaveSheet = false },
            onOpenSystemSettings = {
                openNotificationListenerSettings(context)
                showWaveSheet = false
            },
            onRequestPostNotificationsPermission = {
                requestPostNotificationsPermission()
            },
            onAcceptPending = {
                scope.launch {
                    val added = viewModel.acceptAllPendingWaveSuggestions()
                    if (added > 0) {
                        snackbarHostState.showSnackbar("$added suggestion${if (added > 1) "s" else ""} validee${if (added > 1) "s" else ""}.")
                    } else {
                        snackbarHostState.showSnackbar("Aucune suggestion en attente.")
                    }
                }
            },
            onIgnorePending = {
                scope.launch {
                    val ignored = viewModel.ignoreAllPendingWaveSuggestions()
                    if (ignored > 0) {
                        snackbarHostState.showSnackbar("$ignored suggestion${if (ignored > 1) "s" else ""} ignoree${if (ignored > 1) "s" else ""}.")
                    } else {
                        snackbarHostState.showSnackbar("Aucune suggestion en attente.")
                    }
                }
            },
            onNavigateToInbox = {
                showWaveSheet = false
                onNavigateToWaveInbox()
            }
        )
    }

    if (showExportConfirmSheet) {
        FinoraBottomSheet(
            onDismissRequest = { if (!exportInProgress) showExportConfirmSheet = false },
            title = "Exporter les données"
        ) {
            Text(
                "Exporter $transactionCount transaction${if (transactionCount > 1) "s" else ""} en fichier CSV ?",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            FinoraButton(
                onClick = {
                    scope.launch {
                        exportInProgress = true
                        val result = viewModel.exportCsvFile(context)
                        exportInProgress = false
                        showExportConfirmSheet = false

                        result.onSuccess { export ->
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                                    type = "text/csv"
                                                                    putExtra(Intent.EXTRA_STREAM, export.uri)
                                                                    putExtra(Intent.EXTRA_SUBJECT, "Finora - Export des transactions")
                                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                                }
                                                                runCatching {
                                                                    context.startActivity(
                                                                        Intent.createChooser(shareIntent, "Partager via...")
                                                                    )                            }.onFailure {
                                snackbarHostState.showSnackbar("Impossible d'ouvrir le partage CSV.")
                            }
                        }.onFailure { error ->
                            snackbarHostState.showSnackbar(
                                error.message ?: "Échec de l'export CSV."
                            )
                        }
                    }
                },
                text = if (exportInProgress) "Export en cours..." else "Exporter"
            )
        }
    }
}

@Composable
fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp)
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
fun SettingsTile(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconColor: Color,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null && enabled) Modifier.clickable(onClick = onClick)
                else Modifier
            )
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconColor.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconColor,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Ouvrir $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSheet(
    isDarkMode: Boolean,
    onSelectDarkMode: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Apparence"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectDarkMode(false) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = !isDarkMode, onClick = { onSelectDarkMode(false) })
                Text("Thème clair")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectDarkMode(true) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = isDarkMode, onClick = { onSelectDarkMode(true) })
                Text("Thème sombre")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSheet(
    selectedLanguage: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Langue"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect("fr") }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selectedLanguage == "fr", onClick = { onSelect("fr") })
                Text("Français (FR)")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect("en") }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selectedLanguage == "en", onClick = { onSelect("en") })
                Text("Anglais (EN)")
            }
            Text(
                "Le choix est enregistré. La traduction complète sera progressivement étendue aux écrans.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecuritySheet(
    enabled: Boolean,
    timeoutMinutes: Int,
    onSelectTimeout: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(1, 5, 15, 30)
    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Verrouillage de session"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Finora verrouille l'accès après la durée choisie d'inactivité. Le déverrouillage utilise la sécurité de l'appareil (biométrie ou code).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (enabled) {
                Text(
                    "Délai avant verrouillage automatique",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )
                options.forEach { minutes ->
                    val selected = timeoutMinutes == minutes
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTimeout(minutes) }
                            .padding(vertical = 12.dp)
                            .semantics {
                                contentDescription =
                                    "$minutes minute${if (minutes > 1) "s" else ""}, ${if (selected) "sélectionné" else "non sélectionné"}"
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelectTimeout(minutes) }
                        )
                        Text("$minutes minute${if (minutes > 1) "s" else ""}")
                    }
                }
            } else {
                Text(
                    "Activez le verrouillage depuis la ligne \"Verrouillage\" pour définir un délai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnomalySensitivitySheet(
    selected: AnomalySensitivity,
    onSelect: (AnomalySensitivity) -> Unit,
    onDismiss: () -> Unit
) {
    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Sensibilité des anomalies"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Réglez la tolérance des alertes impulsives et nocturnes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AnomalySensitivity.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(option) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected == option,
                        onClick = { onSelect(option) }
                    )
                    Column {
                        Text(option.display, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            when (option) {
                                AnomalySensitivity.RELAXED -> "Moins d'alertes, seuils plus hauts."
                                AnomalySensitivity.BALANCED -> "Équilibre recommandé."
                                AnomalySensitivity.STRICT -> "Plus d'alertes, seuils plus bas."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscretionaryProfileSheet(
    categories: List<Category>,
    selectedIds: Set<Long>?,
    onUseAutomatic: () -> Unit,
    onSaveCustom: (Set<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    var customMode by remember(selectedIds) { mutableStateOf(selectedIds != null) }
    var localSelection by remember(selectedIds) { mutableStateOf(selectedIds ?: emptySet()) }

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Profil discrétionnaire"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Ce profil alimente la détection d'inflation de style de vie.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        customMode = false
                        onUseAutomatic()
                    }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = !customMode,
                    onClick = {
                        customMode = false
                        onUseAutomatic()
                    }
                )
                Column {
                    Text("Automatique", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Finora décide selon les noms de catégories.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { customMode = true }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = customMode,
                    onClick = { customMode = true }
                )
                Column {
                    Text("Personnalisé", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Choisissez vos catégories discrétionnaires.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (customMode) {
                if (categories.isEmpty()) {
                    Text(
                        "Aucune catégorie disponible.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    categories.forEach { category ->
                        val checked = category.id in localSelection
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    localSelection = if (checked) {
                                        localSelection - category.id
                                    } else {
                                        localSelection + category.id
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { next ->
                                    localSelection = if (next) {
                                        localSelection + category.id
                                    } else {
                                        localSelection - category.id
                                    }
                                }
                            )
                            Text(category.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FinoraButton(
                        onClick = { onSaveCustom(localSelection) },
                        text = "Enregistrer le profil"
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsNoticeCard(
    title: String,
    body: String,
    containerColor: Color,
    contentColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = contentColor
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor
            )
        }
    }
}

private fun formatSettingsTimestamp(epochMs: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.getDefault())
    return formatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
}
