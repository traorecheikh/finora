package com.finora.app.features.settings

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.ActionRow
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraCheckbox
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.WarningText
import com.finora.app.core.ui.formatDateTimeFr
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.ConfirmationPage
import com.finora.app.features.flow.FlowPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.CHOOSE_ANSWER
import com.finora.app.features.flow.CHOOSE_FILE
import com.finora.app.features.flow.FILE_QUESTION
import com.finora.app.features.flow.KOALA_IMPORT
import com.finora.app.features.flow.PaydayQuestion
import com.finora.app.features.flow.REPLACE_WARNING
import com.finora.app.features.wave.WaveSettingsSheet
import com.finora.app.features.wave.isWaveListenerEnabled
import com.finora.app.features.wave.openNotificationListenerSettings
import com.finora.app.ui.theme.FinoraSpacing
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
    onNavigateToWaveInbox: () -> Unit = {},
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
    val transactionCount by viewModel.transactionCount.collectAsState()
    val paydayDay by viewModel.paydayDay.collectAsState()
    val lastBackupEpochMs by viewModel.lastBackupEpochMs.collectAsState()
    val autoSnapshotEnabled by viewModel.autoSnapshotEnabled.collectAsState()
    val backupState by viewModel.backupState.collectAsState()
    val wavePendingCount by viewModel.wavePendingCount.collectAsState()
    val waveAcceptedCount by viewModel.waveAcceptedCount.collectAsState()
    val waveConnected = isWaveListenerEnabled(context)
    val lockAvailable = remember { viewModel.isDeviceLockAvailable() }
    val busy = backupState is BackupUiState.Working

    var step by rememberSaveable { mutableIntStateOf(MAIN) }
    var showAiConsentDialog by rememberSaveable { mutableStateOf(false) }
    var showWaveSheet by rememberSaveable { mutableStateOf(false) }
    var backups by remember { mutableStateOf(viewModel.listBackups(context)) }
    // Restore: path of a backup file, or OTHER_FILE with [pickedUri]. Import: [pickedUri].
    var restorePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var flowError by rememberSaveable { mutableStateOf<String?>(null) }
    var doneMessage by rememberSaveable { mutableStateOf("") }

    fun open(page: Int) { flowError = null; step = page }

    // Result of an operation: inside a flow it ends the flow, otherwise a snackbar.
    LaunchedEffect(backupState) {
        val (ok, message) = when (val s = backupState) {
            is BackupUiState.Done -> true to s.message
            is BackupUiState.Failed -> false to s.message
            else -> return@LaunchedEffect
        }
        backups = viewModel.listBackups(context)
        viewModel.consumeBackupState()
        when {
            step != RESTORE_CHECK && step != IMPORT_CHECK -> snackbarHostState.showSnackbar(message)
            ok -> { doneMessage = message.trimEnd('.'); step = DONE }
            else -> flowError = message
        }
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

    FlowSteps(step) { page ->
        when (page) {
            LOCK_DELAY -> {
                var minutes by rememberSaveable { mutableIntStateOf(appLockTimeoutMinutes) }
                QuestionPage(
                    title = "Quel délai ?",
                    onBack = { step = MAIN },
                    primaryLabel = SAVE,
                    onPrimary = { viewModel.setAppLockTimeoutMinutes(minutes); step = MAIN },
                ) {
                    RadioGroup(options = listOf(1, 5, 15, 30), selected = minutes, onSelect = { minutes = it }, optionLabel = { "$it min" })
                }
            }

            PAYDAY -> PaydayQuestion(paydayDay.toString(), 31, onBack = { step = MAIN }, primaryLabel = SAVE, onSave = { viewModel.setPaydayDay(it); step = MAIN })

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
                    if (flowError == null) step = RESTORE_CHECK
                },
            ) {
                RadioGroup(
                    options = backups.map { it.path } + OTHER_FILE,
                    selected = restorePath,
                    onSelect = { restorePath = it },
                    optionLabel = { path -> if (path == OTHER_FILE) "Autre fichier" else File(path).lastModified().formatDateTimeFr() },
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
                title = "$RESTORE ?",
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
                    restorePath?.takeIf { it != OTHER_FILE }?.let { File(it).lastModified().formatDateTimeFr() }
                        ?: pickedUri?.let { displayName(context, it) }.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                )
                WarningText(REPLACE_WARNING)
            }

            IMPORT_CHOOSE -> QuestionPage(
                title = FILE_QUESTION,
                error = flowError,
                onBack = { step = MAIN },
                onPrimary = { if (pickedUri == null) flowError = CHOOSE_FILE else open(IMPORT_CHECK) },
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
                snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
                topBar = { FinoraTopBar(title = "Réglages", onBack = onNavigateBack) }
            ) { padding ->
                LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = FinoraSpacing.xl)) {
                    item { Heading("Sécurité") }
                    item {
                        Check(
                            checked = appLockEnabled && lockAvailable,
                            label = "Verrouiller l'application",
                            hint = if (lockAvailable) null else "Code du téléphone requis",
                            onChange = { if (lockAvailable) viewModel.setAppLockEnabled(it) },
                        )
                    }
                    if (appLockEnabled && lockAvailable) item {
                        ActionRow(title = "Délai", value = "$appLockTimeoutMinutes min", onClick = { step = LOCK_DELAY })
                    }
                    item {
                        Check(aiConsentAccepted, "Assistant IA") { enable ->
                            if (enable) showAiConsentDialog = true else viewModel.setAiConsentAccepted(false)
                        }
                    }

                    item { Heading("Données") }
                    item { ActionRow(title = "Budgets", onClick = onNavigateToBudgets) }
                    item { ActionRow(title = "Catégories", onClick = onNavigateToCategories) }
                    item { ActionRow(title = "Paiements récurrents", onClick = onNavigateToRecurringRules) }
                    item { ActionRow(title = "Jour de paie", value = "Le $paydayDay", onClick = { step = PAYDAY }) }
                    item {
                        ActionRow(
                            title = "Sauvegarder maintenant",
                            supporting = lastBackupEpochMs?.formatDateTimeFr(),
                            onClick = { if (!busy) viewModel.createBackup(context) },
                        )
                    }
                    item { Check(autoSnapshotEnabled, "Sauvegarde quotidienne", onChange = viewModel::setAutoSnapshotEnabled) }
                    item {
                        ActionRow(title = RESTORE, onClick = {
                            backups = viewModel.listBackups(context); restorePath = null; pickedUri = null; open(RESTORE_CHOOSE)
                        })
                    }
                    item { ActionRow(title = "Exporter", onClick = { exportLauncher.launch(viewModel.suggestedSnapshotFileName()) }) }
                    item {
                        ActionRow(title = "Partager", onClick = {
                            scope.launch {
                                viewModel.exportSnapshotForShare(context)
                                    .onSuccess { share(it.uri, it.mimeType) }
                                    .onFailure { snackbarHostState.showSnackbar(EXPORT_FAILED) }
                            }
                        })
                    }
                    item { ActionRow(title = "Importer un fichier", onClick = { pickedUri = null; open(IMPORT_CHOOSE) }) }
                    if (transactionCount > 0) item {
                        ActionRow(title = "Export CSV", onClick = {
                            scope.launch {
                                viewModel.exportCsvFile(context)
                                    .onSuccess { share(it.uri, it.mimeType) }
                                    .onFailure { snackbarHostState.showSnackbar(EXPORT_FAILED) }
                            }
                        })
                    }
                    item { ActionRow(title = KOALA_IMPORT, onClick = onNavigateToMigration) }

                    item { Heading("Wave") }
                    item {
                        ActionRow(
                            title = "Connexion",
                            value = if (waveConnected) "Connecté" else "Non connecté",
                            supporting = if (wavePendingCount > 0) "$wavePendingCount en attente" else null,
                            onClick = { showWaveSheet = true; requestPostNotificationsPermission() },
                        )
                    }

                    item { Heading("Apparence") }
                    item { Check(isDarkMode, "Thème sombre", onChange = viewModel::setDarkMode) }
                    item { Check(notificationsEnabled, "Rappels", onChange = viewModel::setNotificationsEnabled) }

                    item { Heading("Application") }
                    item {
                        ActionRow(
                            title = "Rechercher une mise à jour",
                            value = "Version ${com.finora.app.BuildConfig.VERSION_NAME}",
                            onClick = updateViewModel::checkNow,
                        )
                    }
                }
            }
        }
    }

    UpdatePrompt(updateViewModel, autoCheck = false)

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
private fun Heading(text: String) = SectionHeading(text, Modifier.padding(horizontal = FinoraSpacing.m))

/** On/off setting: takes effect at once (no save button). */
@Composable
private fun Check(checked: Boolean, label: String, hint: String? = null, onChange: (Boolean) -> Unit) =
    FinoraCheckbox(checked, onChange, label, Modifier.padding(horizontal = FinoraSpacing.s), hint)

/** File name shown to the user for a picked document. */
private fun displayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()
