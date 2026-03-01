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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.unit.sp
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
import com.finora.app.ui.theme.FinoraRed
import kotlinx.coroutines.launch
import java.io.File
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
    onNavigateToWaveInbox: () -> Unit = {},
    onNavigateToDataHealth: () -> Unit = {},
    onNavigateToAnnualReport: () -> Unit = {}
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    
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
    val userName by viewModel.userName.collectAsState()
    val paydayDay by viewModel.paydayDay.collectAsState()
    val forecastHorizonDays by viewModel.forecastHorizonDays.collectAsState()
    val forecastConservatism by viewModel.forecastConservatism.collectAsState()
    val hapticFeedbackEnabled by viewModel.hapticFeedbackEnabled.collectAsState()
    val autoCatConfidenceThreshold by viewModel.autoCatConfidenceThreshold.collectAsState()
    val lastBackupEpochMs by viewModel.lastBackupEpochMs.collectAsState()
    val autoSnapshotEnabled by viewModel.autoSnapshotEnabled.collectAsState()

    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var showAnomalySheet by remember { mutableStateOf(false) }
    var showDiscretionarySheet by remember { mutableStateOf(false) }
    var showCycleSheet by remember { mutableStateOf(false) }
    var showLabSheet by remember { mutableStateOf(false) }
    var showVaultSheet by remember { mutableStateOf(false) }
    var showExportConfirmSheet by remember { mutableStateOf(false) }
    var exportInProgress by remember { mutableStateOf(false) }
    var showWaveSheet by remember { mutableStateOf(false) }
    
    val wavePendingCount by viewModel.wavePendingCount.collectAsState()
    val waveAcceptedCount by viewModel.waveAcceptedCount.collectAsState()
    val waveConnected = isWaveListenerEnabled(context)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Notifications Finora activées."
                else "Permission notifications refusée. Activez-la dans Paramètres."
            )
        }
    }
    
    val canPostNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true

    val requestPostNotificationsPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canPostNotifications) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            contentPadding = PaddingValues(top = 24.dp, bottom = 100.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.size(80.dp).clip(CircleShape).background(Brush.linearGradient(colors = listOf(FinoraBlue, FinoraGreen))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Person, contentDescription = "Profil", tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                    Spacer(modifier = Modifier.width(20.dp))
                    Column {
                        Text(text = userName ?: "Utilisateur", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                        Text(text = "Finora Personnel", style = MaterialTheme.typography.bodyMedium, color = FinoraGreen)
                    }
                }
            }

            item {
                SettingsGroup(title = "Finance") {
                    SettingsTile(icon = Icons.Rounded.AccountBalance, title = "Budgets", subtitle = "Limites de dépenses", iconColor = FinoraBlue, onClick = onNavigateToBudgets)
                    SettingsTile(icon = Icons.Rounded.CalendarMonth, title = "Cycle financier", subtitle = "Début de mois au jour $paydayDay", iconColor = FinoraOrange, onClick = { showCycleSheet = true })
                    SettingsTile(icon = Icons.Rounded.Repeat, title = "Récurrents", subtitle = "Transactions auto", iconColor = FinoraOrange, onClick = onNavigateToRecurringRules)
                    SettingsTile(icon = Icons.Rounded.Category, title = "Catégories", subtitle = "Gestion personnalisée", iconColor = FinoraGreen, onClick = onNavigateToCategories)
                    SettingsTile(icon = Icons.Rounded.Sensors, title = "Wave", subtitle = if (waveConnected) "Actif ${if (wavePendingCount > 0) "($wavePendingCount)" else ""}" else "Connecter pour auto-détecter", iconColor = Color(0xFF1DC3E0), onClick = { showWaveSheet = true; requestPostNotificationsPermission() })
                }
            }

            item {
                SettingsGroup(title = "Données et application") {
                    SettingsTile(icon = Icons.Rounded.HealthAndSafety, title = "Santé des données", subtitle = "Catégories, sauvegardes, workers", iconColor = FinoraGreen, onClick = onNavigateToDataHealth)
                    SettingsTile(icon = Icons.Rounded.HistoryEdu, title = "Rapport annuel", subtitle = "Résumé complet de l'année", iconColor = FinoraBlue, onClick = onNavigateToAnnualReport)
                    SettingsTile(icon = Icons.Rounded.Shield, title = "Coffre-fort", subtitle = "Sauvegardes et restauration", iconColor = FinoraBlue, onClick = { showVaultSheet = true })
                    SettingsTile(icon = Icons.Rounded.Science, title = "Laboratoire", subtitle = "Réglages avancés", iconColor = FinoraOrange, onClick = { showLabSheet = true })
                    SettingsTile(icon = Icons.Rounded.Upload, title = "Exporter CSV", subtitle = "$transactionCount transactions prêtes", iconColor = MaterialTheme.colorScheme.primary, enabled = transactionCount > 0, onClick = { showExportConfirmSheet = true })
                    SettingsTile(icon = Icons.Rounded.Notifications, title = "Notifications", subtitle = if (notificationsEnabled) "Rappels activés" else "Rappels désactivés", iconColor = FinoraOrange, onClick = { viewModel.setNotificationsEnabled(!notificationsEnabled) }, trailing = { Switch(checked = notificationsEnabled, onCheckedChange = { enabled -> viewModel.setNotificationsEnabled(enabled) }) })
                    SettingsTile(icon = Icons.Rounded.Language, title = "Langue", subtitle = if (appLanguage == "fr") "Français (FR)" else "Anglais (EN)", iconColor = MaterialTheme.colorScheme.secondary, onClick = { showLanguageSheet = true })
                    SettingsTile(icon = Icons.Rounded.DarkMode, title = "Apparence", subtitle = if (isDarkMode) "Thème sombre activé" else "Thème clair", iconColor = Color.DarkGray, onClick = { showAppearanceSheet = true })
                    SettingsTile(icon = Icons.Rounded.Lock, title = "Verrouillage", subtitle = if (appLockEnabled) "Actif • ${appLockTimeoutMinutes} min" else "Désactivé", iconColor = MaterialTheme.colorScheme.tertiary, onClick = { showSecuritySheet = true }, trailing = { Switch(checked = appLockEnabled, onCheckedChange = { enabled -> viewModel.setAppLockEnabled(enabled) }) })
                }
            }
        }
    }

    if (showAppearanceSheet) AppearanceSheet(isDarkMode = isDarkMode, onSelectDarkMode = { viewModel.setDarkMode(it) }, onDismiss = { showAppearanceSheet = false })
    if (showLanguageSheet) LanguageSheet(selectedLanguage = appLanguage, onSelect = { viewModel.setAppLanguage(it) }, onDismiss = { showLanguageSheet = false })
    if (showSecuritySheet) SecuritySheet(enabled = appLockEnabled, timeoutMinutes = appLockTimeoutMinutes, onSelectTimeout = { viewModel.setAppLockTimeoutMinutes(it) }, onDismiss = { showSecuritySheet = false })
    if (showAnomalySheet) AnomalySensitivitySheet(selected = anomalySensitivity, onSelect = { viewModel.setAnomalySensitivity(it) }, onDismiss = { showAnomalySheet = false })
    if (showDiscretionarySheet) DiscretionaryProfileSheet(categories = categories, selectedIds = discretionaryCategoryIds, onUseAutomatic = { viewModel.setDiscretionaryCategoryProfile(null) }, onSaveCustom = { viewModel.setDiscretionaryCategoryProfile(it) }, onDismiss = { showDiscretionarySheet = false })
    
    if (showCycleSheet) CycleSheet(payday = paydayDay, onSelectPayday = { viewModel.setPaydayDay(it) }, onDismiss = { showCycleSheet = false })
    if (showLabSheet) LabSheet(horizon = forecastHorizonDays, conservatism = forecastConservatism, hapticsEnabled = hapticFeedbackEnabled, autoCatThreshold = autoCatConfidenceThreshold, onUpdate = { h, c, hap, thr -> viewModel.setForecastHorizonDays(h); viewModel.setForecastConservatism(c); viewModel.setHapticFeedbackEnabled(hap); viewModel.setAutoCatConfidenceThreshold(thr) }, onDismiss = { showLabSheet = false })
    if (showVaultSheet) VaultSheet(
        lastBackupMs = lastBackupEpochMs,
        autoSnapshotEnabled = autoSnapshotEnabled,
        onToggleAutoSnapshot = { viewModel.setAutoSnapshotEnabled(it) },
        backups = viewModel.listBackups(context),
        onCreate = { viewModel.createBackup(context) },
        onRestore = { viewModel.restoreBackup(it); showVaultSheet = false },
        onDelete = { viewModel.deleteBackup(it) },
        onDismiss = { showVaultSheet = false }
    )

    if (showWaveSheet) {
        WaveSettingsSheet(
            isConnected = waveConnected,
            pendingCount = wavePendingCount,
            acceptedCount = waveAcceptedCount,
            canPostNotifications = canPostNotifications,
            onDismiss = { showWaveSheet = false },
            onOpenSystemSettings = { openNotificationListenerSettings(context); showWaveSheet = false },
            onRequestPostNotificationsPermission = { requestPostNotificationsPermission() },
            onAcceptPending = { scope.launch { viewModel.acceptAllPendingWaveSuggestions() } },
            onIgnorePending = { scope.launch { viewModel.ignoreAllPendingWaveSuggestions() } },
            onNavigateToInbox = { showWaveSheet = false; onNavigateToWaveInbox() }
        )
    }

    if (showExportConfirmSheet) {
        FinoraBottomSheet(onDismissRequest = { if (!exportInProgress) showExportConfirmSheet = false }, title = "Exporter les données") {
            Text("Exporter $transactionCount transactions en fichier CSV ?", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(24.dp))
            FinoraButton(onClick = { scope.launch { exportInProgress = true; viewModel.exportCsvFile(context).onSuccess { export -> val intent = Intent(Intent.ACTION_SEND).apply { type = "text/csv"; putExtra(Intent.EXTRA_STREAM, export.uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }; context.startActivity(Intent.createChooser(intent, "Partager")) }; exportInProgress = false; showExportConfirmSheet = false } }, text = if (exportInProgress) "Export en cours..." else "Exporter")
        }
    }
}

