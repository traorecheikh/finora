package com.finora.app.features.flow

import androidx.compose.foundation.layout.offset
import com.finora.app.core.ui.focusOnAppear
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
import com.finora.app.core.ui.FinoraProgressBar
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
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
const val REPLACE_WARNING = "Vos données actuelles seront remplacées. Une copie est faite avant."

/** Deadline answer in months from today; 0 means no date. */
fun inMonthsLabel(months: Int) = if (months == 0) "Pas de date" else "Dans $months mois"

/** "Dans 6 mois, en juin 2027": the relative choice plus the month it lands in. */
fun inMonthsWithDateLabel(months: Int, today: com.finora.app.core.time.LocalDate = com.finora.app.core.time.LocalDate.now()): String =
    if (months == 0) "Pas de date"
    else "Dans $months mois, en " + com.finora.app.core.time.DateTimeFormatter.ofPattern("MMMM yyyy", com.finora.app.core.compat.Locale.FRENCH).format(today.plusMonths(months.toLong()))

/** Saved amount out of a target: 12 500 FCFA sur 50 000 FCFA. */
fun progressLabel(current: Long, target: Long) = "${current.formatFcfaFr()} sur ${target.formatFcfaFr()}"

/**
 * Pages of a one-question-per-page flow (GOV.UK). Moving to a higher [step] slides the new
 * page in from the right, a lower one from the left: fade + 24dp slide, ease-out, 250 ms in /
 * 200 ms out, same as pushed screens. Fades only (150 ms) under reduced motion.
 */
@Composable
fun FlowSteps(
    step: Int,
    modifier: Modifier = Modifier,
    /** Name, icon and section colour: question pages get a coloured header panel. */
    style: com.finora.app.core.ui.FlowStyle? = null,
    /** Number of question steps (steps 1..[total] show "2 sur 4"; later pages show nothing). */
    total: Int? = null,
    content: @Composable (Int) -> Unit,
) {
  androidx.compose.runtime.CompositionLocalProvider(com.finora.app.core.ui.LocalFlowStyle provides style) {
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
    ) { page ->
        androidx.compose.runtime.CompositionLocalProvider(
            com.finora.app.core.ui.LocalFlowProgress provides total?.let { com.finora.app.core.ui.FlowProgress(page, it) },
        ) { content(page) }
    }
  }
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
        // Same geometry as QuestionPage so moving between the two kinds of page never shifts.
        if (title == null && onBack != null) FinoraBackLink(onClick = onBack, modifier = Modifier.padding(horizontal = FinoraSpacing.m), enabled = backEnabled)
        if (title != null) {
            // Title in the reading area, content from mid-screen down (see ThumbZoneColumn).
            com.finora.app.core.ui.ThumbZoneColumn(
                Modifier.weight(1f),
                header = { com.finora.app.core.ui.FlowHeader(title = title, onBack = onBack, backEnabled = backEnabled) },
            ) {
                ErrorSummary(errors)
                content()
            }
        } else {
            // No title (confirmation): the panel itself is the header, at the top.
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.l),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l),
            ) {
                ErrorSummary(errors)
                content()
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.m)) {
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

/** Last page of a flow: the confirmation panel, then one button to leave. */
@Composable
fun ConfirmationPage(
    title: String,
    body: String?,
    onDone: () -> Unit,
    doneLabel: String = "Terminé",
    /** "What happens next", in one or two calm sentences under the panel. */
    next: String? = null,
) {
    FlowPage(title = null, onBack = null, primaryLabel = doneLabel, onPrimary = onDone) {
        ConfirmationPanel(title = title, body = body)
        if (next != null) {
            Text(
                next.frTypo(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = FinoraSpacing.l),
            )
        }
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
        // The step's only input: focused with the keyboard up, no extra tap.
        modifier = modifier.focusOnAppear(),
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
 * Progress bar kept for the screens that still call it: now the shared [FinoraProgressBar]
 * (rounded, 8dp, eased fill, red when [over]). Pair it with text ([progressLabel]), never alone.
 * New code should call [FinoraProgressBar] directly.
 */
@Composable
fun ThinProgressBar(fraction: Float, modifier: Modifier = Modifier, over: Boolean = false) {
    FinoraProgressBar(
        progress = fraction,
        modifier = modifier,
        tone = if (over) FinoraTone.Negative else FinoraTone.Neutral,
    )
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
    val haptics = rememberFinoraHaptics()
    val submit = {
        val day = text.toIntOrNull()?.takeIf { it in 1..maxDay }
        if (day != null) onSave(day) else { showError = true; haptics.reject() }
    }
    QuestionPage(
        title = title,
        // Month-end pay is common: say plainly that 31 works in every month.
        // Say what the day is for: people asked why the app wants it.
        hint = if (maxDay == 31) "Entre 1 et 31. Ce jour-là, vos budgets repartent à zéro et le montant « Disponible aujourd'hui » est recalculé jusqu'à la paie suivante. Payé en fin de mois ? Indiquez 31.".frTypo() else "Entre 1 et $maxDay",
        error = error,
        onErrorClick = { focus.requestFocus() },
        onBack = onBack,
        primaryLabel = primaryLabel,
        onPrimary = submit,
    ) {
        FinoraTextField(
            value = text,
            // Clear the error as soon as the answer becomes valid, not only on the next press.
            onValueChange = { v ->
                text = v.filter(Char::isDigit).take(2)
                if (showError && text.toIntOrNull()?.let { it in 1..maxDay } == true) showError = false
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.focusRequester(focus).focusOnAppear(),
            accessibilityLabel = title,
            errorMessage = error,
        )
        // The answer made concrete: "Prochaine paie : jeudi 25 décembre" (month-end clamped).
        val day = text.toIntOrNull()?.takeIf { it in 1..maxDay }
        if (day != null && maxDay == 31) {
            val today = com.finora.app.core.time.LocalDate.now()
            fun on(m: com.finora.app.core.time.YearMonth) = m.atDay(minOf(day, m.lengthOfMonth()))
            val thisMonth = on(com.finora.app.core.time.YearMonth.from(today))
            val next = if (thisMonth.isBefore(today)) on(com.finora.app.core.time.YearMonth.from(today).plusMonths(1)) else thisMonth
            val label = if (next == today) "aujourd'hui"
            else com.finora.app.core.time.DateTimeFormatter.ofPattern("EEEE d MMMM", com.finora.app.core.compat.Locale.FRENCH).format(next)
            Text(
                "Prochaine paie : $label".frTypo(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = FinoraSpacing.s),
            )
        }
    }
}
