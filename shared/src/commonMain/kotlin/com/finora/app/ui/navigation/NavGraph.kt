package com.finora.app.ui.navigation

import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.finora.app.features.assistant.AssistantScreen
import com.finora.app.features.bilan.BilanScreen
import com.finora.app.features.capacity.CapacityScreen
import com.finora.app.features.budgets.BudgetHistoryScreen
import com.finora.app.features.budgets.BudgetScreen
import com.finora.app.features.categories.CategoriesScreen
import com.finora.app.features.debts.DebtDetailScreen
import com.finora.app.features.debts.DebtsScreen
import com.finora.app.features.goals.GoalDetailScreen
import com.finora.app.features.goals.GoalsScreen
import com.finora.app.features.home.HomeScreen
import com.finora.app.features.onboarding.OnboardingScreen
import com.finora.app.features.plans.PlansScreen
import com.finora.app.features.recurring.RecurringRulesScreen
import com.finora.app.core.platform.LocalPlatformUi
import com.finora.app.core.platform.SettingsNavigation
import com.finora.app.features.transactions.TransactionDetailScreen
import com.finora.app.features.transactions.TransactionsScreen
import com.finora.app.features.wave.WaveInboxScreen
import com.finora.app.ui.theme.rememberFinoraNavTransitions
import kotlinx.serialization.Serializable

private const val KEY_PENDING_DELETE = "pendingDeleteTransactionId"
private const val KEY_FLASH = "flashMessage"

sealed interface Screen {
    @Serializable data object Onboarding : Screen
    // Tabs (see TOP_LEVEL_ROUTES): Accueil, Opérations, Plans.
    @Serializable data object Home : Screen
    @Serializable data class Transactions(
        val waveSuggestionId: Long? = null,
        val transactionId: Long? = null,
    ) : Screen
    @Serializable data object Plans : Screen
    // Pushed screens.
    @Serializable data class TransactionDetail(val transactionId: Long) : Screen
    /** "Doublons possibles" review list, opened from Accueil's "À faire". */
    @Serializable data object Duplicates : Screen
    @Serializable data object Bilan : Screen
    /** Purchasing power, 30 % debt rule and what-if simulator. */
    @Serializable data object Capacity : Screen
    /** Deep-link alias kept for MainActivity ("forecast"): RootScreen opens [Bilan] instead. */
    @Serializable data object WaveInbox : Screen
    @Serializable data class Assistant(val initialPrompt: String? = null) : Screen
    @Serializable data object Goals : Screen
    @Serializable data object Settings : Screen
    @Serializable data object Budgets : Screen
    @Serializable data class RecurringRules(val addSalary: Boolean = false) : Screen
    @Serializable data object Categories : Screen
    @Serializable data object BudgetHistory : Screen
    @Serializable data class GoalDetail(val goalId: Long) : Screen
    @Serializable data object Debts : Screen
    @Serializable data class DebtDetail(val debtId: Long) : Screen
}

private fun NavBackStackEntry.isTab(): Boolean = destination.let {
    it.hasRoute(Screen.Home::class) || it.hasRoute(Screen.Transactions::class) || it.hasRoute(Screen.Plans::class)
}

