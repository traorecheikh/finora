package com.finora.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.finora.app.features.goals.GoalsScreen
import com.finora.app.features.home.HomeScreen
import com.finora.app.features.insights.InsightsScreen
import com.finora.app.features.onboarding.OnboardingScreen
import com.finora.app.features.settings.SettingsScreen
import com.finora.app.features.transactions.TransactionsScreen
import kotlinx.serialization.Serializable

sealed interface Screen {
    @Serializable
    data object Onboarding : Screen

    @Serializable
    data object Home : Screen

    @Serializable
    data object Transactions : Screen

    @Serializable
    data object Insights : Screen

    @Serializable
    data object Goals : Screen

    @Serializable
    data object Settings : Screen
}

@Composable
fun FinoraNavHost(
    navController: NavHostController,
    startDestination: Screen = Screen.Onboarding,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable<Screen.Onboarding> {
            OnboardingScreen()
        }
        composable<Screen.Home> {
            HomeScreen()
        }
        composable<Screen.Transactions> {
            TransactionsScreen()
        }
        composable<Screen.Insights> {
            InsightsScreen()
        }
        composable<Screen.Goals> {
            GoalsScreen()
        }
        composable<Screen.Settings> {
            SettingsScreen()
        }
    }
}
