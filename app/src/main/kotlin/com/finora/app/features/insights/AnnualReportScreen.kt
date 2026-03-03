package com.finora.app.features.insights

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.util.formatFcfa
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import com.finora.app.ui.theme.FinoraRed
import android.content.Intent
import androidx.compose.ui.graphics.drawscope.Stroke

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnualReportScreen(
    onBack: () -> Unit,
    viewModel: ReportViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val pagerState = rememberPagerState(pageCount = { 7 })
    val context = LocalContext.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current

    LaunchedEffect(pagerState.currentPage) {
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
    }

    val shareText = "Mon bilan financier ${state.year} avec Finora ! Personnalité : ${state.personality.title} 🚀 #FinoraWrapped"

    Box(Modifier.fillMaxSize().background(Color(0xFF0F172A))) {
        // ... animated bg ...

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when (page) {
                    0 -> IntroSlide(state)
                    1 -> AccumulatorSlide(state)
                    2 -> SpenderSlide(state)
                    3 -> PersonalitySlide(state)
                    4 -> DisciplinedSlide(state)
                    5 -> FutureSlide(state)
                    6 -> SummarySlide(state, onBack) {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, "Partager mon bilan"))
                    }
                }
            }
        }

        // Progress indicators
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            repeat(7) { i ->
                val progress = if (i < pagerState.currentPage) 1f else if (i == pagerState.currentPage) 1f else 0f
                Box(
                    Modifier.weight(1f).height(2.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))
                ) {
                    Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Color.White))
                }
            }
        }

        IconButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)
        ) {
            Icon(Icons.Rounded.Close, null, tint = Color.White)
        }
    }
}

@Composable
fun IntroSlide(state: ReportUiState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(
            "FINORA",
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 4.sp, fontWeight = FontWeight.Black),
            color = FinoraBlue
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "WRAPPED",
            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Black, fontSize = 56.sp),
            color = Color.White
        )
        Text(
            "${state.year}",
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Light),
            color = Color.White.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(48.dp))
        Text(
            "Prêt pour le voyage, ${state.userName} ?",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White
        )
    }
}

@Composable
fun AccumulatorSlide(state: ReportUiState) {
    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("L'ACCUMULATEUR", style = MaterialTheme.typography.labelLarge, color = FinoraGreen)
        Spacer(Modifier.height(24.dp))
        Text(
            "Ton patrimoine a grandi de",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Text(
            "${if (state.netWorthChangePercent >= 0) "+" else ""}${"%.1f".format(state.netWorthChangePercent)}%",
            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Black, fontSize = 72.sp),
            color = if (state.netWorthChangePercent >= 0) FinoraGreen else FinoraRed
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Tu termines l'année à ${state.netWorthEnd.formatFcfa()}",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun SpenderSlide(state: ReportUiState) {
    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("TON OBSESSION", style = MaterialTheme.typography.labelLarge, color = FinoraOrange)
        Spacer(Modifier.height(48.dp))
        Box(
            Modifier.size(160.dp).clip(CircleShape).background(state.topCategoryColor?.let { Color(it) } ?: FinoraOrange),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.ShoppingBag, null, tint = Color.White, modifier = Modifier.size(64.dp))
        }
        Spacer(Modifier.height(32.dp))
        Text(
            state.topCategoryName.uppercase(),
            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black),
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Text(
            "Elle représente ${"%.0f".format(state.topCategoryPercent * 100)}% de tes dépenses.",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun PersonalitySlide(state: ReportUiState) {
    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("TA PERSONNALITÉ", style = MaterialTheme.typography.labelLarge, color = FinoraBlue)
        Spacer(Modifier.height(48.dp))
        Text(
            state.personality.title,
            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black),
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Text(
            state.personality.description,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun DisciplinedSlide(state: ReportUiState) {
    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("LA DISCIPLINE", style = MaterialTheme.typography.labelLarge, color = FinoraBlue)
        Spacer(Modifier.height(48.dp))
        Text(
            "${state.goalsAchievedCount}",
            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Black, fontSize = 120.sp),
            color = FinoraBlue
        )
        Text(
            "Objectifs pulvérisés",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Ton taux d'épargne moyen est de ${"%.0f".format(state.savingsRate * 100)}%. Tu es sur la bonne voie.",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun FutureSlide(state: ReportUiState) {
    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("LE FUTUR", style = MaterialTheme.typography.labelLarge, color = Color.White)
        Spacer(Modifier.height(48.dp))
        Text(
            "Dans 12 mois, tu pourrais atteindre",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Text(
            state.totalSaved.formatFcfa(), // Now contains the 12m projection
            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black),
            color = FinoraGreen,
            textAlign = TextAlign.Center
        )
        Text(
            "Basé sur ton épargne mensuelle actuelle.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.5f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SummarySlide(state: ReportUiState, onBack: () -> Unit, onShare: () -> Unit) {
    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Card(
            modifier = Modifier.fillMaxWidth().aspectRatio(0.7f),
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(24.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("FINORA WRAPPED", style = MaterialTheme.typography.labelSmall, color = Color.Black.copy(alpha = 0.5f))
                    Text("${state.year}", style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Black), color = Color.Black)
                }

                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SummaryItem("Patrimoine", state.netWorthEnd.formatFcfa(), FinoraBlue)
                    SummaryItem("Croissance", "${if (state.netWorthChangePercent>=0) "+" else ""}${"%.1f".format(state.netWorthChangePercent)}%", FinoraGreen)
                    SummaryItem("Obsession", state.topCategoryName, FinoraOrange)
                    SummaryItem("Objectifs", "${state.goalsAchievedCount} atteints", FinoraBlue)
                }

                Text(
                    "Généré par ton Assistant Finora",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Black.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        }
        
        Spacer(Modifier.height(32.dp))
        
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) {
                Text("FERMER")
            }
            Button(
                onClick = onShare,
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FinoraBlue)
            ) {
                Icon(Icons.Rounded.Share, null)
                Spacer(Modifier.width(8.dp))
                Text("PARTAGER")
            }
        }
    }
}

@Composable
fun SummaryItem(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.Black.copy(alpha = 0.6f))
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = color)
    }
}