@Composable
fun FinoraNavHost(
    navController: NavHostController,
    startDestination: Screen = Screen.Onboarding,
    modifier: Modifier = Modifier,
    onToggleBottomBar: (Boolean) -> Unit = {}
) {
    // Fade + short slide for pushed screens; nothing between tabs (switched many times a day).
    val t = rememberFinoraNavTransitions()
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = { if (initialState.isTab() && targetState.isTab()) EnterTransition.None else t.enter(this) },
        exitTransition = { if (initialState.isTab() && targetState.isTab()) ExitTransition.None else t.exit(this) },
        popEnterTransition = { if (initialState.isTab() && targetState.isTab()) EnterTransition.None else t.popEnter(this) },
        popExitTransition = { if (initialState.isTab() && targetState.isTab()) ExitTransition.None else t.popExit(this) },
    ) {
        val back: () -> Unit = { navController.navigateUp() }
        composable<Screen.Onboarding> {
            OnboardingScreen(
                onCompleted = {
                    navController.navigate(Screen.Home) {
                        popUpTo(Screen.Onboarding) { inclusive = true }
                    }
                }
            )
        }
        composable<Screen.Home> {
            HomeScreen(
                onNavigateToSettings = { navController.navigate(Screen.Settings) },
                onNavigateToWaveInbox = { navController.navigate(Screen.WaveInbox) },
                onNavigateToBudgets = { navController.navigate(Screen.Budgets) },
                onNavigateToDebts = { navController.navigate(Screen.Debts) },
                onNavigateToDuplicates = { navController.navigate(Screen.Duplicates) },
                onNavigateToBilan = { navController.navigate(Screen.Bilan) },
                onNavigateToCapacity = { navController.navigate(Screen.Capacity) },
                onNavigateToAssistant = { navController.navigate(Screen.Assistant()) },
                onNavigateToGoals = { navController.navigate(Screen.Goals) },
                onNavigateToRecurring = { navController.navigate(Screen.RecurringRules(addSalary = true)) },
                onOpenTransaction = { id -> navController.navigate(Screen.TransactionDetail(transactionId = id)) },
                // Same move as the tab bar: the Opérations tab keeps its own state.
                onNavigateToTransactions = {
                    navController.navigate(Screen.Transactions()) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
        composable<Screen.Transactions> { entry ->
            val route: Screen.Transactions = entry.toRoute()
            val handle = entry.savedStateHandle
            val pendingDeleteId by handle.getStateFlow<Long?>(KEY_PENDING_DELETE, null).collectAsState()
            val flashMessage by handle.getStateFlow<String?>(KEY_FLASH, null).collectAsState()
            TransactionsScreen(
                waveSuggestionId = route.waveSuggestionId,
                transactionId = route.transactionId,
                onNavigateToDetail = { id -> navController.navigate(Screen.TransactionDetail(transactionId = id)) },
                pendingDeleteId = pendingDeleteId,
                onPendingDeleteHandled = { handle[KEY_PENDING_DELETE] = null },
                flashMessage = flashMessage,
                onFlashShown = { handle[KEY_FLASH] = null }
            )
        }
        composable<Screen.Duplicates> {
            TransactionsScreen(
                duplicatesOnly = true,
                onNavigateBack = back,
                onNavigateToDetail = { id -> navController.navigate(Screen.TransactionDetail(transactionId = id)) },
            )
        }
        composable<Screen.Plans> {
            PlansScreen(
                onNavigateToBudgets = { navController.navigate(Screen.Budgets) },
                onNavigateToGoals = { navController.navigate(Screen.Goals) },
                onNavigateToDebts = { navController.navigate(Screen.Debts) },
                onNavigateToRecurring = { navController.navigate(Screen.RecurringRules()) },
                onNavigateToCategories = { navController.navigate(Screen.Categories) },
                onNavigateToCapacity = { navController.navigate(Screen.Capacity) },
            )
        }
        composable<Screen.Bilan> {
            BilanScreen(
                onNavigateBack = back,
                onNavigateToCapacity = { navController.navigate(Screen.Capacity) },
                onNavigateToDebts = { navController.navigate(Screen.Debts) },
            )
        }
        composable<Screen.Capacity> {
            CapacityScreen(onNavigateBack = back, onNavigateToRecurring = { navController.navigate(Screen.RecurringRules()) })
        }
        composable<Screen.TransactionDetail> {
            val detailRoute: Screen.TransactionDetail = it.toRoute()
            val previous = navController.previousBackStackEntry
            val returnsToJournal = previous?.destination?.hasRoute(Screen.Transactions::class) == true
            TransactionDetailScreen(
                transactionId = detailRoute.transactionId,
                onNavigateBack = back,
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
                },
                onOpenRecurring = { navController.navigate(Screen.RecurringRules()) },
                onOpenDebt = { id -> navController.navigate(Screen.DebtDetail(id)) },
            )
        }
        composable<Screen.WaveInbox> {
            WaveInboxScreen(
                onNavigateBack = back,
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
                onNavigateToRecurringRules = { navController.navigate(Screen.RecurringRules()) },
                onNavigateToGoals = { navController.navigate(Screen.Goals) },
                onNavigateToForecast = { navController.navigate(Screen.Bilan) },
                onNavigateToDebts = { navController.navigate(Screen.Debts) },
                onToggleBottomBar = onToggleBottomBar,
                onNavigateBack = back,
            )
        }
        composable<Screen.Goals> {
            val handle = it.savedStateHandle
            val flash by handle.getStateFlow<String?>(KEY_FLASH, null).collectAsState()
            GoalsScreen(
                flashMessage = flash,
                onFlashShown = { handle[KEY_FLASH] = null },
                onNavigateBack = back,
                onNavigateToDetail = { goalId -> navController.navigate(Screen.GoalDetail(goalId)) },
                onNavigateToDebts = { navController.navigate(Screen.Debts) }
            )
        }
        composable<Screen.GoalDetail> {
            GoalDetailScreen(onNavigateBack = back, onDeleted = { msg ->
                navController.previousBackStackEntry?.savedStateHandle?.set(KEY_FLASH, msg)
                navController.navigateUp()
            })
        }
        composable<Screen.Settings> {
            LocalPlatformUi.current.SettingsScreen(
                SettingsNavigation(
                    onNavigateBack = back,
                    onNavigateToBudgets = { navController.navigate(Screen.Budgets) },
                    onNavigateToRecurringRules = { navController.navigate(Screen.RecurringRules()) },
                    onNavigateToCategories = { navController.navigate(Screen.Categories) },
                    onNavigateToWaveInbox = { navController.navigate(Screen.WaveInbox) },
                )
            )
        }
        composable<Screen.Budgets> {
            BudgetScreen(
                onNavigateBack = back,
                onNavigateToHistory = { navController.navigate(Screen.BudgetHistory) }
            )
        }
        composable<Screen.BudgetHistory> {
            BudgetHistoryScreen(onNavigateBack = back)
        }
        composable<Screen.RecurringRules> { entry ->
            RecurringRulesScreen(onNavigateBack = back, addSalary = entry.toRoute<Screen.RecurringRules>().addSalary)
        }
        composable<Screen.Categories> {
            CategoriesScreen(onNavigateBack = back)
        }
        composable<Screen.Debts> {
            val handle = it.savedStateHandle
            val flash by handle.getStateFlow<String?>(KEY_FLASH, null).collectAsState()
            DebtsScreen(
                flashMessage = flash,
                onFlashShown = { handle[KEY_FLASH] = null },
                onNavigateBack = back,
                onNavigateToDetail = { debtId -> navController.navigate(Screen.DebtDetail(debtId)) }
            )
        }
        composable<Screen.DebtDetail> {
            DebtDetailScreen(onNavigateBack = back, onDeleted = { msg ->
                navController.previousBackStackEntry?.savedStateHandle?.set(KEY_FLASH, msg)
                navController.navigateUp()
            })
        }
    }
}
