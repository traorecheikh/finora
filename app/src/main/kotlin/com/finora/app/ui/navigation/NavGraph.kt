package com.finora.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.finora.app.features.budgets.BudgetScreen
import com.finora.app.features.categories.CategoriesScreen
import com.finora.app.features.forecast.ForecastScreen
import com.finora.app.features.goals.GoalsScreen
import com.finora.app.features.home.HomeScreen
import com.finora.app.features.insights.InsightsScreen
import com.finora.app.features.onboarding.OnboardingScreen
import com.finora.app.features.recurring.RecurringRulesScreen
import com.finora.app.features.settings.SettingsScreen
import com.finora.app.features.transactions.TransactionsScreen
import com.finora.app.features.migration.MigrationScreen
import kotlinx.serialization.Serializable

sealed interface Screen {
    @Serializable data object Onboarding : Screen
    @Serializable data object Home : Screen
    @Serializable data object Transactions : Screen
    @Serializable data object Insights : Screen
    @Serializable data object Goals : Screen
    @Serializable data object Settings : Screen
    @Serializable data object Forecast : Screen
    @Serializable data object Budgets : Screen
    @Serializable data object RecurringRules : Screen
    @Serializable data object Categories : Screen
    @Serializable data object Migration : Screen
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
            OnboardingScreen(
                onCompleted = {
                    navController.navigate(Screen.Home) {
                        popUpTo(Screen.Onboarding) { inclusive = true }
                    }
                },
                onNavigateToMigration = { navController.navigate(Screen.Migration) }
            )
        }
        composable<Screen.Home> {
            HomeScreen(
                onNavigateToForecast = { navController.navigate(Screen.Forecast) },
                onNavigateToSettings = { navController.navigate(Screen.Settings) },
                onNavigateToAddTransaction = { navController.navigate(Screen.Transactions) },
                onNavigateToGoals = { navController.navigate(Screen.Goals) }
            )
        }
        composable<Screen.Transactions> {
            TransactionsScreen()
        }
        composable<Screen.Insights> {
            InsightsScreen(
                onNavigateToTransactions = { navController.navigate(Screen.Transactions) },
                onNavigateToBudgets = { navController.navigate(Screen.Budgets) },
                onNavigateToRecurringRules = { navController.navigate(Screen.RecurringRules) },
                onNavigateToGoals = { navController.navigate(Screen.Goals) },
                onNavigateToForecast = { navController.navigate(Screen.Forecast) }
            )
        }
        composable<Screen.Goals> {
            GoalsScreen()
        }
        composable<Screen.Settings> {
            SettingsScreen(
                onNavigateToBudgets = { navController.navigate(Screen.Budgets) },
                onNavigateToRecurringRules = { navController.navigate(Screen.RecurringRules) },
                onNavigateToCategories = { navController.navigate(Screen.Categories) }
            )
        }
        composable<Screen.Forecast> {
            ForecastScreen(onNavigateBack = { navController.navigateUp() })
        }
        composable<Screen.Budgets> {
            BudgetScreen(onNavigateBack = { navController.navigateUp() })
        }
        composable<Screen.RecurringRules> {
            RecurringRulesScreen(onNavigateBack = { navController.navigateUp() })
        }
        composable<Screen.Categories> {
            CategoriesScreen(onNavigateBack = { navController.navigateUp() })
        }
        composable<Screen.Migration> {
            MigrationScreen(
                onNavigateBack = { navController.navigateUp() },
                onSuccess = {
                    navController.navigate(Screen.Home) {
                        popUpTo(Screen.Migration) { inclusive = true }
                    }
                }
            )
        }
    }
}
