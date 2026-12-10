package com.finora.app.features.settings

import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.ui.theme.negative
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Lock
import com.finora.app.core.ui.CharactersLeft
import com.finora.app.core.ui.focusOnAppear
import com.finora.app.core.ui.formatRelativeDateTimeFr
import com.finora.app.core.ui.FinoraSegmented
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.finora.app.core.update.UpdatePrompt
import com.finora.app.core.update.UpdateViewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.ActionRow
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraGroup
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraSwitch
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.WarningText
import com.finora.app.core.ui.formatDateTimeFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.ConfirmationPage
import com.finora.app.features.flow.FlowPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.CHOOSE_ANSWER
import com.finora.app.features.flow.CHOOSE_FILE
import com.finora.app.features.flow.FILE_QUESTION
import com.finora.app.features.flow.PaydayQuestion
import com.finora.app.features.flow.REPLACE_WARNING
import com.finora.app.features.wave.WaveSettingsSheet
import com.finora.app.features.wave.isWaveListenerEnabled
import com.finora.app.features.wave.openNotificationListenerSettings
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.LocalReducedMotion
import com.finora.app.ui.theme.finoraCollapse
import com.finora.app.ui.theme.finoraExpand
import com.finora.app.ui.theme.negativeContainer
import com.finora.app.ui.theme.textTertiary
import kotlinx.coroutines.launch
import java.io.File

// Pages. Main list, two single-setting questions, the restore and import flows, and the result.
private const val MAIN = 0
private const val LOCK_DELAY = 1
private const val PAYDAY = 2
private const val RESTORE_CHOOSE = 3
private const val RESTORE_CHECK = 4
private const val IMPORT_CHOOSE = 5
private const val IMPORT_CHECK = 6
private const val DONE = 7
private const val NAME = 8

