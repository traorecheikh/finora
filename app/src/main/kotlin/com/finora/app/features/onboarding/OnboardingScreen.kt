package com.finora.app.features.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    var step by remember { mutableIntStateOf(1) }
    var balance by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (step) {
            1 -> {
                Text(text = "Bienvenue sur Finora", style = MaterialTheme.typography.headlineMedium)
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = "Votre intelligence financière personnelle hors-ligne.")
                Spacer(modifier = Modifier.height(32.dp))
                Button(onClick = { step = 2 }) {
                    Text(text = "Commencer la configuration")
                }
            }
            2 -> {
                Text(text = "Solde initial", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = balance,
                    onValueChange = { balance = it },
                    label = { Text("Quel est votre solde total actuel ?") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(32.dp))
                Button(
                    onClick = { step = 3 },
                    enabled = balance.isNotBlank()
                ) {
                    Text(text = "Suivant")
                }
            }
            3 -> {
                Text(text = "Éléments récurrents", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = "Configurez vos revenus et dépenses fixes (Loyer, Salaire, etc.)")
                // TODO: Add list of recurring items
                Spacer(modifier = Modifier.height(32.dp))
                Button(onClick = { viewModel.completeOnboarding() }) {
                    Text(text = "Terminer")
                }
            }
        }
    }
}
