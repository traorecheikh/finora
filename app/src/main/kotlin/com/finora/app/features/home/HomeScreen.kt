package com.finora.app.features.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Tableau de bord",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
        
        item {
            KPICard(
                title = "Solde Total",
                value = "${"%,.0f".format(state.balance)} FCFA",
                color = if (state.balance >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }

        item {
            KPICard(
                title = "Taux d'Épargne",
                value = "${"%.1f".format(state.savingsRate * 100)}%",
                color = MaterialTheme.colorScheme.secondary
            )
        }

        item {
            KPICard(
                title = "Runway (Prévision)",
                value = "${state.runwayDays} Jours",
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        
        item {
            // Placeholder for net worth trend chart
            Card(
                modifier = Modifier.fillMaxWidth().height(200.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "Graphique de Tendance de la Fortune Nette")
                }
            }
        }
    }
}

@Composable
fun KPICard(title: String, value: String, color: Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = color)
            Text(
                text = value,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}
