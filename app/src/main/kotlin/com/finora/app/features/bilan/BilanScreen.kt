package com.finora.app.features.bilan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.Details
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.LocalAmountsHidden
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.spokenFcfaFr
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.caption
import com.finora.app.ui.theme.negative
import java.time.ZoneId
import kotlin.math.roundToInt

/** Bilan: this month, the next 30 days, and the year behind a disclosure. No decoration. */
@Composable
fun BilanScreen(
    viewModel: BilanViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onNavigateToCapacity: () -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
) {
    val s by viewModel.uiState.collectAsState()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        topBar = { FinoraTopBar(title = "Bilan", onBack = onNavigateBack) },
    ) { padding ->
        if (!s.isLoaded) {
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
            SectionHeading("Ce mois")
            MoneyLine("Dépensé", s.monthSpent, FinoraTone.Negative)
            MoneyLine("Gagné", s.monthEarned, FinoraTone.Positive)
            MoneyLine("Reste", s.monthLeft, if (s.monthLeft < 0) FinoraTone.Negative else FinoraTone.Neutral)

            SectionHeading("Dépenses par catégorie")
            if (s.topCategories.isEmpty()) Muted("Aucune dépense ce mois")
            else CategoryBars(s.topCategories)

            SectionHeading("30 prochains jours")
            val forecast = s.forecast
            if (forecast == null) Muted("Pas assez de données") else ForecastChart(forecast)

            SectionHeading("Prêts et emprunts", actionLabel = "Voir", onAction = onNavigateToDebts)
            MoneyLine("Je dois", s.iOwe, FinoraTone.Neutral)
            MoneyLine("On me doit", s.owedToMe, FinoraTone.Neutral)

            SectionHeading("Ce que je peux financer", actionLabel = "Simuler", onAction = onNavigateToCapacity)
            s.capacity?.let { c ->
                MoneyLine("Reste chaque mois", c.free, if (c.free < 0) FinoraTone.Negative else FinoraTone.Neutral)
                MoneyLine("Mensualité de crédit possible", c.roomForNewLoan, FinoraTone.Neutral)
                Muted("${c.verdict.label} · crédits à ${(c.debtRatio * 100).roundToInt()} % du revenu (max 30 %)")
            }

            Details(summary = "Voir l'année ${s.year}", modifier = Modifier.padding(top = FinoraSpacing.l)) {
                MoneyLine("Revenus", s.yearEarned, FinoraTone.Positive)
                MoneyLine("Dépenses", s.yearSpent, FinoraTone.Negative)
                MoneyLine("Épargne", s.yearSaved, if (s.yearSaved < 0) FinoraTone.Negative else FinoraTone.Neutral)
                MoneyLine("Solde au 1er janvier", s.yearStartBalance, FinoraTone.Neutral)
                s.bestMonthName?.let { MoneyLine("Meilleur mois : $it", s.bestMonthSaved, FinoraTone.Neutral) }
            }
        }
    }
}

@Composable
private fun MoneyLine(label: String, amount: Long, tone: FinoraTone) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.xs).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        MoneyText(amount, tone = tone, style = MaterialTheme.typography.titleSmall, signed = tone == FinoraTone.Neutral && amount < 0)
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Name and amount, then a plain ink bar relative to the largest. Bars are decorative. */
@Composable
private fun CategoryBars(items: List<CategorySpend>) {
    val max = items.maxOf { it.amount }.coerceAtLeast(1L)
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
        items.forEach { item ->
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    MoneyText(item.amount)
                }
                Box(Modifier.fillMaxWidth().height(8.dp).background(cs.surfaceVariant, FinoraShapes.small)) {
                    Box(
                        Modifier
                            .fillMaxWidth(item.amount.toFloat() / max)
                            .height(8.dp)
                            .background(cs.primary, FinoraShapes.small)
                    )
                }
            }
        }
    }
}

/** One ink line, a dashed red zero line when the balance may go negative, min/max below. */
@Composable
private fun ForecastChart(f: BilanForecast) {
    val cs = MaterialTheme.colorScheme
    val hidden = LocalAmountsHidden.current
    val minDate = f.minDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().formatDateFr()
    val spoken = if (hidden) "Montant masqué"
    else "Solde prévu : plus bas ${spokenFcfaFr(f.min, false)} le $minDate, plus haut ${spokenFcfaFr(f.max, false)}"
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clearAndSetSemantics { contentDescription = spoken }
        ) {
            val range = (f.max - f.min).coerceAtLeast(1L).toFloat()
            fun y(v: Long) = size.height - (v - f.min) / range * size.height
            if (f.min < 0 && f.max > 0) {
                drawLine(
                    color = cs.negative,
                    start = Offset(0f, y(0)),
                    end = Offset(size.width, y(0)),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                )
            }
            val path = Path()
            f.points.forEachIndexed { i, v ->
                val x = i.toFloat() / (f.points.size - 1) * size.width
                if (i == 0) path.moveTo(x, y(v)) else path.lineTo(x, y(v))
            }
            drawPath(path, cs.primary, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }
        Row(Modifier.clearAndSetSemantics { }) {
            Column(Modifier.weight(1f)) {
                Text("Plus bas, $minDate", style = MaterialTheme.typography.caption, color = cs.onSurfaceVariant)
                MoneyText(f.min, style = MaterialTheme.typography.titleSmall, signed = f.min < 0, tone = if (f.min < 0) FinoraTone.Negative else FinoraTone.Neutral)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("Plus haut", style = MaterialTheme.typography.caption, color = cs.onSurfaceVariant)
                MoneyText(f.max, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
