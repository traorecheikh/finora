package com.finora.app.features.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.features.wave.WaveSettingsSheet
import com.finora.app.features.wave.isWaveListenerEnabled
import com.finora.app.features.wave.openNotificationListenerSettings
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

private const val RESTORE = "Restaurer"
private const val DELETE = "Supprimer"
private const val BACKUPS = "Sauvegardes"
private const val DELAY = "Délai"
private const val PAYDAY = "Jour de paie"
private const val EXPORT_FAILED = "Export impossible"

private fun minutesLabel(m: Int) = "$m min"
private fun backupQuestion(verb: String, file: File) = "$verb la sauvegarde du ${formatSettingsTimestamp(file.lastModified())} ?"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToRecurringRules: () -> Unit = {},
    onNavigateToCategories: () -> Unit = {},
    onNavigateToWaveInbox: () -> Unit = {},
    onNavigateToDataHealth: () -> Unit = {},
    onNavigateToMigration: () -> Unit = {}
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val isDarkMode by viewModel.isDarkMode.collectAsState()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val appLockEnabled by viewModel.appLockEnabled.collectAsState()
    val appLockTimeoutMinutes by viewModel.appLockTimeoutMinutes.collectAsState()
    val aiConsentAccepted by viewModel.aiConsentAccepted.collectAsState()
    var showAiConsentDialog by rememberSaveable { mutableStateOf(false) }
    if (showAiConsentDialog) {
        FinoraConfirmDialog(
            title = "Activer l'IA ?",
            body = "Vos montants iront chez Gemini.",
            confirmLabel = "Accepter",
            dismissLabel = "Refuser",
            destructive = false,
            onConfirm = {
                showAiConsentDialog = false
                viewModel.setAiConsentAccepted(true)
            },
            onDismiss = { showAiConsentDialog = false }
        )
    }
    val transactionCount by viewModel.transactionCount.collectAsState()
    val paydayDay by viewModel.paydayDay.collectAsState()
    val lastBackupEpochMs by viewModel.lastBackupEpochMs.collectAsState()
    val autoSnapshotEnabled by viewModel.autoSnapshotEnabled.collectAsState()
    val backupState by viewModel.backupState.collectAsState()
    val wavePendingCount by viewModel.wavePendingCount.collectAsState()
    val waveAcceptedCount by viewModel.waveAcceptedCount.collectAsState()
    val waveConnected = isWaveListenerEnabled(context)
    val lockAvailable = remember { viewModel.isDeviceLockAvailable() }

    var showLockSheet by rememberSaveable { mutableStateOf(false) }
    var showCycleSheet by rememberSaveable { mutableStateOf(false) }
    var showBackupSheet by rememberSaveable { mutableStateOf(false) }
    var showWaveSheet by rememberSaveable { mutableStateOf(false) }
    var backups by remember { mutableStateOf(viewModel.listBackups(context)) }
    var backupToRestore by remember { mutableStateOf<File?>(null) }
    var backupToDelete by remember { mutableStateOf<File?>(null) }
    val busy = backupState is BackupUiState.Working

    // Result of backup / restore / import / export: refresh the list and tell the user.
    LaunchedEffect(backupState) {
        val message = when (val s = backupState) {
            is BackupUiState.Done -> s.message
            is BackupUiState.Failed -> s.message
            else -> null
        } ?: return@LaunchedEffect
        backups = viewModel.listBackups(context)
        viewModel.consumeBackupState()
        snackbarHostState.showSnackbar(message)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) scope.launch { snackbarHostState.showSnackbar("Notifications refusées") }
    }
    val canPostNotifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val requestPostNotificationsPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canPostNotifications) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importJsonFromUri(context, it) }
    }
    val restoreFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.restoreBackupFromUri(context, it) }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.exportSnapshotTo(context, it) }
    }

    val share: (android.net.Uri, String) -> Unit = { uri, mime ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { FinoraTopBar(title = "Réglages") }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp)
        ) {
            item {
                SettingsGroup(title = "Sécurité") {
                    SettingsSwitchTile(
                        icon = Icons.Rounded.Lock,
                        title = "Verrouillage",
                        subtitle = if (!lockAvailable) "Code téléphone requis" else null,
                        iconColor = MaterialTheme.colorScheme.tertiary,
                        checked = appLockEnabled && lockAvailable,
                        enabled = lockAvailable,
                        onCheckedChange = viewModel::setAppLockEnabled
                    )
                    if (appLockEnabled && lockAvailable) {
                        SettingsTile(icon = Icons.Rounded.Lock, title = DELAY, subtitle = minutesLabel(appLockTimeoutMinutes), iconColor = MaterialTheme.colorScheme.tertiary, onClick = { showLockSheet = true })
                    }
                    SettingsSwitchTile(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Assistant IA",
                        iconColor = MaterialTheme.colorScheme.primary,
                        checked = aiConsentAccepted,
                        onCheckedChange = { enable ->
                            if (enable) showAiConsentDialog = true else viewModel.setAiConsentAccepted(false)
                        }
                    )
                }
            }

            item {
                SettingsGroup(title = "Données") {
                    SettingsTile(icon = Icons.Rounded.AccountBalance, title = "Budgets", iconColor = MaterialTheme.colorScheme.primary, onClick = onNavigateToBudgets)
                    SettingsTile(icon = Icons.Rounded.Category, title = "Catégories", iconColor = MaterialTheme.colorScheme.positive, onClick = onNavigateToCategories)
                    SettingsTile(icon = Icons.Rounded.Repeat, title = "Paiements récurrents", iconColor = MaterialTheme.colorScheme.warning, onClick = onNavigateToRecurringRules)
                    SettingsTile(icon = Icons.Rounded.CalendarMonth, title = PAYDAY, subtitle = "$paydayDay", iconColor = MaterialTheme.colorScheme.warning, onClick = { showCycleSheet = true })
                    SettingsTile(icon = Icons.Rounded.Shield, title = BACKUPS, subtitle = lastBackupEpochMs?.let { formatSettingsTimestamp(it) }, iconColor = MaterialTheme.colorScheme.primary, onClick = { backups = viewModel.listBackups(context); showBackupSheet = true })
                    SettingsTile(icon = Icons.Rounded.FileOpen, title = "Importer un fichier", iconColor = MaterialTheme.colorScheme.positive, enabled = !busy, onClick = { importLauncher.launch(arrayOf("application/json")) })
                    SettingsTile(
                        icon = Icons.Rounded.Upload,
                        title = "Exporter CSV",
                        iconColor = MaterialTheme.colorScheme.primary,
                        enabled = transactionCount > 0,
                        onClick = {
                            viewModel.exportCsvFile(context)
                                .onSuccess { share(it.uri, it.mimeType) }
                                .onFailure { scope.launch { snackbarHostState.showSnackbar(EXPORT_FAILED) } }
                        }
                    )
                    SettingsTile(icon = Icons.Rounded.HealthAndSafety, title = "Diagnostic", iconColor = MaterialTheme.colorScheme.positive, onClick = onNavigateToDataHealth)
                    SettingsTile(icon = Icons.Rounded.FileOpen, title = "Import Koala", iconColor = MaterialTheme.colorScheme.primary, onClick = onNavigateToMigration)
                }
            }

            item {
                SettingsGroup(title = "Wave") {
                    SettingsTile(
                        icon = Icons.Rounded.Sensors,
                        title = if (waveConnected) "Connecté" else "Connecter",
                        subtitle = if (wavePendingCount > 0) "$wavePendingCount en attente" else null,
                        iconColor = Color(0xFF1DC3E0),
                        onClick = { showWaveSheet = true; requestPostNotificationsPermission() }
                    )
                }
            }

            item {
                SettingsGroup(title = "Apparence") {
                    SettingsSwitchTile(icon = Icons.Rounded.DarkMode, title = "Thème sombre", iconColor = MaterialTheme.colorScheme.onSurfaceVariant, checked = isDarkMode, onCheckedChange = viewModel::setDarkMode)
                    SettingsSwitchTile(icon = Icons.Rounded.Notifications, title = "Rappels", iconColor = MaterialTheme.colorScheme.warning, checked = notificationsEnabled, onCheckedChange = viewModel::setNotificationsEnabled)
                }
            }
        }
    }

    if (showLockSheet) LockTimeoutSheet(timeoutMinutes = appLockTimeoutMinutes, onSelect = viewModel::setAppLockTimeoutMinutes, onDismiss = { showLockSheet = false })
    if (showCycleSheet) CycleSheet(payday = paydayDay, onSelectPayday = viewModel::setPaydayDay, onDismiss = { showCycleSheet = false })
    if (showBackupSheet) BackupSheet(
        autoSnapshotEnabled = autoSnapshotEnabled,
        onToggleAutoSnapshot = viewModel::setAutoSnapshotEnabled,
        backups = backups,
        busy = busy,
        onCreate = { viewModel.createBackup(context) },
        onExport = { exportLauncher.launch(viewModel.suggestedSnapshotFileName()) },
        onShare = {
            scope.launch {
                viewModel.exportSnapshotForShare(context)
                    .onSuccess { share(it.uri, it.mimeType) }
                    .onFailure { snackbarHostState.showSnackbar(EXPORT_FAILED) }
            }
        },
        onRestoreFile = { restoreFileLauncher.launch(arrayOf("application/json")) },
        onRestore = { backupToRestore = it },
        onDelete = { backupToDelete = it },
        onDismiss = { showBackupSheet = false }
    )

    backupToRestore?.let { file ->
        FinoraConfirmDialog(
            title = backupQuestion(RESTORE, file),
            body = "Données actuelles remplacées.",
            confirmLabel = RESTORE,
            destructive = true,
            onConfirm = { viewModel.restoreBackup(file); backupToRestore = null; showBackupSheet = false },
            onDismiss = { backupToRestore = null }
        )
    }

    backupToDelete?.let { file ->
        FinoraConfirmDialog(
            title = backupQuestion(DELETE, file),
            confirmLabel = DELETE,
            destructive = true,
            onConfirm = { viewModel.deleteBackup(file); backups = viewModel.listBackups(context); backupToDelete = null },
            onDismiss = { backupToDelete = null }
        )
    }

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
private fun TileLayout(icon: ImageVector, title: String, subtitle: String?, iconColor: Color, modifier: Modifier, trailing: @Composable () -> Unit) {
    Row(modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(iconColor.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
            if (subtitle != null) Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
fun SettingsTile(icon: ImageVector, title: String, subtitle: String? = null, iconColor: Color, enabled: Boolean = true, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    TileLayout(
        icon = icon, title = title, subtitle = subtitle, iconColor = iconColor,
        modifier = Modifier
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else 0.5f)
    ) {
        if (trailing != null) trailing()
        else if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** Whole row toggles once (S3): the Switch itself has no click handler. */
@Composable
private fun SettingsSwitchTile(icon: ImageVector, title: String, subtitle: String? = null, iconColor: Color, checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    TileLayout(
        icon = icon, title = title, subtitle = subtitle, iconColor = iconColor,
        modifier = Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    ) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label)
    }
}

@Composable
private fun LockTimeoutSheet(timeoutMinutes: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    FinoraBottomSheet(onDismissRequest = onDismiss, title = DELAY) {
        listOf(1, 5, 15, 30).forEach { minutes ->
            RadioRow(minutesLabel(minutes), timeoutMinutes == minutes) { onSelect(minutes); onDismiss() }
        }
    }
}

@Composable
private fun CycleSheet(payday: Int, onSelectPayday: (Int) -> Unit, onDismiss: () -> Unit) {
    var localDay by rememberSaveable(payday) { mutableIntStateOf(payday) }
    FinoraBottomSheet(onDismissRequest = onDismiss, title = PAYDAY) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text = "$localDay", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.CenterHorizontally))
            Slider(value = localDay.toFloat(), onValueChange = { localDay = it.toInt() }, valueRange = 1f..28f, steps = 26)
            FinoraButton(onClick = { onSelectPayday(localDay); onDismiss() }, text = "Enregistrer")
        }
    }
}

