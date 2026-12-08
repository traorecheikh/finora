package com.finora.app.features.flow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import com.finora.app.ui.theme.surfacePressed
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.FCFA_GROUP_SEPARATOR
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.groupFcfaDigits
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.QuestionPage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.finora.app.core.ui.sanitizeAmountInput
import com.finora.app.ui.theme.tabular
import com.finora.app.core.ui.ConfirmationPanel
import com.finora.app.core.ui.ErrorSummary
import com.finora.app.core.ui.FinoraBackLink
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.SummaryList
import com.finora.app.core.ui.SummaryRow
import com.finora.app.ui.theme.FinoraDuration
import com.finora.app.ui.theme.FinoraEasing
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.LocalReducedMotion

// Copy shared by the flows (one source per sentence).
const val ENTER_AMOUNT = "Entrez un montant"
const val ENTER_NAME = "Entrez un nom"
const val CHOOSE_ANSWER = "Choisissez une réponse"
const val CHOOSE_FILE = "Choisissez un fichier"
const val AMOUNT_QUESTION = "Quel montant ?"
const val WHEN_QUESTION = "Pour quand ?"
const val FILE_QUESTION = "Quel fichier importer ?"
const val KOALA_IMPORT = "Importer depuis Koala"
const val REPLACE_WARNING = "Vos données actuelles seront remplacées. Une copie est faite avant."

/** Deadline answer in months from today; 0 means no date. */
fun inMonthsLabel(months: Int) = if (months == 0) "Pas de date" else "Dans $months mois"

/** Saved amount out of a target: 12 500 FCFA sur 50 000 FCFA. */
fun progressLabel(current: Long, target: Long) = "${current.formatFcfaFr()} sur ${target.formatFcfaFr()}"

/**
 * Pages of a one-question-per-page flow (GOV.UK). Moving to a higher [step] slides the new
 * page in from the right, a lower one from the left: fade + 24dp slide, ease-out, 250 ms in /
 * 200 ms out, same as pushed screens. Fades only (150 ms) under reduced motion.
 */
@Composable
fun FlowSteps(step: Int, modifier: Modifier = Modifier, content: @Composable (Int) -> Unit) {
    val reduced = LocalReducedMotion.current
    val slide = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedContent(
        targetState = step,
        modifier = modifier,
        transitionSpec = {
            if (reduced) {
                fadeIn(tween(FinoraDuration.REDUCED_FADE)) togetherWith fadeOut(tween(FinoraDuration.REDUCED_FADE))
            } else {
                val dir = if (targetState > initialState) 1 else -1
                (fadeIn(tween(FinoraDuration.PAGE, easing = FinoraEasing.Out)) +
                    slideInHorizontally(tween(FinoraDuration.PAGE, easing = FinoraEasing.Out)) { dir * slide }) togetherWith
                    (fadeOut(tween(FinoraDuration.PAGE_EXIT, easing = FinoraEasing.Out)) +
                        slideOutHorizontally(tween(FinoraDuration.PAGE_EXIT, easing = FinoraEasing.Out)) { -dir * slide })
            }
        },
        label = "flowStep",
    ) { content(it) }
}

/**
 * Free-form flow page laid out like QuestionPage (back link, scrolling body, button pinned
 * above the keyboard) for pages that are not a single field: check answers, warnings,
 * confirmation. [title] is the H1. [primaryVariant] Warning for destructive actions.
 */
@Composable
fun FlowPage(
    title: String?,
    onBack: (() -> Unit)?,
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    primaryVariant: FinoraButtonVariant = FinoraButtonVariant.Primary,
    primaryEnabled: Boolean = true,
    errors: List<Pair<String, () -> Unit>> = emptyList(),
    backEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
    ) {
        if (onBack != null) FinoraBackLink(onClick = onBack, modifier = Modifier.padding(horizontal = FinoraSpacing.s), enabled = backEnabled)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(FinoraSpacing.m),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l),
        ) {
            ErrorSummary(errors)
            if (title != null) {
                Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            }
            content()
        }
        Box(Modifier.fillMaxWidth().padding(FinoraSpacing.m)) {
            FinoraButton(onClick = onPrimary, text = primaryLabel, variant = primaryVariant, enabled = primaryEnabled)
        }
    }
}

