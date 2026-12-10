package com.finora.app.core.update

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.ui.theme.FinoraShapes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    /** Shown by the manual check in Réglages only. */
    data object UpToDate : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val release: AppRelease, val progress: Float) : UpdateState
    /** Android needs the "install unknown apps" permission first. */
    data class NeedsPermission(val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updater: AppUpdater,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** Automatic check: at most every [CHECK_INTERVAL_MS], silent on errors, skips "Plus tard" versions. */
    fun checkAutomatically() {
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) return
        viewModelScope.launch {
            val release = updater.check().getOrNull() ?: return@launch
            prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
            if (release.version == prefs.getString(KEY_SKIPPED, null)) return@launch
            _state.value = UpdateState.Available(release)
        }
    }

    /** Manual check from Réglages: always runs and reports the result. */
    fun checkNow() {
        _state.value = UpdateState.Checking
        viewModelScope.launch {
            _state.value = updater.check().fold(
                onSuccess = { it?.let(UpdateState::Available) ?: UpdateState.UpToDate },
                onFailure = { UpdateState.Failed("Vérifiez votre connexion, puis réessayez.") },
            )
        }
    }

    fun later() {
        (state.value as? UpdateState.Available)?.let { prefs.edit().putString(KEY_SKIPPED, it.release.version).apply() }
        _state.value = UpdateState.Idle
    }

    fun dismiss() {
        _state.value = UpdateState.Idle
    }

    fun install() {
        val release = (state.value as? UpdateState.Available)?.release ?: return
        _state.value = UpdateState.Downloading(release, 0f)
        viewModelScope.launch {
            updater.download(release) { p -> _state.value = UpdateState.Downloading(release, p) }
                .onSuccess { openInstaller(it) }
                .onFailure { _state.value = UpdateState.Failed("Téléchargement impossible. Réessayez plus tard.") }
        }
    }

    /** Called when the app comes back from the permission screen. */
    fun retryAfterPermission() {
        val apk = (state.value as? UpdateState.NeedsPermission)?.apk ?: return
        if (updater.canInstall()) openInstaller(apk)
    }

    fun openPermissionSettings() = context.startActivity(updater.permissionIntent())

    private fun openInstaller(apk: File) {
        if (!updater.canInstall()) {
            _state.value = UpdateState.NeedsPermission(apk)
            return
        }
        _state.value = UpdateState.Idle
        context.startActivity(updater.installIntent(apk))
    }

    private companion object {
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_SKIPPED = "skipped_version"
        const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    }
}

/** Dialogs for every update state; put it once at the root. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun UpdatePrompt(viewModel: UpdateViewModel, autoCheck: Boolean) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(autoCheck) { if (autoCheck) viewModel.checkAutomatically() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) viewModel.retryAfterPermission() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when (val s = state) {
        is UpdateState.Available -> FinoraConfirmDialog(
            title = "Mise à jour ${s.release.version}",
            body = s.release.notes.take(600).ifBlank { "Une nouvelle version de Finora est prête." },
            confirmLabel = "Mettre à jour",
            dismissLabel = "Plus tard",
            onConfirm = viewModel::install,
            onDismiss = viewModel::later,
            destructive = false,
        )
        // A sheet like every other update state (not a centred dialog on the canvas colour), with the
        // app's own progress bar; it cannot be swiped away while the file arrives.
        is UpdateState.Downloading -> androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = {},
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden },
            ),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = com.finora.app.ui.theme.FinoraSpacing.gutter).padding(bottom = com.finora.app.ui.theme.FinoraSpacing.xl),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(com.finora.app.ui.theme.FinoraSpacing.m),
            ) {
                Text("Téléchargement de la mise à jour", style = MaterialTheme.typography.titleLarge)
                com.finora.app.core.ui.FinoraProgressBar(progress = s.progress)
                Text(
                    "${(s.progress * 100).toInt()}\u202F% · Finora s'installera ensuite, vos données restent en place.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        is UpdateState.NeedsPermission -> FinoraConfirmDialog(
            title = "Autoriser la mise à jour ?",
            body = "Android demande d'autoriser Finora à installer ses mises à jour. Activez l'option, puis revenez.",
            confirmLabel = "Ouvrir les réglages",
            onConfirm = viewModel::openPermissionSettings,
            onDismiss = viewModel::dismiss,
            destructive = false,
        )
        is UpdateState.UpToDate -> FinoraConfirmDialog(
            title = "Finora est à jour",
            // Which version, so the answer is checkable.
            body = "Vous avez la dernière version (${com.finora.app.BuildConfig.VERSION_NAME}).",
            confirmLabel = "OK",
            onConfirm = viewModel::dismiss,
            onDismiss = viewModel::dismiss,
            destructive = false,
            showDismiss = false,
        )
        is UpdateState.Failed -> FinoraConfirmDialog(
            title = "Vérification impossible",
            body = s.message,
            // A way forward, not just "OK".
            confirmLabel = "Réessayer",
            onConfirm = viewModel::checkNow,
            onDismiss = viewModel::dismiss,
            destructive = false,
            dismissLabel = "Fermer",
        )
        UpdateState.Idle, UpdateState.Checking -> Unit
    }
}
