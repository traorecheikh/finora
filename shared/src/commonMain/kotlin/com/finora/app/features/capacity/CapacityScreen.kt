package com.finora.app.features.capacity

import com.finora.app.core.compat.format

import org.koin.compose.viewmodel.koinViewModel
import com.finora.app.core.ui.floorThousand
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraProgressBar
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.StatusDot
import com.finora.app.core.ui.WarningText
import com.finora.app.core.ui.frTypo
import com.finora.app.domain.usecase.capacity.PurchasingPower
import com.finora.app.domain.usecase.capacity.PurchasingPower.Verdict
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.tabular
import kotlin.math.roundToInt

/**
 * "Ce que je peux financer": one answer first (what is left each month and the verdict against
 * the 30 % rule), then the monthly breakdown, the loan that fits, money lent and borrowed, and a
 * what-if simulator (pay rise, car instead of chauffeur, a loan).
 */
@Composable
fun CapacityScreen(
    onNavigateBack: () -> Unit,
    viewModel: CapacityViewModel = koinViewModel(),
    onNavigateToRecurring: () -> Unit = {},
) {
    val s by viewModel.uiState.collectAsState()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = { FinoraTopBar(title = "Ce que je peux financer", onBack = onNavigateBack) },
    ) { padding ->
        val b = s.budget
        if (!s.isLoaded || b == null) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        if (b.income <= 0L) {
            // Without an income every figure here would be a negative non-answer: say what unlocks it.
            com.finora.app.core.ui.FinoraEmptyState(
                accent = 1,
                icon = androidx.compose.material.icons.Icons.Rounded.Repeat,
                title = "Ajoutez vos revenus",
                body = "Enregistrez votre salaire en paiement récurrent : Finora pourra alors calculer ce que vous pouvez financer.".frTypo(),
                actionLabel = "Paiements récurrents",
                onAction = onNavigateToRecurring,
                modifier = Modifier.padding(padding).fillMaxSize(),
            )
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FinoraSpacing.gutter)
                .padding(top = FinoraSpacing.s, bottom = FinoraSpacing.xxl),
        ) {
            // The answer.
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text("Il vous reste chaque mois", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(
                    b.free,
                    style = MaterialTheme.typography.displayMedium,
                    tone = if (b.free < 0) FinoraTone.Negative else FinoraTone.Neutral,
                    signed = b.free < 0,
                )
            }
            FinoraCard(Modifier.padding(top = FinoraSpacing.m)) { VerdictBlock(b) }

            SectionHeading("Par mois")
            FinoraCard {
                Line("Revenu", b.income)
                Line("Charges fixes", -b.fixedCharges)
                Line("Crédits", -b.loanRepayments)
                Line("Dépenses courantes", -b.dailySpending)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Line("Reste chaque mois", b.free, strong = true)
            }

            SectionHeading("Ce que vous pouvez emprunter")
            if (b.roomForNewLoan <= 0L) {
                // The real figure, not a fixed "30 %": at 42 % saying "déjà à 30 %" would be untrue.
                val pct = (b.debtRatio * 100).roundToInt()
                WarningText("Aucun nouveau crédit : vos crédits prennent déjà $pct % de votre revenu (max 30 %).".frTypo())
            } else {
                FinoraCard(tone = FinoraCardTone.Sage) {
                    // Estimates, rounded down to the thousand: "5 679 984" claims a precision a
                    // bank never gives, and rounding down never promises more than is possible.
                    Line("Mensualité de crédit possible", b.roomForNewLoan.floorThousand())
                    Line("Prêt sur ${s.input.months} mois${rateLabel(s.input.rate)}", s.maxLoan.floorThousand())
                }
            }

            // Only the sides that exist; nothing at all, no section (as in the Bilan).
            if (s.iOwe > 0L || s.owedToMe > 0L) {
                SectionHeading("Prêts et emprunts")
                FinoraCard(tone = FinoraCardTone.Lilac) {
                    if (s.iOwe > 0L) Line("Je dois", s.iOwe)
                    if (s.owedToMe > 0L) Line("On me doit", s.owedToMe)
                }
            }

            SectionHeading("Et si…", actionLabel = if (s.input.isEmpty) null else "Effacer", onAction = viewModel::reset)
            Simulator(s, viewModel)
        }
    }
}

/**
 * Verdict: a dot and word (never colour alone), the one-sentence reason, then the loan ratio as
 * a bar against the 30 % ceiling with the value in words.
 */