/** Check answers page: summary with change links, then the saving button. */
@Composable
fun CheckAnswersPage(
    rows: List<SummaryRow>,
    onBack: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    primaryEnabled: Boolean = true,
    primaryVariant: FinoraButtonVariant = FinoraButtonVariant.Primary,
    errors: List<Pair<String, () -> Unit>> = emptyList(),
    backEnabled: Boolean = true,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    FlowPage(
        title = "Vérifiez vos réponses",
        onBack = onBack,
        primaryLabel = primaryLabel,
        onPrimary = onPrimary,
        primaryEnabled = primaryEnabled,
        primaryVariant = primaryVariant,
        errors = errors,
        backEnabled = backEnabled,
    ) {
        SummaryList(rows)
        extra()
    }
}

/** Last page of a flow: green-free ink confirmation panel, then one button to leave. */
@Composable
fun ConfirmationPage(title: String, body: String?, onDone: () -> Unit, doneLabel: String = "Terminé") {
    FlowPage(title = null, onBack = null, primaryLabel = doneLabel, onPrimary = onDone) {
        ConfirmationPanel(title = title, body = body)
    }
}

/**
 * Amount input for a QuestionPage: the page title is the label, so none is drawn here.
 * Same behaviour as FinoraAmountField (digits only, grouped by thousands, FCFA suffix). Errors
 * are shown by the QuestionPage.
 */
@Composable
fun QuestionAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    allowNegative: Boolean = false,
    onDone: () -> Unit = {},
    accessibilityLabel: String? = null,
    errorMessage: String? = null,
) {
    FinoraTextField(
        value = value,
        onValueChange = { onValueChange(sanitizeAmountInput(it, allowNegative)) },
        modifier = modifier,
        accessibilityLabel = accessibilityLabel,
        errorMessage = errorMessage,
        trailingIcon = {
            Text("FCFA", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        visualTransformation = GroupedDigits,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        textStyle = MaterialTheme.typography.bodyLarge.tabular.copy(color = MaterialTheme.colorScheme.onSurface),
    )
}

private object GroupedDigits : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val out = groupFcfaDigits(text.text)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                var seen = 0
                var i = 0
                while (seen < offset && i < out.length) {
                    if (out[i] != FCFA_GROUP_SEPARATOR) seen++
                    i++
                }
                return i
            }

            override fun transformedToOriginal(offset: Int): Int =
                out.take(offset.coerceAtMost(out.length)).count { it != FCFA_GROUP_SEPARATOR }
        }
        return TransformedText(AnnotatedString(out), mapping)
    }
}

/** Error summary entry whose link moves focus to the field. */
fun errorLink(message: String, focus: androidx.compose.ui.focus.FocusRequester): Pair<String, () -> Unit> =
    message to { focus.requestFocus() }

/**
 * Thin progress bar (4dp): ink fill on a pressed-grey track, square ends. [fraction] 0..1.
 * Static: it does not animate. Pair it with text ([progressLabel]), never alone.
 */
@Composable
fun ThinProgressBar(fraction: Float, modifier: Modifier = Modifier, over: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .height(com.finora.app.ui.theme.FinoraBorder.bar)
            .background(cs.surfacePressed),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(if (over) cs.error else cs.primary),
        )
    }
}

/**
 * Payday question (onboarding and settings). Accepts 1 to [maxDay]; validated on press.
 */
@Composable
fun PaydayQuestion(initial: String, maxDay: Int, onBack: (() -> Unit)?, primaryLabel: String, onSave: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    var showError by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val title = "Quel jour êtes-vous payé ?"
    val error = "Entrez un jour entre 1 et $maxDay".takeIf { showError }
    QuestionPage(
        title = title,
        hint = "Entre 1 et $maxDay",
        error = error,
        onErrorClick = { focus.requestFocus() },
        onBack = onBack,
        primaryLabel = primaryLabel,
        onPrimary = { text.toIntOrNull()?.takeIf { it in 1..maxDay }?.let(onSave) ?: run { showError = true } },
    ) {
        FinoraTextField(
            value = text,
            onValueChange = { text = it.filter(Char::isDigit).take(2) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            modifier = Modifier.focusRequester(focus),
            accessibilityLabel = title,
            errorMessage = error,
        )
    }
}