@Composable
fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(start = 4.dp))
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(24.dp), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) { content() }
        }
    }
}

@Composable
fun SettingsTile(icon: ImageVector, title: String, subtitle: String? = null, iconColor: Color, enabled: Boolean = true, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier = Modifier.fillMaxWidth().then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier).alpha(if (enabled) 1f else 0.5f).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(iconColor.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon(icon, title, tint = iconColor, modifier = Modifier.size(24.dp)) }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
            if (subtitle != null) Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) trailing() else if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSheet(isDarkMode: Boolean, onSelectDarkMode: (Boolean) -> Unit, onDismiss: () -> Unit) {
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Apparence") {
        Column {
            Row(Modifier.fillMaxWidth().clickable { onSelectDarkMode(false) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = !isDarkMode, onClick = { onSelectDarkMode(false) }); Text("Thème clair") }
            Row(Modifier.fillMaxWidth().clickable { onSelectDarkMode(true) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = isDarkMode, onClick = { onSelectDarkMode(true) }); Text("Thème sombre") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSheet(selectedLanguage: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Langue") {
        Column {
            Row(Modifier.fillMaxWidth().clickable { onSelect("fr") }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = selectedLanguage == "fr", onClick = { onSelect("fr") }); Text("Français (FR)") }
            Row(Modifier.fillMaxWidth().clickable { onSelect("en") }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = selectedLanguage == "en", onClick = { onSelect("en") }); Text("Anglais (EN)") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecuritySheet(enabled: Boolean, timeoutMinutes: Int, onSelectTimeout: (Int) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(1, 5, 15, 30)
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Verrouillage") {
        Column {
            if (enabled) {
                options.forEach { minutes ->
                    Row(Modifier.fillMaxWidth().clickable { onSelectTimeout(minutes) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = timeoutMinutes == minutes, onClick = { onSelectTimeout(minutes) }); Text("$minutes minute${if (minutes > 1) "s" else ""}") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnomalySensitivitySheet(selected: AnomalySensitivity, onSelect: (AnomalySensitivity) -> Unit, onDismiss: () -> Unit) {
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Sensibilité") {
        Column {
            AnomalySensitivity.entries.forEach { option ->
                Row(Modifier.fillMaxWidth().clickable { onSelect(option) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = selected == option, onClick = { onSelect(option) }); Text(option.display) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscretionaryProfileSheet(categories: List<Category>, selectedIds: Set<Long>?, onUseAutomatic: () -> Unit, onSaveCustom: (Set<Long>) -> Unit, onDismiss: () -> Unit) {
    var localSelection by remember { mutableStateOf(selectedIds ?: emptySet()) }
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Profil discrétionnaire") {
        Column {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(categories) { category ->
                    val checked = category.id in localSelection
                    Row(Modifier.fillMaxWidth().clickable { localSelection = if (checked) localSelection - category.id else localSelection + category.id }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = checked, onCheckedChange = { next -> localSelection = if (next) localSelection + category.id else localSelection - category.id }); Text(category.name) }
                }
            }
            FinoraButton(onClick = { onSaveCustom(localSelection); onDismiss() }, text = "Enregistrer")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CycleSheet(payday: Int, onSelectPayday: (Int) -> Unit, onDismiss: () -> Unit) {
    var localDay by remember(payday) { mutableIntStateOf(payday) }
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Cycle Financier") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text = "$localDay", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold, color = FinoraBlue), modifier = Modifier.align(Alignment.CenterHorizontally))
            Slider(value = localDay.toFloat(), onValueChange = { localDay = it.toInt() }, valueRange = 1f..28f, steps = 27, colors = SliderDefaults.colors(thumbColor = FinoraBlue, activeTrackColor = FinoraBlue))
            FinoraButton(onClick = { onSelectPayday(localDay); onDismiss() }, text = "Confirmer")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabSheet(horizon: Int, conservatism: Float, hapticsEnabled: Boolean, autoCatThreshold: Float, onUpdate: (Int, Float, Boolean, Float) -> Unit, onDismiss: () -> Unit) {
    var h by remember(horizon) { mutableIntStateOf(horizon) }
    var c by remember(conservatism) { mutableFloatStateOf(conservatism) }
    var hap by remember(hapticsEnabled) { mutableStateOf(hapticsEnabled) }
    var thr by remember(autoCatThreshold) { mutableFloatStateOf(autoCatThreshold) }
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Laboratoire") {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column { Text("Horizon: $h jours"); Slider(value = h.toFloat(), onValueChange = { h = it.toInt() }, valueRange = 30f..365f) }
            Column { Text("Conservatisme: ${"%.1f".format(c)}x"); Slider(value = c, onValueChange = { c = it }, valueRange = 0.5f..2.0f) }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Vibrations"); Switch(checked = hap, onCheckedChange = { hap = it }) }
            Column { Text("Auto-cat: ${(thr * 100).toInt()}%"); Slider(value = thr, onValueChange = { thr = it }, valueRange = 0.1f..0.9f) }
            FinoraButton(onClick = { onUpdate(h, c, hap, thr); onDismiss() }, text = "Enregistrer")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultSheet(lastBackupMs: Long?, autoSnapshotEnabled: Boolean, onToggleAutoSnapshot: (Boolean) -> Unit, backups: List<File>, onCreate: () -> Unit, onRestore: (File) -> Unit, onDelete: (File) -> Unit, onDismiss: () -> Unit) {
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Coffre-fort") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)).padding(16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Instantané automatique", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    Text("Sauvegarde quotidienne lors de l'ouverture.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = autoSnapshotEnabled, onCheckedChange = onToggleAutoSnapshot)
            }

            Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Backup, null); Text("Sauvegarder maintenant") }
            if (backups.isEmpty()) Text("Aucune sauvegarde", modifier = Modifier.align(Alignment.CenterHorizontally))
            else {
                LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(backups) { file ->
                        Card {
                            Row(Modifier.padding(12.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(formatSettingsTimestamp(file.lastModified()))
                                Row {
                                    IconButton(onClick = { onRestore(file) }) { Icon(Icons.Rounded.Restore, null, tint = FinoraGreen) }
                                    IconButton(onClick = { onDelete(file) }) { Icon(Icons.Rounded.Delete, null, tint = FinoraRed) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatSettingsTimestamp(epochMs: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.getDefault())
    return formatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
}