@Composable
private fun ColumnScope.VerdictBlock(b: PurchasingPower.Budget) {
    val ratio = (b.debtRatio * 100).roundToInt()
    val tone = when (b.verdict) {
        Verdict.HEALTHY -> FinoraTone.Positive
        Verdict.TIGHT -> FinoraTone.Neutral
        Verdict.RISKY -> FinoraTone.Negative
    }
    StatusDot(b.verdict.label, tone)
    Text(b.reason.frTypo(), style = MaterialTheme.typography.bodyLarge)
    val ceiling = PurchasingPower.MAX_DEBT_RATIO.toFloat()
    FinoraProgressBar(
        progress = (b.debtRatio.toFloat() / ceiling),
        // Same colour as the verdict dot above it: green while healthy.
        tone = tone,
        modifier = Modifier.padding(top = FinoraSpacing.xs),
    )
    Text(
        "Crédits : $ratio % du revenu (max 30 %)".frTypo(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Simulator(s: CapacityUiState, vm: CapacityViewModel) {
    val i = s.input
    val focus = LocalFocusManager.current
    val next = { focus.moveFocus(FocusDirection.Next); Unit }
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
        FinoraAmountField(i.income, { v -> vm.edit { it.copy(income = v) } }, label = "Nouveau revenu", error = null, hint = "Après une augmentation", imeAction = ImeAction.Next, onImeAction = next)
        FinoraAmountField(i.extraCharges, { v -> vm.edit { it.copy(extraCharges = v) } }, label = "Charges en plus par mois", error = null, hint = "Carburant, assurance…", imeAction = ImeAction.Next, onImeAction = next)
        FinoraAmountField(i.removedCharges, { v -> vm.edit { it.copy(removedCharges = v) } }, label = "Charges en moins par mois", error = null, hint = "Chauffeur, Yango…", imeAction = ImeAction.Next, onImeAction = next)
        FinoraAmountField(i.loanAmount, { v -> vm.edit { it.copy(loanAmount = v) } }, label = "Montant du prêt", error = null, imeAction = ImeAction.Next, onImeAction = next)
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m), verticalAlignment = Alignment.Bottom) {
            FinoraTextField(
                value = i.loanMonths,
                onValueChange = { v -> vm.edit { it.copy(loanMonths = v.filter(Char::isDigit).take(3)) } },
                label = "Durée (mois)",
                placeholder = "${ScenarioInput.DEFAULT_MONTHS}",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { next() }),
                textStyle = MaterialTheme.typography.bodyLarge.tabular.copy(color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.weight(1f),
            )
            FinoraTextField(
                value = i.loanRate,
                onValueChange = { v -> vm.edit { it.copy(loanRate = v.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(5)) } },
                label = "Taux (% par an)",
                placeholder = "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                textStyle = MaterialTheme.typography.bodyLarge.tabular.copy(color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.weight(1f),
            )
        }
    }

    val after = s.after ?: return
    val before = s.budget ?: return
    SectionHeading("Résultat")
    FinoraCard {
        if (s.loanRepayment > 0) Line("Mensualité du prêt", s.loanRepayment)
        Line("Reste chaque mois", after.free, strong = true)
        Line("Différence", after.free - before.free, signedDiff = true)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = FinoraSpacing.xs))
        VerdictBlock(after)
    }
}

/** Label (wraps) and tabular amount. Neutral amounts take the surface's ink so tinted cards stay legible. */
@Composable
private fun Line(label: String, amount: Long, strong: Boolean = false, signedDiff: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.xs).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
    ) {
        Text(
            label,
            style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).then(if (strong) Modifier.semantics { heading() } else Modifier),
        )
        val tone = when {
            signedDiff && amount > 0 -> FinoraTone.Positive
            amount < 0 -> FinoraTone.Negative
            else -> FinoraTone.Neutral
        }
        MoneyText(
            amount,
            tone = tone,
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
            signed = amount < 0 || (signedDiff && amount != 0L),
            color = if (tone == FinoraTone.Neutral) LocalContentColor.current else Color.Unspecified,
            textAlign = TextAlign.End,
        )
    }
}

/** " à 5 %" or " à 5,5 %": no trailing ",0", narrow space before the sign. */
private fun rateLabel(rate: Double): String = if (rate > 0) {
    val text = "%.1f".format(com.finora.app.core.compat.Locale.FRENCH, rate).removeSuffix(",0")
    " à $text\u202F%"
} else ", sans intérêt"