/** Restore choice that is not a file of the backup folder: a document picked on the phone. */
private const val OTHER_FILE = ""
private const val SAVE = "Enregistrer"
private const val RESTORE = "Restaurer"
private const val EXPORT_FAILED = "Export impossible"

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    updateViewModel: UpdateViewModel = hiltViewModel(),
    onNavigateBack: (() -> Unit)? = null,
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToRecurringRules: () -> Unit = {},
    onNavigateToCategories: () -> Unit = {},
    onNavigateToWaveInbox: () -> Unit = {}
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val themeMode by viewModel.themeMode.collectAsState()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val appLockEnabled by viewModel.appLockEnabled.collectAsState()
    val appLockTimeoutMinutes by viewModel.appLockTimeoutMinutes.collectAsState()
    val aiConsentAccepted by viewModel.aiConsentAccepted.collectAsState()
    val transactionCount by viewModel.transactionCount.collectAsState()
    val paydayDay by viewModel.paydayDay.collectAsState()
    val userName by viewModel.userName.collectAsState()
    val lastBackupEpochMs by viewModel.lastBackupEpochMs.collectAsState()
    val autoSnapshotEnabled by viewModel.autoSnapshotEnabled.collectAsState()
    val backupState by viewModel.backupState.collectAsState()
    val wavePendingCount by viewModel.wavePendingCount.collectAsState()
    val waveAcceptedCount by viewModel.waveAcceptedCount.collectAsState()
    // Re-read on return from the system screen: granting access there updates this row at once.
    var waveConnected by remember { mutableStateOf(isWaveListenerEnabled(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        waveConnected = isWaveListenerEnabled(context)
        onPauseOrDispose { }
    }
    val lockAvailable = remember { viewModel.isDeviceLockAvailable() }
    val busy = backupState is BackupUiState.Working
    val haptics = rememberFinoraHaptics()
    val reduced = LocalReducedMotion.current

    var step by rememberSaveable { mutableIntStateOf(MAIN) }
    var showAiConsentDialog by rememberSaveable { mutableStateOf(false) }
    var showWaveSheet by rememberSaveable { mutableStateOf(false) }
    // Hoisted above the step switch: coming back from a question page lands where you left the list.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var backups by remember { mutableStateOf(viewModel.listBackups(context)) }
    // Restore: path of a backup file, or OTHER_FILE with [pickedUri]. Import: [pickedUri].
    var restorePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var flowError by rememberSaveable { mutableStateOf<String?>(null) }
    var doneMessage by rememberSaveable { mutableStateOf("") }

    fun open(page: Int) { flowError = null; step = page }

    // Changing the payday may move the salary: say so.
    LaunchedEffect(Unit) {
        viewModel.paydayMessages.collect { snackbarHostState.showSnackbar(it) }
    }

    // Result of an operation: inside a flow it ends the flow, otherwise a snackbar.
    LaunchedEffect(backupState) {
        val (ok, message) = when (val s = backupState) {
            is BackupUiState.Done -> true to s.message
            is BackupUiState.Failed -> false to s.message
            else -> return@LaunchedEffect
        }
        backups = viewModel.listBackups(context)
        viewModel.consumeBackupState()
        if (ok) haptics.confirm() else haptics.reject()
        when {
            step != RESTORE_CHECK && step != IMPORT_CHECK -> snackbarHostState.showSnackbar(message)
            ok -> { doneMessage = message.trimEnd('.'); step = DONE }
            else -> flowError = message
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) scope.launch {
            // Not a dead end: say how to fix it and offer the way there.
            val r = snackbarHostState.showSnackbar(
                "Notifications désactivées. Autorisez-les dans les réglages du téléphone.",
                actionLabel = "Ouvrir",
                duration = androidx.compose.material3.SnackbarDuration.Long,
            )
            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                }
            }
        }
    }
    val canPostNotifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val requestPostNotificationsPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canPostNotifications) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { pickedUri = uri; flowError = null }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.exportSnapshotTo(context, it) }
    }
    val share: (Uri, String) -> Unit = { uri, mime ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    BackHandler(enabled = step != MAIN && !busy) {
        step = when (step) {
            RESTORE_CHECK -> RESTORE_CHOOSE
            IMPORT_CHECK -> IMPORT_CHOOSE
            else -> MAIN
        }
    }

    FlowSteps(step, style = com.finora.app.core.ui.FlowStyle("Réglages", androidx.compose.material.icons.Icons.Rounded.Tune, accent = 0)) { page ->
        when (page) {
            LOCK_DELAY -> {
                var minutes by rememberSaveable { mutableIntStateOf(appLockTimeoutMinutes) }
                QuestionPage(
                    title = "Quel délai ?",
                    onBack = { step = MAIN },
                    primaryLabel = SAVE,
                    onPrimary = { viewModel.setAppLockTimeoutMinutes(minutes); haptics.confirm(); step = MAIN },
                ) {
                    RadioGroup(options = listOf(1, 5, 15, 30), selected = minutes, onSelect = { minutes = it }, optionLabel = { "$it min" })
                }
            }

            NAME -> {
                var name by rememberSaveable { mutableStateOf(userName.orEmpty()) }
                QuestionPage(
                    title = "Comment vous appeler ?",
                    hint = "Votre prénom, pour vous saluer sur l'accueil. Laissez vide pour ne pas l'afficher.",
                    onBack = { step = MAIN },
                    primaryLabel = SAVE,
                    onPrimary = { viewModel.setUserName(name); haptics.confirm(); step = MAIN },
                ) {
                    com.finora.app.core.ui.FinoraTextField(
                        value = name,
                        onValueChange = { name = it.take(30) },
                        accessibilityLabel = "Prénom",
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { viewModel.setUserName(name); haptics.confirm(); step = MAIN }),
                        modifier = Modifier.focusOnAppear(),
                    )
                    CharactersLeft(name.length, 30)
                }
            }

            PAYDAY -> PaydayQuestion(paydayDay.toString(), 31, onBack = { step = MAIN }, primaryLabel = SAVE, onSave = { viewModel.setPaydayDay(it); haptics.confirm(); step = MAIN })

            RESTORE_CHOOSE -> QuestionPage(
                title = "Quelle sauvegarde restaurer ?",
                error = flowError,
                onBack = { step = MAIN },
                onPrimary = {
                    flowError = when {
                        restorePath == null -> CHOOSE_ANSWER
                        restorePath == OTHER_FILE && pickedUri == null -> CHOOSE_FILE
                        else -> null
                    }
                    if (flowError == null) step = RESTORE_CHECK else haptics.reject()
                },
            ) {
                RadioGroup(
                    options = backups.map { it.path } + OTHER_FILE,
                    selected = restorePath,
                    onSelect = { restorePath = it },
                    optionLabel = { path -> if (path == OTHER_FILE) "Autre fichier" else File(path).lastModified().formatRelativeDateTimeFr().replaceFirstChar { it.uppercase() } },
                )
                if (restorePath == OTHER_FILE) {
                    FinoraButton(
                        onClick = { pickLauncher.launch(arrayOf("application/json")) },
                        text = pickedUri?.let { displayName(context, it) } ?: CHOOSE_FILE,
                        variant = FinoraButtonVariant.Secondary,
                    )
                }
            }

            RESTORE_CHECK -> FlowPage(
                title = "Restaurer cette sauvegarde ?".frTypo(),
                onBack = { step = RESTORE_CHOOSE },
                backEnabled = !busy,
                primaryLabel = RESTORE,
                primaryVariant = FinoraButtonVariant.Warning,
                primaryEnabled = !busy,
                errors = listOfNotNull(flowError?.let { it to {} }),
                onPrimary = {
                    val path = restorePath ?: return@FlowPage
                    if (path == OTHER_FILE) pickedUri?.let { viewModel.restoreBackupFromUri(context, it) }
                    else viewModel.restoreBackup(File(path))
                },
            ) {
                Text(
                    restorePath?.takeIf { it != OTHER_FILE }?.let { File(it).lastModified().formatRelativeDateTimeFr().replaceFirstChar { c -> c.uppercase() } }
                        ?: pickedUri?.let { displayName(context, it) }.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                WarningText(REPLACE_WARNING)
                // True (RestoreSnapshotUseCase takes a safety snapshot first) and calming to know.
                Text(
                    "Par sécurité, Finora sauvegarde d'abord vos données actuelles.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            IMPORT_CHOOSE -> QuestionPage(
                title = FILE_QUESTION,
                error = flowError,
                onBack = { step = MAIN },
                onPrimary = {
                    if (pickedUri == null) { flowError = CHOOSE_FILE; haptics.reject() } else open(IMPORT_CHECK)
                },
            ) {
                FinoraButton(
                    onClick = { pickLauncher.launch(arrayOf("application/json")) },
                    text = pickedUri?.let { displayName(context, it) } ?: CHOOSE_FILE,
                    variant = FinoraButtonVariant.Secondary,
                )
            }

            IMPORT_CHECK -> CheckAnswersPage(
                rows = listOf(SummaryRow("Fichier", pickedUri?.let { displayName(context, it) }.orEmpty(), onChange = { open(IMPORT_CHOOSE) })),
                onBack = { step = IMPORT_CHOOSE },
                backEnabled = !busy,
                primaryLabel = "Importer",
                primaryEnabled = !busy,
                errors = listOfNotNull(flowError?.let { it to {} }),
                onPrimary = { pickedUri?.let { viewModel.importJsonFromUri(context, it) } },
            )

            DONE -> ConfirmationPage(title = doneMessage, body = null, onDone = { step = MAIN })

            else -> Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                // The root Scaffold already applies the system bar insets.
                contentWindowInsets = WindowInsets(0),
                snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
                topBar = { FinoraTopBar(title = "Réglages", onBack = onNavigateBack) }
            ) { padding ->
                LazyColumn(
                    Modifier.fillMaxSize().padding(padding),
                    state = listState,
                    contentPadding = PaddingValues(top = FinoraSpacing.s, bottom = FinoraSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.section),
                ) {
                    item(key = "security") {
                        FinoraGroup(title = "Sécurité et confidentialité") {
                            SettingSwitch(
                                checked = appLockEnabled && lockAvailable,
                                label = "Verrouiller l'application",
                                supporting = if (lockAvailable) "Empreinte, visage ou code du téléphone" else "Ajoutez d'abord un code de verrouillage au téléphone",
                                enabled = lockAvailable,
                                leadingIcon = androidx.compose.material.icons.Icons.Rounded.Lock, accent = 2,
                                onChange = { if (lockAvailable) viewModel.setAppLockEnabled(it) },
                            )
                            if (!lockAvailable) {
                                // Greyed out alone is a dead end: one tap to where the code is set.
                                val ctx = androidx.compose.ui.platform.LocalContext.current
                                FinoraTextButton(
                                    "Ouvrir les réglages du téléphone",
                                    onClick = {
                                        runCatching {
                                            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
                                        }
                                    },
                                    // Lined up under the row's text (tile 44dp + gap), not centred in the card.
                                    modifier = Modifier.align(androidx.compose.ui.Alignment.Start)
                                        .padding(start = FinoraSpacing.card + 44.dp + FinoraSpacing.m, bottom = FinoraSpacing.xs),
                                )
                            }
                            AnimatedVisibility(
                                visible = appLockEnabled && lockAvailable,
                                enter = finoraExpand(reduced),
                                exit = finoraCollapse(reduced),
                            ) {
                                Column {
                                    GroupDivider()
                                    ActionRow(
                                        title = "Délai avant verrouillage",
                                        value = "$appLockTimeoutMinutes min",
                                        leadingIcon = androidx.compose.material.icons.Icons.Rounded.Timer, accent = 1,
                                        onClick = { step = LOCK_DELAY },
                                        showDivider = false,
                                    )
                                }
                            }
                            GroupDivider()
                            SettingSwitch(
                                checked = aiConsentAccepted,
                                label = "Assistant IA",
                                supporting = com.finora.app.core.ai.AiConsentCopy.SETTING_SUPPORTING,
                                // Sage, as on Accueil: the assistant has one colour.
                                leadingIcon = androidx.compose.material.icons.Icons.Rounded.Forum, accent = 0,
                            ) { enable ->
                                if (enable) showAiConsentDialog = true else viewModel.setAiConsentAccepted(false)
                            }
                        }
                    }

                    item(key = "finances") {
                        FinoraGroup(title = "Finances") {
                            ActionRow(title = "Budgets", onClick = onNavigateToBudgets, leadingIcon = Icons.Rounded.PieChart, accent = 0)
                            ActionRow(title = "Catégories", onClick = onNavigateToCategories, leadingIcon = Icons.AutoMirrored.Rounded.Label, accent = 1)
                            ActionRow(title = "Paiements récurrents", onClick = onNavigateToRecurringRules, leadingIcon = Icons.Rounded.Repeat, accent = 2)
                            ActionRow(
                                title = "Jour de paie",
                                value = "Le $paydayDay",
                                onClick = { step = PAYDAY },
                                leadingIcon = Icons.Rounded.Event, accent = 0,
                                showDivider = false,
                            )
                        }
                    }

                    item(key = "wave") {
                        FinoraGroup(title = "Wave") {
                            ActionRow(
                                title = "Connexion",
                                value = if (waveConnected) "Connecté" else "Non connecté",
                                supporting = if (wavePendingCount > 0) "$wavePendingCount en attente" else null,
                                // No system prompt on open: the sheet explains first and offers "Activer les alertes".
                                onClick = { showWaveSheet = true },
                                leadingIcon = Icons.Rounded.NotificationsActive, accent = 1,
                                showDivider = false,
                            )
                        }
                    }

                    item(key = "backup") {
                        FinoraGroup(title = "Sauvegarde") {
                            ActionRow(
                                title = "Sauvegarder maintenant",
                                // Visible progress: a tap while saving is never silently ignored.
                                supporting = if (busy) "Sauvegarde en cours…" else lastBackupEpochMs?.let { "Dernière : ${it.formatRelativeDateTimeFr()}".frTypo() },
                                onClick = { if (!busy) viewModel.createBackup(context) },
                                leadingIcon = androidx.compose.material.icons.Icons.Rounded.Save, accent = 0,
                            )
                            SettingSwitch(autoSnapshotEnabled, "Sauvegarde quotidienne", leadingIcon = androidx.compose.material.icons.Icons.Rounded.Schedule, accent = 2, onChange = viewModel::setAutoSnapshotEnabled)
                        }
                    }

                    item(key = "files") {
                        FinoraGroup(title = "Import et export") {
                            ActionRow(
                                title = "Exporter une sauvegarde",
                                supporting = "Fichier JSON, à garder en lieu sûr",
                                onClick = { exportLauncher.launch(viewModel.suggestedSnapshotFileName()) },
                                leadingIcon = Icons.Rounded.SaveAlt, accent = 2,
                            )
                            ActionRow(title = "Partager une sauvegarde", leadingIcon = Icons.Rounded.Share, accent = 0, onClick = {
                                scope.launch {
                                    viewModel.exportSnapshotForShare(context)
                                        .onSuccess { share(it.uri, it.mimeType) }
                                        .onFailure { snackbarHostState.showSnackbar(EXPORT_FAILED) }
                                }
                            })
                            if (transactionCount > 0) {
                                ActionRow(title = "Exporter en CSV", supporting = "Pour un tableur (Excel, Sheets)", leadingIcon = Icons.Rounded.TableChart, accent = 1, onClick = {
                                    scope.launch {
                                        viewModel.exportCsvFile(context)
                                            .onSuccess { share(it.uri, it.mimeType) }
                                            .onFailure { snackbarHostState.showSnackbar(EXPORT_FAILED) }
                                    }
                                })
                            }
                            ActionRow(
                                title = "Importer un fichier",
                                onClick = { pickedUri = null; open(IMPORT_CHOOSE) },
                                leadingIcon = Icons.Rounded.FileOpen, accent = 2,
                                showDivider = false,
                            )
                        }
                    }

                    item(key = "preferences") {
                        FinoraGroup(title = "Préférences") {
                            ActionRow(
                                title = "Prénom",
                                value = userName?.takeIf { it.isNotBlank() } ?: "Non renseigné",
                                onClick = { step = NAME },
                                leadingIcon = androidx.compose.material.icons.Icons.Rounded.Person, accent = 0,
                            )
                            // Three-way choice, not a switch: "Automatique" follows the phone (the default).
                            Column(
                                Modifier.padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.m),
                                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                            ) {
                                // Same icon column as the rows around it; the choice spans the full width below.
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
                                    com.finora.app.core.ui.IconBubble(androidx.compose.material.icons.Icons.Rounded.Palette, accentKey = 2)
                                    Text("Apparence", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                                FinoraSegmented(
                                    options = listOf(
                                        com.finora.app.data.local.datastore.THEME_SYSTEM,
                                        com.finora.app.data.local.datastore.THEME_LIGHT,
                                        com.finora.app.data.local.datastore.THEME_DARK,
                                    ),
                                    selected = themeMode,
                                    onSelect = viewModel::setThemeMode,
                                    label = {
                                        when (it) {
                                            com.finora.app.data.local.datastore.THEME_LIGHT -> "Clair"
                                            com.finora.app.data.local.datastore.THEME_DARK -> "Sombre"
                                            else -> "Système"
                                        }
                                    },
                                )
                            }
                            GroupDivider()
                            SettingSwitch(
                                notificationsEnabled, "Rappels",
                                supporting = "Paiements à venir et budgets",
                                leadingIcon = androidx.compose.material.icons.Icons.Rounded.Notifications, accent = 1,
                                // Turning reminders on asks for the permission they need (Android 13+).
                                onChange = { on -> viewModel.setNotificationsEnabled(on); if (on && !canPostNotifications) requestPostNotificationsPermission() },
                            )
                        }
                    }

                    item(key = "app") {
                        FinoraGroup(title = "Application") {
                            ActionRow(
                                title = "Rechercher une mise à jour",
                                // Feedback while it looks, and the version in use otherwise.
                                // The version itself is in the footer just below; here only the live state.
                                supporting = if (updateViewModel.state.collectAsState().value is com.finora.app.core.update.UpdateState.Checking) "Recherche…" else null,
                                onClick = updateViewModel::checkNow,
                                leadingIcon = Icons.Rounded.SystemUpdate, accent = 1,
                                showDivider = false,
                            )
                        }
                    }

                    // Destructive last, in the error colour; the flow still asks before replacing data.
                    item(key = "danger") {
                        FinoraGroup {
                            DestructiveRow(
                                title = "Restaurer une sauvegarde",
                                supporting = "Remplace vos données actuelles",
                                icon = Icons.Rounded.SettingsBackupRestore,
                                onClick = {
                                    backups = viewModel.listBackups(context); restorePath = null; pickedUri = null; open(RESTORE_CHOOSE)
                                },
                            )
                        }
                    }

                    item(key = "version") {
                        Text(
                            "Finora · version ${com.finora.app.BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.textTertiary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.gutter),
                        )
                    }
                }
            }
        }
    }

    UpdatePrompt(updateViewModel, autoCheck = false)

    if (showAiConsentDialog) {
        FinoraConfirmDialog(
            title = com.finora.app.core.ai.AiConsentCopy.TITLE.frTypo(),
            body = com.finora.app.core.ai.AiConsentCopy.BODY.frTypo(),
            confirmLabel = com.finora.app.core.ai.AiConsentCopy.ACCEPT,
            dismissLabel = com.finora.app.core.ai.AiConsentCopy.DECLINE,
            destructive = false,
            onConfirm = {
                showAiConsentDialog = false
                viewModel.setAiConsentAccepted(true)
            },
            onDismiss = { showAiConsentDialog = false }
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

/** On/off setting inside a [FinoraGroup]: takes effect at once (no save button). Text aligns with the rows. */
@Composable
private fun SettingSwitch(
    checked: Boolean,
    label: String,
    supporting: String? = null,
    enabled: Boolean = true,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accent: Int = 0,
    onChange: (Boolean) -> Unit,
) = FinoraSwitch(
    checked = checked,
    onCheckedChange = onChange,
    label = label,
    supporting = supporting,
    enabled = enabled,
    leadingIcon = leadingIcon,
    accent = accent,
    modifier = Modifier.padding(horizontal = FinoraSpacing.gutter - FinoraSpacing.s),
)

/** Separator between rows of a group, inset like the [ActionRow] dividers. */
@Composable
private fun GroupDivider() = HorizontalDivider(
    color = MaterialTheme.colorScheme.outlineVariant,
    modifier = Modifier.padding(horizontal = FinoraSpacing.gutter),
)

/** Row for an action that replaces data: error colour, explicit wording, confirmation follows. */
@Composable
private fun DestructiveRow(title: String, supporting: String, icon: ImageVector, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    FinoraRow(onClick = onClick, showDivider = false) {
        Box(Modifier.size(44.dp).background(cs.negativeContainer, FinoraShapes.tag), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = cs.negative, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = cs.negative)
            Text(supporting, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
}

/** File name shown to the user for a picked document. */
private fun displayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()
