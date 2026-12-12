package com.finora.app.features.bilan

import org.koin.compose.viewmodel.koinViewModel
import com.finora.app.core.ui.floorThousand
import com.finora.app.ui.theme.card
import com.finora.app.ui.theme.accent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.Details
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraProgressBar
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.LocalAmountsHidden
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.StatusDot
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.spokenFcfaFr
import com.finora.app.domain.usecase.capacity.PurchasingPower.Verdict
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.negative
import com.finora.app.core.time.ZoneId
import kotlin.math.roundToInt

/** Forecast drawing: a chart needs a height; the stroke and dash follow the 1-2dp hairline rule. */
private val ChartHeight = 120.dp
private val ChartStroke = 2.dp
private val ZeroLineStroke = 1.dp
private val ZeroDashOn = 6.dp
private val ZeroDashOff = 4.dp

/**
 * Bilan, editorial: one key figure (what is left this month), what came in and went out next
 * to it, then supporting sections on calm surfaces: categories, the next 30 days, loans
 * (lilac) and what I can finance (sage). The year sits behind a disclosure.
 */
@Composable
fun BilanScreen(
    viewModel: BilanViewModel = koinViewModel(),
    onNavigateBack: () -> Unit,
    onNavigateToCapacity: () -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
) {
    val s by viewModel.uiState.collectAsState()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        // Says which month: "Bilan de décembre" (the month of the current payday cycle).
        topBar = {
            val month = s.monthName ?: com.finora.app.core.time.LocalDate.now().format(com.finora.app.core.time.DateTimeFormatter.ofPattern("MMMM", com.finora.app.core.compat.Locale.FRENCH))
            FinoraTopBar(title = "Bilan de $month", onBack = onNavigateBack)
        },
    ) { padding ->
        if (!s.isLoaded) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        BilanContent(
            s = s,
            onNavigateToCapacity = onNavigateToCapacity,
            onNavigateToDebts = onNavigateToDebts,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
private fun BilanContent(
    s: BilanUiState,
    onNavigateToCapacity: () -> Unit,
    onNavigateToDebts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FinoraSpacing.gutter)
            .padding(top = FinoraSpacing.s, bottom = FinoraSpacing.xxl),
    ) {
        // Key figure: the one number this screen is about.
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text("Reste ce mois", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            MoneyText(
                s.monthLeft,
                style = MaterialTheme.typography.displayMedium,
                tone = if (s.monthLeft < 0) FinoraTone.Negative else FinoraTone.Neutral,
                signed = s.monthLeft < 0,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = FinoraSpacing.m),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
        ) {
            KeyStat("Gagné", s.monthEarned, FinoraTone.Positive, Modifier.weight(1f))
            KeyStat("Dépensé", s.monthSpent, FinoraTone.Negative, Modifier.weight(1f))
        }

        SectionHeading("Dépenses par catégorie")
        if (s.topCategories.isEmpty()) {
            Muted("Aucune dépense ce mois-ci. Elles apparaîtront ici dès la première.")
        } else {
            FinoraCard { CategoryBars(s.topCategories, s.monthSpent) }
        }

        SectionHeading("30 prochains jours")
        val forecast = s.forecast
        if (forecast == null) {
            Muted("Pas encore assez d'historique pour prévoir votre solde.")
        } else {
            FinoraCard { ForecastChart(forecast) }
        }

        SectionHeading("Prêts et emprunts", actionLabel = "Voir", onAction = onNavigateToDebts)
        if (s.iOwe == 0L && s.owedToMe == 0L) {
            // Two lines of zeros say nothing: say it in words.
            Muted("Aucune dette en cours, ni dans un sens ni dans l'autre.")
        } else {
            FinoraCard(tone = FinoraCardTone.Lilac) {
                // A side at zero says nothing: show only the sides that exist (both are never
                // zero here; that case has its own sentence above).
                if (s.iOwe > 0L) MoneyLine("Je dois", s.iOwe, FinoraTone.Neutral)
                if (s.owedToMe > 0L) MoneyLine("On me doit", s.owedToMe, FinoraTone.Neutral)
            }
        }

        SectionHeading("Ce que je peux financer", actionLabel = "Simuler", onAction = onNavigateToCapacity)
        // No income yet: the figures below would be meaningless negatives, so say what unlocks them.
        val noIncome = s.capacity == null || s.capacity.income <= 0L
        if (noIncome) {
            // Never a heading over nothing: say what unlocks it.
            Text(
                "Ajoutez vos revenus (paiements récurrents) pour estimer ce que vous pouvez financer.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        s.capacity?.takeIf { !noIncome }?.let { c ->
            FinoraCard(tone = FinoraCardTone.Sage) {
                MoneyLine("Reste chaque mois", c.free, if (c.free < 0) FinoraTone.Negative else FinoraTone.Neutral)
                MoneyLine("Mensualité de crédit possible", c.roomForNewLoan.floorThousand(), FinoraTone.Neutral)
                Row(
                    Modifier.fillMaxWidth().padding(top = FinoraSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                ) {
                    StatusDot(c.verdict.label, verdictTone(c.verdict))
                    Text(
                        "Crédits : ${(c.debtRatio * 100).roundToInt()} % du revenu (max 30 %)".frTypo(),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Details(summary = "Voir l'année ${s.year}", modifier = Modifier.padding(top = FinoraSpacing.l)) {
            MoneyLine("Revenus", s.yearEarned, FinoraTone.Positive)
            MoneyLine("Dépenses", s.yearSpent, FinoraTone.Negative)
            MoneyLine("Épargne", s.yearSaved, if (s.yearSaved < 0) FinoraTone.Negative else FinoraTone.Neutral)
            MoneyLine("Solde au 1er janvier", s.yearStartBalance, FinoraTone.Neutral)
            s.bestMonthName?.let { MoneyLine("Meilleur mois : $it".frTypo(), s.bestMonthSaved, FinoraTone.Neutral) }
        }
    }
}

private fun verdictTone(v: Verdict): FinoraTone = when (v) {
    Verdict.HEALTHY -> FinoraTone.Positive
    Verdict.TIGHT -> FinoraTone.Neutral
    Verdict.RISKY -> FinoraTone.Negative
}

/** Small supporting figure under the key figure: label above, signed amount below. */
@Composable
private fun KeyStat(label: String, amount: Long, tone: FinoraTone, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MoneyText(amount, tone = tone, style = MaterialTheme.typography.titleMedium)
    }
}

/** Label on the left (wraps), amount on the right, tabular. Neutral amounts take the surface's ink. */
@Composable
private fun MoneyLine(label: String, amount: Long, tone: FinoraTone) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.xs).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        MoneyText(
            amount,
            tone = tone,
            style = MaterialTheme.typography.titleSmall,
            signed = tone != FinoraTone.Neutral || amount < 0,
            color = if (tone == FinoraTone.Neutral) LocalContentColor.current else Color.Unspecified,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun Muted(text: String) {
    Text(text.frTypo(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * Each category: name and amount, a rounded bar of its share of the month's spending, and the
 * share in words ("32 % des dépenses"). TalkBack reads one sentence per category.
 */
@Composable
private fun CategoryBars(items: List<CategorySpend>, monthSpent: Long) {
    val cs = MaterialTheme.colorScheme
    val total = monthSpent.takeIf { it > 0L } ?: items.sumOf { it.amount }.coerceAtLeast(1L)
    val hidden = LocalAmountsHidden.current
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
        items.forEach { item ->
            val share = item.amount.toFloat() / total
            val percent = (share * 100).roundToInt()
            val spoken = if (hidden) "${item.name}, $percent % des dépenses"
            else "${item.name}, ${spokenFcfaFr(item.amount, false)}, $percent % des dépenses"
            // The category's tile, and its bar in that tile's ink: the colour links the row to the
            // same category in Opérations. Tile ink is ≥ 7:1 on its tile and well above 3:1 on the track.
            val tone = cs.accent((item.categoryId ?: 0L).hashCode())
            Row(
                Modifier.clearAndSetSemantics { contentDescription = spoken },
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            ) {
                com.finora.app.core.ui.CategoryTile(item.categoryId, item.icon)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        MoneyText(item.amount, style = MaterialTheme.typography.titleSmall) // row amounts: titleSmall on every screen
                    }
                    FinoraProgressBar(share, fillColor = tone.content)
                    Text("$percent % des dépenses".frTypo(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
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
    // Within the coming weeks the year is noise: "le 12 décembre".
    val minDate = f.minDate.format(com.finora.app.core.time.DateTimeFormatter.ofPattern(
        if (f.minDate.year == com.finora.app.core.time.LocalDate.now().year) "d MMMM" else "d MMMM yyyy", com.finora.app.core.compat.Locale.FRENCH))
    // Hidden amounts still keep the useful part: when the low point comes.
    val spoken = if (hidden) "Solde prévu : plus bas le $minDate, montants masqués"
    else "Solde prévu : plus bas ${spokenFcfaFr(f.min, false)} le $minDate, plus haut ${spokenFcfaFr(f.max, false)}"
    val areaTop = cs.accent(0).container
    val areaBottom = cs.card
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(ChartHeight)
                .clearAndSetSemantics { contentDescription = spoken }
        ) {
            // Honest scale: the visible span is at least a fifth of the largest balance, so a
            // 0.3 % dip draws as a gentle slope, not a cliff. The line sits centred in that span.
            val realSpan = (f.max - f.min).coerceAtLeast(1L)
            val minSpan = (maxOf(kotlin.math.abs(f.max), kotlin.math.abs(f.min)) / 5).coerceAtLeast(1L)
            val span = maxOf(realSpan, minSpan)
            val floor = f.min - (span - realSpan) / 2
            val range = span.toFloat()
            // Keep the stroke inside the canvas at the extremes.
            val inset = ChartStroke.toPx()
            val h = size.height - inset * 2
            fun y(v: Long) = inset + h - (v - floor) / range * h
            if (f.min < 0 && f.max > 0) {
                drawLine(
                    color = cs.negative,
                    start = Offset(0f, y(0)),
                    end = Offset(size.width, y(0)),
                    strokeWidth = ZeroLineStroke.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(ZeroDashOn.toPx(), ZeroDashOff.toPx())),
                )
            }
            val path = Path()
            val last = (f.points.size - 1).coerceAtLeast(1)
            f.points.forEachIndexed { i, v ->
                val x = i.toFloat() / last * size.width
                if (i == 0) path.moveTo(x, y(v)) else path.lineTo(x, y(v))
            }
            // Soft sage area under the line, fading into the card: the trend reads as a shape, not a wire.
            val area = Path().apply {
                addPath(path)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(area, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(areaTop, areaBottom)))
            drawPath(path, cs.primary, style = Stroke(width = ChartStroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            // The low point, marked: it is what the caption below talks about.
            val minIndex = f.points.indexOf(f.min).coerceAtLeast(0)
            val mx = minIndex.toFloat() / last * size.width
            drawCircle(cs.card, radius = 6.dp.toPx(), center = Offset(mx, y(f.min)))
            drawCircle(cs.primary, radius = 4.dp.toPx(), center = Offset(mx, y(f.min)))
        }
        Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
            Column(Modifier.weight(1f)) {
                Text("Plus bas, le $minDate", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                MoneyText(f.min, style = MaterialTheme.typography.titleSmall, signed = f.min < 0, tone = if (f.min < 0) FinoraTone.Negative else FinoraTone.Neutral)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("Plus haut", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                MoneyText(f.max, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
            }
        }
    }
}

@Preview
@Composable
private fun BilanPreview() = FinoraTheme {
    BilanContent(
        s = BilanUiState(
            monthSpent = 412_000,
            monthEarned = 650_000,
            topCategories = listOf(CategorySpend("Courses", 132_000), CategorySpend("Transport", 64_500), CategorySpend("Restaurants", 31_000)),
            forecast = BilanForecast(points = listOf(238_000, 180_000, 95_000, -12_000, 420_000, 380_000), min = -12_000, max = 420_000, minDate = com.finora.app.core.time.LocalDate.now().plusDays(12)),
            iOwe = 50_000,
            owedToMe = 15_000,
            isLoaded = true,
        ),
        onNavigateToCapacity = {},
        onNavigateToDebts = {},
    )
}
