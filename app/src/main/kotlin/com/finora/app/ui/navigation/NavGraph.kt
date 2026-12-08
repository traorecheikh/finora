package com.finora.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.finora.app.features.budgets.BudgetScreen
import com.finora.app.features.categories.CategoriesScreen
import com.finora.app.features.debts.DebtDetailScreen
import com.finora.app.features.debts.DebtsScreen
import com.finora.app.features.forecast.ForecastScreen
import com.finora.app.features.goals.GoalsScreen
import com.finora.app.features.home.HomeScreen
import com.finora.app.features.assistant.AssistantScreen
import com.finora.app.features.onboarding.OnboardingScreen
import com.finora.app.features.recurring.RecurringRulesScreen
import com.finora.app.features.settings.SettingsScreen
import com.finora.app.features.transactions.TransactionsScreen
import com.finora.app.features.transactions.TransactionDetailScreen
import com.finora.app.features.migration.MigrationScreen
import com.finora.app.features.wave.WaveInboxScreen
import kotlinx.serialization.Serializable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavDestination.Companion.hasRoute

private const val KEY_PENDING_DELETE = "pendingDeleteTransactionId"
private const val KEY_FLASH = "flashMessage"

sealed interface Screen {
    @Serializable data object Onboarding : Screen
    @Serializable data object Home : Screen
    @Serializable data class Transactions(
        val waveSuggestionId: Long? = null,
        val transactionId: Long? = null,
        val categoryId: Long? = null
    ) : Screen
    @Serializable data class TransactionDetail(val transactionId: Long) : Screen
    @Serializable data object WaveInbox : Screen
    @Serializable data class Assistant(val initialPrompt: String? = null) : Screen
    @Serializable data object Goals : Screen
    @Serializable data object Settings : Screen
    @Serializable data object Forecast : Screen
    @Serializable data object Budgets : Screen
    @Serializable data object RecurringRules : Screen
    @Serializable data object Categories : Screen
    @Serializable data object Migration : Screen
    @Serializable data object BudgetHistory : Screen
    @Serializable data class GoalDetail(val goalId: Long) : Screen
    @Serializable data object DataHealth : Screen
    @Serializable data object Insights : Screen
    @Serializable data object Debts : Screen
    @Serializable data class DebtDetail(val debtId: Long) : Screen
}

