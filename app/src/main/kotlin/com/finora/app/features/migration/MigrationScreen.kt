package com.finora.app.features.migration

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.WarningText
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.ConfirmationPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.REPLACE_WARNING
import com.finora.app.features.flow.CHOOSE_FILE
import com.finora.app.features.flow.FILE_QUESTION

private const val PASSWORD_QUESTION = "Quel est le mot de passe ?"
private const val ENTER_PASSWORD = "Entrez le mot de passe"
private const val FILE = 1
private const val PASSWORD = 2
private const val CHECK = 3
private const val DONE = 4

/** Koala import: file, password, check (data replaced, copy kept), confirmation. */
@Composable
fun MigrationScreen(
    viewModel: MigrationViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onSuccess: () -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    var step by rememberSaveable { mutableIntStateOf(FILE) }
    var showError by rememberSaveable(step) { mutableStateOf(false) }
    val password by viewModel.password.collectAsState()
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var selectedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val processing = state is MigrationState.Processing
    val focus = remember { FocusRequester() }
    val fileName = selectedUri?.lastPathSegment?.substringAfterLast('/')

    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) selectedUri = uri
    }

    LaunchedEffect(state) { if (state is MigrationState.Success) step = DONE }
    BackHandler(enabled = !processing) {
        when (step) {
            FILE -> onNavigateBack()
            DONE -> onSuccess()
            else -> step--
        }
    }

    FlowSteps(step) { page ->
        when (page) {
            FILE -> QuestionPage(
                title = FILE_QUESTION,
                error = CHOOSE_FILE.takeIf { showError },
                onBack = onNavigateBack,
                onPrimary = { if (selectedUri == null) showError = true else step = PASSWORD },
            ) {
                FinoraButton(
                    onClick = { filePickerLauncher.launch("*/*") },
                    text = fileName ?: CHOOSE_FILE,
                    variant = FinoraButtonVariant.Secondary,
                )
            }

            PASSWORD -> QuestionPage(
                title = PASSWORD_QUESTION,
                error = ENTER_PASSWORD.takeIf { showError },
                onErrorClick = { focus.requestFocus() },
                onBack = { step = FILE },
                onPrimary = { if (password.isBlank()) showError = true else step = CHECK },
            ) {
                FinoraTextField(
                    value = password,
                    onValueChange = viewModel::setPassword,
                    modifier = Modifier.focusRequester(focus),
                    accessibilityLabel = PASSWORD_QUESTION,
                    errorMessage = ENTER_PASSWORD.takeIf { showError },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        FinoraIconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            icon = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (passwordVisible) "Masquer" else "Afficher",
                        )
                    },
                )
            }

            CHECK -> CheckAnswersPage(
                rows = listOf(
                    SummaryRow("Fichier", fileName.orEmpty(), onChange = { step = FILE }),
                    SummaryRow("Mot de passe", "••••••", onChange = { step = PASSWORD }),
                ),
                onBack = { step = PASSWORD },
                primaryLabel = "Importer",
                primaryEnabled = !processing,
                primaryVariant = FinoraButtonVariant.Warning,
                errors = listOfNotNull((state as? MigrationState.Error)?.let { it.message to { step = PASSWORD } }),
                onPrimary = {
                    // The password is dropped after each attempt: ask for it again.
                    if (password.isBlank()) step = PASSWORD else selectedUri?.let { viewModel.migrate(it, password) }
                },
            ) {
                WarningText(REPLACE_WARNING)
            }

            else -> ConfirmationPage(title = "Import terminé", body = null, onDone = onSuccess, doneLabel = "Continuer")
        }
    }
}