@Composable
private fun BackupSheet(
    autoSnapshotEnabled: Boolean,
    onToggleAutoSnapshot: (Boolean) -> Unit,
    backups: List<File>,
    busy: Boolean,
    onCreate: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onRestoreFile: () -> Unit,
    onRestore: (File) -> Unit,
    onDelete: (File) -> Unit,
    onDismiss: () -> Unit
) {
    FinoraBottomSheet(onDismissRequest = onDismiss, title = BACKUPS) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsSwitchTile(icon = Icons.Rounded.Shield, title = "Quotidienne", iconColor = MaterialTheme.colorScheme.primary, checked = autoSnapshotEnabled, onCheckedChange = onToggleAutoSnapshot)
            FinoraButton(onClick = onCreate, text = if (busy) "…" else "Sauvegarder", enabled = !busy)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onExport, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Exporter") }
                OutlinedButton(onClick = onShare, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Partager") }
            }
            TextButton(onClick = onRestoreFile, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text("$RESTORE un fichier") }
            if (backups.isEmpty()) {
                Text("Aucune sauvegarde", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
            } else {
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    backups.forEach { file ->
                        val date = formatSettingsTimestamp(file.lastModified())
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(date, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onRestore(file) }, enabled = !busy) { Icon(Icons.Rounded.Restore, contentDescription = "$RESTORE $date", tint = MaterialTheme.colorScheme.positive) }
                            IconButton(onClick = { onDelete(file) }, enabled = !busy) { Icon(Icons.Rounded.Delete, contentDescription = "$DELETE $date", tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
}

private val settingsTimestampFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(Locale.FRENCH)

private fun formatSettingsTimestamp(epochMs: Long): String =
    settingsTimestampFormatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