@Composable
fun FinoraNavHost(
    navController: NavHostController,
    startDestination: Screen = Screen.Onboarding,
    modifier: Modifier = Modifier,
    onToggleBottomBar: (Boolean) -> Unit = {}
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
                onNavigateToAddTransaction = { navController.navigate(Screen.Transactions()) },
                onNavigateToWaveInbox = { navController.navigate(Screen.WaveInbox) },
                onNavigateToGoals = { navController.navigate(Screen.Goals) },
                onNavigateToAssistant = { prompt ->
                    navController.navigate(Screen.Assistant(initialPrompt = prompt))
                },
                onNavigateToDebts = { navController.navigate(Screen.Debts) },
                onNavigateToInsights = { navController.navigate(Screen.Insights) },
                onNavigateToBudgets = { navController.navigate(Screen.Budgets) }
            )
        }
        composable<Screen.Transactions> { entry ->
            val transactionsRoute: Screen.Transactions = entry.toRoute()
            val handle = entry.savedStateHandle
            val pendingDeleteId by handle.getStateFlow<Long?>(KEY_PENDING_DELETE, null).collectAsState()
            val flashMessage by handle.getStateFlow<String?>(KEY_FLASH, null).collectAsState()
            TransactionsScreen(
                waveSuggestionId = transactionsRoute.waveSuggestionId,
                transactionId = transactionsRoute.transactionId,
                categoryId = transactionsRoute.categoryId,
                onNavigateToDetail = { id ->
                    navController.navigate(Screen.TransactionDetail(transactionId = id))
                },
                pendingDeleteId = pendingDeleteId,
                onPendingDeleteHandled = { handle[KEY_PENDING_DELETE] = null },
                flashMessage = flashMessage,
                onFlashShown = { handle[KEY_FLASH] = null }
            )
        }
        composable<Screen.TransactionDetail> {
            val detailRoute: Screen.TransactionDetail = it.toRoute()
            val previous = navController.previousBackStackEntry
            val returnsToJournal = previous?.destination?.hasRoute(Screen.Transactions::class) == true
            TransactionDetailScreen(
                transactionId = detailRoute.transactionId,
                onNavigateBack = { navController.navigateUp() },
                onNavigateToEdit = { id ->
                    // Edit in the journal already below instead of stacking a second one.
                    navController.navigate(Screen.Transactions(transactionId = id)) {
                        if (returnsToJournal) popUpTo<Screen.Transactions> { inclusive = true }
                    }
                },
                // The journal deletes and offers "Annuler"; without it the detail deletes itself.
                onDeleteRequested = if (returnsToJournal) { id ->
                    previous?.savedStateHandle?.set(KEY_PENDING_DELETE, id)
                    navController.navigateUp()
                } else null,
                onDoneWithMessage = { message ->
                    if (returnsToJournal) previous?.savedStateHandle?.set(KEY_FLASH, message)
                    navController.navigateUp()
                }
            )
        }
        composable<Screen.WaveInbox> {
             WaveInboxScreen(
                 onNavigateBack = { navController.navigateUp() },
                 onNavigateToEdit = { suggestionId ->
                     navController.navigate(Screen.Transactions(waveSuggestionId = suggestionId))
                 }
             )
        }
        composable<Screen.Assistant> {
            val assistantRoute: Screen.Assistant = it.toRoute()
            AssistantScreen(
                initialPrompt = assistantRoute.initialPrompt,
                onNavigateToTransactions = { navController.navigate(Screen.Transactions()) },
                onNavigateToBudgets = { navController.navigate(Screen.Budgets) },
                onNavigateToRecurringRules = { navController.navigate(Screen.RecurringRules) },
                onNavigateToGoals = { navController.navigate(Screen.Goals) },
                onNavigateToForecast = { navController.navigate(Screen.Forecast) },
                onToggleBottomBar = onToggleBottomBar
            )
        }
        composable<Screen.Goals> {
            GoalsScreen(
                onNavigateToDetail = { goalId -> navController.navigate(Screen.GoalDetail(goalId)) },
                onNavigateToDebts = { navController.navigate(Screen.Debts) }
            )
        }
        composable<Screen.GoalDetail> {
            com.finora.app.features.goals.GoalDetailScreen(
                onNavigateBack = { navController.navigateUp() }
            )
        }
        composable<Screen.Settings> {
            SettingsScreen(
                onNavigateToBudgets = { navController.navigate(Screen.Budgets) },
                onNavigateToRecurringRules = { navController.navigate(Screen.RecurringRules) },
                onNavigateToCategories = { navController.navigate(Screen.Categories) },
                onNavigateToWaveInbox = { navController.navigate(Screen.WaveInbox) },
                onNavigateToDataHealth = { navController.navigate(Screen.DataHealth) },
                onNavigateToMigration = { navController.navigate(Screen.Migration) }
            )
        }
        composable<Screen.DataHealth> {
            com.finora.app.features.settings.DataHealthScreen(
                onNavigateBack = { navController.navigateUp() }
            )
        }
        composable<Screen.Insights> {
            com.finora.app.features.insights.InsightsScreen(
                onNavigateBack = { navController.navigateUp() },
                onNavigateToTransactions = { navController.navigate(Screen.Transactions()) },
                onNavigateToBudgets = { navController.navigate(Screen.Budgets) },
                onNavigateToRecurringRules = { navController.navigate(Screen.RecurringRules) },
                onNavigateToGoals = { navController.navigate(Screen.Goals) },
                onNavigateToForecast = { navController.navigate(Screen.Forecast) }
            )
        }
        composable<Screen.Forecast> {
            ForecastScreen(onNavigateBack = { navController.navigateUp() })
        }
        composable<Screen.Budgets> {
            BudgetScreen(
                onNavigateBack = { navController.navigateUp() },
                onNavigateToHistory = { navController.navigate(Screen.BudgetHistory) }
            )
        }
        composable<Screen.BudgetHistory> {
            com.finora.app.features.budgets.BudgetHistoryScreen(
                onNavigateBack = { navController.navigateUp() }
            )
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
        composable<Screen.Debts> {
            DebtsScreen(
                onNavigateBack = { navController.navigateUp() },
                onNavigateToDetail = { debtId -> navController.navigate(Screen.DebtDetail(debtId)) }
            )
        }
        composable<Screen.DebtDetail> {
            DebtDetailScreen(
                onNavigateBack = { navController.navigateUp() }
            )
        }
    }
}
