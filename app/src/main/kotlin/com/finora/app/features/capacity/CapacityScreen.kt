package com.finora.app.features.capacity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.InsetText
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.WarningText
import com.finora.app.domain.usecase.capacity.PurchasingPower
import com.finora.app.domain.usecase.capacity.PurchasingPower.Verdict
import com.finora.app.ui.theme.FinoraSpacing
import kotlin.math.roundToInt

/**
 * "Ce que je peux financer": monthly budget, verdict against the 30 % rule, the loan that fits,
 * money lent and borrowed, and a what-if simulator (pay rise, car instead of chauffeur, a loan).
 */
@Composable
fun CapacityScreen(
    onNavigateBack: () -> Unit,
    viewModel: CapacityViewModel = hiltViewModel(),
) {
    val s by viewModel.uiState.collectAsState()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = { FinoraTopBar(title = "Capacité", onBack = onNavigateBack) },
    ) { padding ->
        val b = s.budget
        if (!s.isLoaded || b == null) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FinoraSpacing.m)
                .padding(bottom = FinoraSpacing.xl),
        ) {
            Text("Il te reste chaque mois", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            MoneyText(b.free, style = MaterialTheme.typography.displaySmall, tone = if (b.free < 0) FinoraTone.Negative else FinoraTone.Neutral, signed = b.free < 0)
            VerdictBlock(b)

            SectionHeading("Par mois")
            Line("Revenu", b.income)
            Line("Charges fixes", -b.fixedCharges)
            Line("Crédits", -b.loanRepayments)
            Line("Dépenses courantes", -b.dailySpending)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Line("Reste", b.free, strong = true)

            SectionHeading("Ce que tu peux emprunter")
            if (b.roomForNewLoan <= 0L) {
                WarningText("Aucun nouveau crédit : tu es déjà à 30 % de ton revenu.")
            } else {
                Line("Mensualité maximale", b.roomForNewLoan)
                Line("Prêt sur ${s.input.months} mois${rateLabel(s.input.rate)}", s.maxLoan)
            }

            SectionHeading("Prêts et emprunts")
            Line("Je dois", s.iOwe)
            Line("On me doit", s.owedToMe)

            SectionHeading("Et si…", actionLabel = if (s.input.isEmpty) null else "Effacer", onAction = viewModel::reset)
            Simulator(s, viewModel)
        }
    }
}

@Composable
private fun VerdictBlock(b: PurchasingPower.Budget) {
    val ratio = (b.debtRatio * 100).roundToInt()
    val text = "${b.verdict.label}. ${b.reason} Crédits : $ratio % du revenu (max 30 %)."
    if (b.verdict == Verdict.HEALTHY) InsetText(text, Modifier.padding(top = FinoraSpacing.s))
    else WarningText(text, Modifier.padding(top = FinoraSpacing.s))
}

@Composable
private fun Simulator(s: CapacityUiState, vm: CapacityViewModel) {
    val i = s.input
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
        FinoraAmountField(i.income, { v -> vm.edit { it.copy(income = v) } }, label = "Nouveau revenu", error = null, hint = "Après une augmentation")
        FinoraAmountField(i.extraCharges, { v -> vm.edit { it.copy(extraCharges = v) } }, label = "Charges en plus par mois", error = null, hint = "Carburant, assurance…")
        FinoraAmountField(i.removedCharges, { v -> vm.edit { it.copy(removedCharges = v) } }, label = "Charges en moins par mois", error = null, hint = "Chauffeur, Yango…")
        FinoraAmountField(i.loanAmount, { v -> vm.edit { it.copy(loanAmount = v) } }, label = "Montant du prêt", error = null)
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
            FinoraTextField(
                value = i.loanMonths,
                onValueChange = { v -> vm.edit { it.copy(loanMonths = v.filter(Char::isDigit).take(3)) } },
                label = "Durée (mois)",
                placeholder = "${ScenarioInput.DEFAULT_MONTHS}",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            FinoraTextField(
                value = i.loanRate,
                onValueChange = { v -> vm.edit { it.copy(loanRate = v.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(5)) } },
                label = "Taux (% par an)",
                placeholder = "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
    }

    val after = s.after ?: return
    val before = s.budget ?: return
    SectionHeading("Résultat")
    if (s.loanRepayment > 0) Line("Mensualité du prêt", s.loanRepayment)
    Line("Reste par mois", after.free, strong = true)
    Line("Différence", after.free - before.free, signedDiff = true)
    VerdictBlock(after)
}

@Composable
private fun Line(label: String, amount: Long, strong: Boolean = false, signedDiff: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.xs).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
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
        MoneyText(amount, tone = tone, style = MaterialTheme.typography.titleSmall, signed = amount < 0 || (signedDiff && amount != 0L))
    }
}

private fun rateLabel(rate: Double): String = if (rate > 0) " à ${"%.1f".format(rate).replace('.', ',')} %" else ", sans intérêts"
