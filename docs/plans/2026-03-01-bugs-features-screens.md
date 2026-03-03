# Finora — Bugs, Features & Screens Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Fix 8 bugs, implement 3 features (velocity alerts, loan tracker, calendar), and build 4 screens (budget history, goal detail, data health, annual report entry).

**Architecture:** Clean Architecture (domain → data → presentation). All new logic goes in UseCases, all new state in ViewModels, all new persistence in DAOs → Repositories. Every new screen needs a Screen sealed class entry and a NavGraph composable.

**Tech Stack:** Kotlin 2.1.0, Jetpack Compose + Material3, Hilt, Room, DataStore, WorkManager, Navigation Compose (type-safe), Coroutines + Flow.

---

## TASK 1 — Bug 6: Fix GoalDao REPLACE → proper @Update

**Files:**
- Modify: `app/src/main/kotlin/com/finora/app/data/local/dao/GoalDao.kt`
- Modify: `app/src/main/kotlin/com/finora/app/data/repository/GoalRepositoryImpl.kt`

**Problem:** `GoalRepositoryImpl.updateGoal` calls `dao.insertGoal(goal)` which uses `OnConflictStrategy.REPLACE`.
This silently deletes then re-inserts the row, resetting streak if the caller has a stale object.

**Step 1: Add @Update method to GoalDao**

In `GoalDao.kt`, after the `@Insert` block, add:
```kotlin
@Update
suspend fun updateGoal(goal: Goal)
```

**Step 2: Fix GoalRepositoryImpl**

Change line 13:
```kotlin
// Before
override suspend fun updateGoal(goal: Goal) = dao.insertGoal(goal)
// After
override suspend fun updateGoal(goal: Goal) = dao.updateGoal(goal)
```

**Step 3: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/data/local/dao/GoalDao.kt \
        app/src/main/kotlin/com/finora/app/data/repository/GoalRepositoryImpl.kt
git commit -m "fix: use @Update in GoalDao to prevent silent row replacement"
```

---

## TASK 2 — Bug 8: Fix PredictSalaryUseCase false-positive grouping

**Files:**
- Modify: `app/src/main/kotlin/com/finora/app/domain/usecase/forecast/PredictSalaryUseCase.kt`

**Problem:** The fallback key `"amount_${(tx.amountPositive / 5000) * 5000}"` groups incomes from different merchants in the same ~5000 FCFA bucket, creating phantom salary predictions.

**Step 1: Replace the groupBy key**

Find:
```kotlin
val groups = incomes.groupBy { tx ->
    tx.normalizedMerchant ?: "amount_${(tx.amountPositive / 5000) * 5000}"
}
```

Replace with:
```kotlin
val groups = incomes
    .filter { it.normalizedMerchant != null }
    .groupBy { it.normalizedMerchant!! }
```

This means transactions without a known merchant are excluded from salary prediction entirely (conservative, no false positives). A user with a salary that has no merchant name won't get a prediction — acceptable trade-off vs. wrong predictions.

**Step 2: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/domain/usecase/forecast/PredictSalaryUseCase.kt
git commit -m "fix: exclude merchant-less transactions from salary prediction to prevent false grouping"
```

---

## TASK 3 — Bug 7: Weekly Review rolling 6-day window

**Files:**
- Modify: `app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt`

**Problem:** `showWeeklyReview = today.dayOfWeek == DayOfWeek.SUNDAY && ...` — if the user doesn't open the app on Sunday, they never see their weekly review.

**Step 1: Change the trigger logic**

Find in `HomeViewModel.kt` (inside the `combine` block):
```kotlin
val showWeeklyReview = today.dayOfWeek == DayOfWeek.SUNDAY && meta.weeklyReviewLastShownDate != today.toString()
```

Replace with:
```kotlin
val showWeeklyReview = run {
    val lastShown = meta.weeklyReviewLastShownDate?.let {
        runCatching { LocalDate.parse(it) }.getOrNull()
    }
    lastShown == null || java.time.temporal.ChronoUnit.DAYS.between(lastShown, today) >= 6
}
```

**Step 2: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt
git commit -m "fix: weekly review triggers every 6+ days, not only on Sundays"
```

---

## TASK 4 — Bug 3: Prune old backup files (keep last 5)

**Files:**
- Modify: `app/src/main/kotlin/com/finora/app/domain/usecase/backup/CreateSnapshotUseCase.kt`

**Problem:** Each daily auto-snapshot writes a new `finora_backup_<timestamp>.json` and never deletes old ones. After a year: ~180 MB in `filesDir`.

**Step 1: Add pruning after write**

Inside `invoke()`, after `file.writeText(jsonStr)`, add:
```kotlin
// Prune: keep only the 5 most recent backups
backupDir.listFiles { f -> f.extension == "json" }
    ?.sortedByDescending { it.lastModified() }
    ?.drop(5)
    ?.forEach { it.delete() }
```

**Step 2: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/domain/usecase/backup/CreateSnapshotUseCase.kt
git commit -m "fix: prune backup files keeping only last 5 to prevent unbounded storage growth"
```

---

## TASK 5 — Bug 1: addTransaction O(n) duplicate scan → 72h window

**Files:**
- Modify: `app/src/main/kotlin/com/finora/app/domain/repository/TransactionRepository.kt`
- Modify: `app/src/main/kotlin/com/finora/app/data/repository/TransactionRepositoryImpl.kt`
- Modify: `app/src/main/kotlin/com/finora/app/features/transactions/TransactionsViewModel.kt`

**Problem:** `addTransaction` calls `repository.getAllTransactions().first()` which loads the entire table. `DetectDuplicatesUseCase` then runs Levenshtein across all rows.

**Step 1: Add `getTransactionsSince` to domain repository interface**

In `TransactionRepository.kt`, add:
```kotlin
suspend fun getTransactionsSince(fromEpochMs: Long): List<Transaction>
```

**Step 2: Implement in TransactionRepositoryImpl**

In `TransactionRepositoryImpl.kt`, add:
```kotlin
override suspend fun getTransactionsSince(fromEpochMs: Long): List<Transaction> =
    dao.getTransactionsSince(fromEpochMs)
```

Note: `getTransactionsSince` already exists in `TransactionDao`. This just exposes it through the repository.

**Step 3: Use the 72h window in addTransaction**

In `TransactionsViewModel.kt`, inside `addTransaction`, find:
```kotlin
val allTxs = repository.getAllTransactions().first()
val duplicate = detectDuplicatesUseCase(newTransaction, allTxs)
```

Replace with:
```kotlin
val duplicateWindowMs = System.currentTimeMillis() - 72 * 3600 * 1000L
val recentTxs = repository.getTransactionsSince(duplicateWindowMs)
val duplicate = detectDuplicatesUseCase(newTransaction, recentTxs)
```

**Step 4: Fix balance risk calculation (same block, a few lines below)**

Find:
```kotlin
val currentBalance = allTxs.sumOf { tx ->
    if (tx.type == TransactionType.INCOME) tx.amountPositive else -tx.amountPositive
}
```

Replace with (use the flow-based balance from uiState to avoid a second full load):
```kotlin
// Use all-time data for balance only; this is a O(1) DataStore read from the home state
// Fallback: load all for correctness. This path is infrequent (only called when risk detected).
val allTxsForBalance = repository.getTransactionsSince(0L)
val currentBalance = allTxsForBalance.sumOf { tx ->
    if (tx.type == TransactionType.INCOME) tx.amountPositive else -tx.amountPositive
}
```

Note: `getTransactionsSince(0L)` fetches all as a suspend fun (single shot, no Flow subscription) — still better than `.first()` on a hot Flow.

**Step 5: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/domain/repository/TransactionRepository.kt \
        app/src/main/kotlin/com/finora/app/data/repository/TransactionRepositoryImpl.kt \
        app/src/main/kotlin/com/finora/app/features/transactions/TransactionsViewModel.kt
git commit -m "fix: use 72h window for duplicate detection in addTransaction, avoid full-table scan"
```

---

## TASK 6 — Bug 2: HomeViewModel transactions flow debounce

**Files:**
- Modify: `app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt`

**Problem:** Every single transaction insert (especially Wave batch import) triggers the full `combine` recomputation: forecast (365-day loop), health score, trendPoints rebuild.

**Step 1: Add debounce to the transactions input**

In `HomeViewModel.kt`, the `combine` starts with:
```kotlin
private val computedState = combine(
    transactionRepository.getAllTransactions().distinctUntilChanged(),
    budgetRepository.getAllBudgets().distinctUntilChanged(),
    ...
```

Add a `debounce` on the transactions flow:
```kotlin
private val computedState = combine(
    transactionRepository.getAllTransactions().distinctUntilChanged().debounce(200),
    budgetRepository.getAllBudgets().distinctUntilChanged(),
    recurringRuleRepository.getAllRecurringRules().distinctUntilChanged(),
    goalRepository.getAllGoals().distinctUntilChanged(),
    ...
```

Add the import at the top of the file if not present:
```kotlin
import kotlinx.coroutines.flow.debounce
```

**Step 2: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt
git commit -m "fix: debounce 200ms on transactions flow to batch Wave imports and prevent thrashing"
```

---

## TASK 7 — Bug 4: HealthScoreHistoryRepository (Clean Architecture fix)

**Files:**
- Create: `app/src/main/kotlin/com/finora/app/domain/repository/HealthScoreHistoryRepository.kt`
- Create: `app/src/main/kotlin/com/finora/app/data/repository/HealthScoreHistoryRepositoryImpl.kt`
- Modify: `app/src/main/kotlin/com/finora/app/di/DatabaseModule.kt`
- Modify: `app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt`

**Problem:** `HomeViewModel` injects `HealthScoreHistoryDao` directly, bypassing the repository layer.

**Step 1: Create domain repository interface**

```kotlin
// HealthScoreHistoryRepository.kt
package com.finora.app.domain.repository

import com.finora.app.domain.model.HealthScoreHistory
import kotlinx.coroutines.flow.Flow

interface HealthScoreHistoryRepository {
    fun getAllHistory(): Flow<List<HealthScoreHistory>>
    suspend fun insert(entry: HealthScoreHistory)
    suspend fun pruneOldHistory(thresholdMs: Long)
}
```

**Step 2: Create data repository implementation**

```kotlin
// HealthScoreHistoryRepositoryImpl.kt
package com.finora.app.data.repository

import com.finora.app.data.local.dao.HealthScoreHistoryDao
import com.finora.app.domain.model.HealthScoreHistory
import com.finora.app.domain.repository.HealthScoreHistoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class HealthScoreHistoryRepositoryImpl @Inject constructor(
    private val dao: HealthScoreHistoryDao
) : HealthScoreHistoryRepository {
    override fun getAllHistory(): Flow<List<HealthScoreHistory>> = dao.getAllHistory()
    override suspend fun insert(entry: HealthScoreHistory) = dao.insert(entry)
    override suspend fun pruneOldHistory(thresholdMs: Long) = dao.pruneOldHistory(thresholdMs)
}
```

**Step 3: Register in DatabaseModule**

In `DatabaseModule.kt`, add a new `@Provides` binding after the existing DAO providers:
```kotlin
@Provides
@Singleton
fun provideHealthScoreHistoryRepository(
    dao: com.finora.app.data.local.dao.HealthScoreHistoryDao
): com.finora.app.domain.repository.HealthScoreHistoryRepository =
    com.finora.app.data.repository.HealthScoreHistoryRepositoryImpl(dao)
```

**Step 4: Update HomeViewModel**

Replace the DAO injection:
```kotlin
// Before
private val healthScoreHistoryDao: com.finora.app.data.local.dao.HealthScoreHistoryDao
// After
private val healthScoreHistoryRepository: com.finora.app.domain.repository.HealthScoreHistoryRepository
```

Update the `uiState` property (replace `healthScoreHistoryDao.getAllHistory()` → `healthScoreHistoryRepository.getAllHistory()`):
```kotlin
val uiState: StateFlow<HomeUiState> = combine(
    computedState,
    healthScoreHistoryRepository.getAllHistory().distinctUntilChanged()
) { state, history ->
    state.copy(healthScoreHistory = history.take(30).reversed())
}.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, HomeUiState())
```

Update the `init` block:
```kotlin
init {
    viewModelScope.launch {
        uiState.mapNotNull { it.healthScore?.value }.distinctUntilChanged().collect { score ->
            preferenceManager.setLastHealthScore(score)
            healthScoreHistoryRepository.insert(com.finora.app.domain.model.HealthScoreHistory(score = score))
        }
    }
}
```

**Step 5: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/domain/repository/HealthScoreHistoryRepository.kt \
        app/src/main/kotlin/com/finora/app/data/repository/HealthScoreHistoryRepositoryImpl.kt \
        app/src/main/kotlin/com/finora/app/di/DatabaseModule.kt \
        app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt
git commit -m "fix: introduce HealthScoreHistoryRepository to eliminate DAO injection in HomeViewModel"
```

---

## TASK 8 — Bug 5: Fix safeToSpend / safeToSpendToday contradiction

**Files:**
- Modify: `app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt`

**Problem:** `safeToSpend = buffer - (dailyNeed × daysUntilPayday)` can be 0 while `safeToSpendToday = mathLimit - todayExpense` is non-zero. They use different formulas — contradictory signals.

**Fix:** Align `safeToSpend` (the "total surplus above your daily pace") with `mathLimit` for coherence.

Find in `HomeViewModel.kt`:
```kotlin
val safeToSpend = (buffer - (dailyNeed * daysUntilPayday).toLong()).coerceAtLeast(0L)
val todayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
val todayExpense = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= todayMs }.sumOf { it.amountPositive }

val rawDailyLimit = if (buffer > 0) minOf(habitLimit, mathLimit).coerceAtLeast(0L) else 0L
val safeToSpendToday = (rawDailyLimit - todayExpense).coerceAtLeast(0L)
```

Replace with:
```kotlin
// safeToSpend = how much you can spend today (consistent with safeToSpendToday)
val rawDailyLimit = if (buffer > 0) minOf(habitLimit, mathLimit).coerceAtLeast(0L) else 0L
val todayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
val todayExpense = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= todayMs }.sumOf { it.amountPositive }
val safeToSpendToday = (rawDailyLimit - todayExpense).coerceAtLeast(0L)
// safeToSpend = total discretionary buffer over the remaining period (surplus after pace)
val safeToSpend = (buffer - (rawDailyLimit * daysUntilPayday)).coerceAtLeast(0L)
```

This makes `safeToSpend` the total surplus computed consistently with `rawDailyLimit`, so both metrics tell the same story.

**Commit:**
```bash
git add app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt
git commit -m "fix: align safeToSpend formula with safeToSpendToday to eliminate contradictory signals"
```

---

## TASK 9 — Feature 1: Spending Velocity Alerts Worker

**Files:**
- Create: `app/src/main/kotlin/com/finora/app/data/worker/SpendingVelocityWorker.kt`
- Modify: `app/src/main/kotlin/com/finora/app/FinoraApp.kt`

**Goal:** Notify user when a budget category crosses 50% of its limit before day 15 of the period.

**Step 1: Create SpendingVelocityWorker**

```kotlin
package com.finora.app.data.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finora.app.R
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@HiltWorker
class SpendingVelocityWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            if (!preferenceManager.notificationsEnabled.first()) return@runCatching Result.success()

            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val payday = preferenceManager.paydayDay.first().coerceIn(1, 28)

            val budgets = budgetRepository.getAllBudgets().first()
            val transactions = transactionRepository.getAllTransactions().first()
            val categories = categoryRepository.getAllCategories().first().associateBy { it.id }

            val alerts = mutableListOf<String>()

            budgets.forEach { budget ->
                val periodStart = when (budget.period) {
                    BudgetPeriod.WEEKLY -> today.minusDays(today.dayOfWeek.value.toLong() - 1)
                    BudgetPeriod.MONTHLY -> {
                        val paydayDate = if (payday <= today.lengthOfMonth()) today.withDayOfMonth(payday)
                        else today.withDayOfMonth(today.lengthOfMonth())
                        if (today.isBefore(paydayDate)) paydayDate.minusMonths(1) else paydayDate
                    }
                }
                val periodStartMs = periodStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val dayInPeriod = java.time.temporal.ChronoUnit.DAYS.between(periodStart, today).toInt() + 1
                val periodLength = when (budget.period) {
                    BudgetPeriod.WEEKLY -> 7
                    BudgetPeriod.MONTHLY -> today.lengthOfMonth()
                }
                val midpoint = periodLength / 2

                if (dayInPeriod > midpoint) return@forEach // Past midpoint, no early warning needed

                val spent = transactions
                    .filter { it.type == TransactionType.EXPENSE && it.occurredAt >= periodStartMs }
                    .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                    .sumOf { it.amountPositive }

                val ratio = spent.toDouble() / budget.limitAmount.toDouble()
                if (ratio >= 0.5) {
                    val label = if (budget.scope == BudgetScope.GLOBAL) "Budget global"
                    else categories[budget.categoryId]?.name ?: "Budget"
                    alerts.add("$label: ${(ratio * 100).toInt()}% dépensé à mi-période.")
                }
            }

            if (alerts.isNotEmpty()) {
                ensureChannel()
                val text = alerts.joinToString("\n")
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("⚠ Vitesse de dépense élevée")
                    .setContentText(alerts.first())
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
            }
            Result.success()
        }.getOrElse { Result.retry() }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Alertes de vitesse", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Avertit quand un budget atteint 50% avant mi-période." }
        )
    }

    companion object {
        const val WORK_NAME = "spending_velocity_daily"
        private const val CHANNEL_ID = "finora_spending_velocity"
        private const val NOTIFICATION_ID = 4203
    }
}
```

**Step 2: Schedule in FinoraApp**

In `FinoraApp.kt`, inside `onCreate()`, add:
```kotlin
scheduleSpendingVelocity()
```

Add the import:
```kotlin
import com.finora.app.data.worker.SpendingVelocityWorker
```

Add the method:
```kotlin
private fun scheduleSpendingVelocity() {
    val request = PeriodicWorkRequestBuilder<SpendingVelocityWorker>(1, TimeUnit.DAYS)
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
        .setConstraints(
            Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                .build()
        )
        .build()
    WorkManager.getInstance(this).enqueueUniquePeriodicWork(
        SpendingVelocityWorker.WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request
    )
}
```

**Step 3: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/data/worker/SpendingVelocityWorker.kt \
        app/src/main/kotlin/com/finora/app/FinoraApp.kt
git commit -m "feat: add SpendingVelocityWorker — alerts when budget hits 50% before mid-period"
```

---

## TASK 10 — Feature 3: Loan & Debt Tracker

**Files:**
- Modify: `app/src/main/kotlin/com/finora/app/domain/model/Goal.kt`
- Modify: `app/src/main/kotlin/com/finora/app/features/goals/GoalsViewModel.kt`
- Modify: `app/src/main/kotlin/com/finora/app/features/goals/GoalsScreen.kt`

**Goal:** Add `DEBT` kind to goals so users can track loans/debts with "remaining" display instead of "saved".

**Step 1: Add DEBT to GoalKind**

In `Goal.kt`, update the enum:
```kotlin
enum class GoalKind {
    SAVINGS,
    WEALTH_PATHWAY,
    DEBT
}
```

No DB migration needed: `GoalKind` is stored as TEXT in Room.

**Step 2: Update GoalsViewModel.addGoal display logic**

In `GoalsViewModel.kt`, the `addGoal` method already accepts `kind: GoalKind`. No change needed there.

In the `uiState` combine block, find where `GoalWithEta` is constructed for completed goals:
```kotlin
if (effectiveGoal.isCompleted) {
    GoalWithEta(effectiveGoal, 0.0, "Fortune validée ! ✨", false)
```

Add a DEBT-specific completed label after this:
```kotlin
if (effectiveGoal.isCompleted && effectiveGoal.kind == GoalKind.DEBT) {
    GoalWithEta(effectiveGoal, 0.0, "Dette remboursée ! 🎉", false)
} else if (effectiveGoal.isCompleted) {
    GoalWithEta(effectiveGoal, 0.0, "Fortune validée ! ✨", false)
```

**Step 3: Update GoalsScreen to show DEBT-specific UI**

In `GoalsScreen.kt`, find where the goal progress bar / amount label is displayed. For `GoalKind.DEBT` goals, show:
- Label: "Remboursé: X FCFA / Y FCFA" (instead of "Épargné")
- Progress: `currentAmount / targetAmount` (same as savings — `currentAmount` = amount repaid)
- On the Add Goal sheet, add a "Type" segmented control with options: Épargne / Patrimoine / Dette

In the "Add Goal" bottom sheet, wherever `kind` is set (look for `GoalKind.WEALTH_PATHWAY` default), expose a UI control:
```kotlin
// Add a row with 3 chips/buttons for kind selection
var selectedKind by remember { mutableStateOf(GoalKind.WEALTH_PATHWAY) }
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf(
        GoalKind.SAVINGS to "Épargne",
        GoalKind.WEALTH_PATHWAY to "Patrimoine",
        GoalKind.DEBT to "Dette"
    ).forEach { (kind, label) ->
        FilterChip(
            selected = selectedKind == kind,
            onClick = { selectedKind = kind },
            label = { Text(label) }
        )
    }
}
```

Pass `selectedKind` when calling `viewModel.addGoal(...)`.

For the display label on each goal card, conditionally show:
```kotlin
val progressLabel = if (goal.kind == GoalKind.DEBT) {
    "Remboursé: ${goal.currentAmount.formatFcfa()} / ${goal.targetAmount.formatFcfa()}"
} else {
    "Épargné: ${goal.currentAmount.formatFcfa()} / ${goal.targetAmount.formatFcfa()}"
}
```

**Step 4: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/domain/model/Goal.kt \
        app/src/main/kotlin/com/finora/app/features/goals/GoalsViewModel.kt \
        app/src/main/kotlin/com/finora/app/features/goals/GoalsScreen.kt
git commit -m "feat: add DEBT goal kind for loan/debt tracking with repayment display"
```

---

## TASK 11 — Feature 4: Cashflow Calendar View

**Files:**
- Create: `app/src/main/kotlin/com/finora/app/features/calendar/CalendarViewModel.kt`
- Create: `app/src/main/kotlin/com/finora/app/features/calendar/CalendarScreen.kt`
- Modify: `app/src/main/kotlin/com/finora/app/ui/navigation/NavGraph.kt`
- Modify: `app/src/main/kotlin/com/finora/app/features/home/HomeScreen.kt`

**Goal:** A monthly calendar where each day cell shows income (green), expense (red), and recurring (blue) dots. Tapping a day expands to show its transactions.

**Step 1: CalendarViewModel**

```kotlin
package com.finora.app.features.calendar

import androidx.lifecycle.ViewModel
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class DayActivity(
    val date: LocalDate,
    val hasIncome: Boolean,
    val hasExpense: Boolean,
    val hasRecurring: Boolean,
    val transactions: List<Transaction>
)

data class CalendarUiState(
    val month: YearMonth = YearMonth.now(),
    val days: Map<LocalDate, DayActivity> = emptyMap(),
    val selectedDate: LocalDate? = null
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    private val _month = kotlinx.coroutines.flow.MutableStateFlow(YearMonth.now())

    val uiState: kotlinx.coroutines.flow.StateFlow<CalendarUiState> =
        kotlinx.coroutines.flow.combine(
            _month,
            transactionRepository.getAllTransactions()
        ) { month, transactions ->
            val zoneId = ZoneId.systemDefault()
            val monthStart = month.atDay(1)
            val monthEnd = month.atEndOfMonth()
            val startMs = monthStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val endMs = monthEnd.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

            val grouped = transactions
                .filter { it.occurredAt in startMs until endMs }
                .groupBy { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }

            val days = grouped.mapValues { (_, txs) ->
                DayActivity(
                    date = txs.first().let { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() },
                    hasIncome = txs.any { it.type == TransactionType.INCOME },
                    hasExpense = txs.any { it.type == TransactionType.EXPENSE },
                    hasRecurring = txs.any { it.source == "recurring" },
                    transactions = txs.sortedByDescending { it.occurredAt }
                )
            }
            CalendarUiState(month = month, days = days)
        }.kotlinx.coroutines.flow.stateIn(
            scope = androidx.lifecycle.viewModelScope,
            started = kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000),
            initialValue = CalendarUiState()
        )

    private val _selectedDate = kotlinx.coroutines.flow.MutableStateFlow<LocalDate?>(null)
    val selectedDate = _selectedDate.asStateFlow()

    fun previousMonth() { _month.value = _month.value.minusMonths(1) }
    fun nextMonth() { _month.value = _month.value.plusMonths(1) }
    fun selectDate(date: LocalDate) {
        _selectedDate.value = if (_selectedDate.value == date) null else date
    }
}
```

Note: The `stateIn` import pattern follows existing ViewModels exactly. Clean this up to use normal imports.

**Step 2: CalendarScreen** (simplified — adapt to FinoraDesignSystem)

```kotlin
package com.finora.app.features.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.formatFcfa
import com.finora.app.domain.model.TransactionType
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(
    onNavigateBack: () -> Unit,
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Calendrier") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                // Month navigator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.previousMonth() }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Mois précédent")
                    }
                    Text(
                        text = uiState.month.month.getDisplayName(TextStyle.FULL, Locale.FRENCH).replaceFirstChar { it.uppercase() } +
                               " ${uiState.month.year}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { viewModel.nextMonth() }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Mois suivant")
                    }
                }
            }

            item {
                // Day-of-week header
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim").forEach { d ->
                        Text(
                            text = d,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                // Calendar grid
                val month = uiState.month
                val firstDay = month.atDay(1)
                val startOffset = firstDay.dayOfWeek.value - 1 // Monday = 1
                val totalDays = month.lengthOfMonth()
                val cells = startOffset + totalDays
                val rows = (cells + 6) / 7

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (row in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (col in 0..6) {
                                val cellIndex = row * 7 + col
                                val dayNumber = cellIndex - startOffset + 1
                                val isValid = dayNumber in 1..totalDays
                                val date = if (isValid) month.atDay(dayNumber) else null
                                val activity = date?.let { uiState.days[it] }
                                val isSelected = date == selectedDate
                                val isToday = date == LocalDate.now()

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                                isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                                else -> Color.Transparent
                                            }
                                        )
                                        .then(if (date != null) Modifier.clickable { viewModel.selectDate(date) } else Modifier),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (date != null) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = dayNumber.toString(),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (activity != null) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    if (activity.hasIncome) Box(Modifier.size(4.dp).background(Color(0xFF4CAF50), CircleShape))
                                                    if (activity.hasExpense) Box(Modifier.size(4.dp).background(Color(0xFFF44336), CircleShape))
                                                    if (activity.hasRecurring) Box(Modifier.size(4.dp).background(Color(0xFF2196F3), CircleShape))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Legend
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(Color(0xFF4CAF50), CircleShape))
                        Text("Revenu", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(Color(0xFFF44336), CircleShape))
                        Text("Dépense", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(Color(0xFF2196F3), CircleShape))
                        Text("Récurrent", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Selected day detail
            selectedDate?.let { date ->
                val activity = uiState.days[date]
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        text = "${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, Locale.FRENCH).lowercase()}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (activity == null) {
                    item { Text("Aucune transaction ce jour.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    items(activity.transactions) { tx ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(tx.merchant ?: tx.note ?: "Transaction", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = (if (tx.type == TransactionType.INCOME) "+" else "-") + tx.amountPositive.formatFcfa(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (tx.type == TransactionType.INCOME) Color(0xFF4CAF50) else Color(0xFFF44336)
                            )
                        }
                    }
                }
            }
        }
    }
}
```

**Step 3: Add Screen.Calendar to NavGraph**

In `NavGraph.kt`, add to the `Screen` sealed interface:
```kotlin
@Serializable data object Calendar : Screen
```

Add composable route:
```kotlin
composable<Screen.Calendar> {
    com.finora.app.features.calendar.CalendarScreen(
        onNavigateBack = { navController.navigateUp() }
    )
}
```

**Step 4: Add navigation from HomeScreen**

In `HomeScreen.kt`, add a calendar icon button in the header/toolbar area. Pass `onNavigateToCalendar: () -> Unit` as a parameter and call it. In `NavGraph.kt` inside the `HomeScreen` composable call, pass:
```kotlin
onNavigateToCalendar = { navController.navigate(Screen.Calendar) }
```

**Step 5: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/features/calendar/ \
        app/src/main/kotlin/com/finora/app/ui/navigation/NavGraph.kt \
        app/src/main/kotlin/com/finora/app/features/home/HomeScreen.kt
git commit -m "feat: add Cashflow Calendar screen with daily income/expense/recurring dot indicators"
```

---

## TASK 12 — Screen 2: Budget History Screen

**Files:**
- Create: `app/src/main/kotlin/com/finora/app/features/budgets/BudgetHistoryViewModel.kt`
- Create: `app/src/main/kotlin/com/finora/app/features/budgets/BudgetHistoryScreen.kt`
- Modify: `app/src/main/kotlin/com/finora/app/ui/navigation/NavGraph.kt`
- Modify: `app/src/main/kotlin/com/finora/app/features/budgets/BudgetScreen.kt`

**Goal:** For each budget, show a 3-month bar chart of spend vs. limit to answer "am I trending better or worse?"

**Step 1: BudgetHistoryViewModel**

```kotlin
package com.finora.app.features.budgets

import androidx.lifecycle.ViewModel
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.*
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class BudgetPeriodHistory(
    val label: String,
    val spent: Long,
    val limit: Long,
    val isOver: Boolean = spent > limit
)

data class BudgetHistoryEntry(
    val budget: Budget,
    val categoryName: String,
    val periods: List<BudgetPeriodHistory>
)

data class BudgetHistoryUiState(
    val entries: List<BudgetHistoryEntry> = emptyList()
)

@HiltViewModel
class BudgetHistoryViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    val uiState: StateFlow<BudgetHistoryUiState> = combine(
        budgetRepository.getAllBudgets(),
        transactionRepository.getAllTransactions(),
        categoryRepository.getAllCategories(),
        preferenceManager.paydayDay
    ) { budgets, transactions, categories, payday ->
        val catMap = categories.associateBy { it.id }
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)

        val entries = budgets.map { budget ->
            val periods = mutableListOf<BudgetPeriodHistory>()
            // Build last 3 period windows
            repeat(3) { i ->
                val (start, end, label) = when (budget.period) {
                    BudgetPeriod.WEEKLY -> {
                        val weekStart = today.minusDays(today.dayOfWeek.value.toLong() - 1).minusWeeks(i.toLong())
                        val weekEnd = weekStart.plusDays(6)
                        Triple(weekStart, weekEnd, "S-$i")
                    }
                    BudgetPeriod.MONTHLY -> {
                        val month = YearMonth.from(today).minusMonths(i.toLong())
                        val paydayDate = month.atDay(payday.coerceIn(1, month.lengthOfMonth()))
                        val nextPayday = if (i == 0) {
                            val current = YearMonth.from(today).atDay(payday.coerceIn(1, today.lengthOfMonth()))
                            if (today.isBefore(current)) current.minusMonths(1) else current
                        } else {
                            val m = YearMonth.from(today).minusMonths(i.toLong() - 1)
                            m.atDay(payday.coerceIn(1, m.lengthOfMonth()))
                        }
                        val periodStart = nextPayday.minusMonths(i.toLong())
                        val periodEnd = nextPayday.minusMonths(i.toLong() - 1L).minusDays(1)
                        val lbl = periodStart.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
                        Triple(periodStart, periodEnd, lbl)
                    }
                }
                val startMs = start.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val endMs = end.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                val spent = transactions
                    .filter { it.type == TransactionType.EXPENSE }
                    .filter { it.occurredAt in startMs until endMs }
                    .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                    .sumOf { it.amountPositive }
                periods.add(BudgetPeriodHistory(label = label, spent = spent, limit = budget.limitAmount))
            }
            BudgetHistoryEntry(
                budget = budget,
                categoryName = if (budget.scope == BudgetScope.GLOBAL) "Global"
                else catMap[budget.categoryId]?.name ?: "Budget",
                periods = periods.reversed()
            )
        }
        BudgetHistoryUiState(entries = entries)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BudgetHistoryUiState())
}
```

**Step 2: BudgetHistoryScreen**

```kotlin
package com.finora.app.features.budgets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.formatFcfa

@Composable
fun BudgetHistoryScreen(
    onNavigateBack: () -> Unit,
    viewModel: BudgetHistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Historique des budgets") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.entries.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 64.dp), contentAlignment = Alignment.Center) {
                        Text("Aucun budget configuré.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(uiState.entries) { entry ->
                BudgetHistoryCard(entry)
            }
        }
    }
}

@Composable
private fun BudgetHistoryCard(entry: BudgetHistoryEntry) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(entry.categoryName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Limite: ${entry.budget.limitAmount.formatFcfa()}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            // Bar chart
            val colorGood = Color(0xFF4CAF50)
            val colorOver = Color(0xFFF44336)
            val barHeight = 32.dp
            val maxSpent = entry.periods.maxOfOrNull { it.spent }?.toFloat() ?: 1f
            val maxValue = maxOf(maxSpent, entry.budget.limitAmount.toFloat())

            Row(
                modifier = Modifier.fillMaxWidth().height(barHeight + 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                entry.periods.forEach { period ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        val ratio = (period.spent.toFloat() / maxValue).coerceIn(0.02f, 1f)
                        val limitRatio = (period.limit.toFloat() / maxValue).coerceIn(0.01f, 1f)
                        Box(modifier = Modifier.fillMaxWidth().height(barHeight), contentAlignment = Alignment.BottomCenter) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                // Limit line
                                val limitY = size.height * (1f - limitRatio)
                                drawLine(
                                    color = Color.Gray.copy(alpha = 0.5f),
                                    start = Offset(0f, limitY),
                                    end = Offset(size.width, limitY),
                                    strokeWidth = 2f
                                )
                                // Bar
                                val barTop = size.height * (1f - ratio)
                                drawRect(
                                    color = if (period.isOver) colorOver else colorGood,
                                    topLeft = Offset(size.width * 0.1f, barTop),
                                    size = Size(size.width * 0.8f, size.height - barTop)
                                )
                            }
                        }
                        Text(period.label, style = MaterialTheme.typography.labelSmall)
                        Text(
                            period.spent.formatFcfa(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (period.isOver) colorOver else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
```

**Step 3: Add route to NavGraph**

In `Screen` sealed interface, add:
```kotlin
@Serializable data object BudgetHistory : Screen
```

In `FinoraNavHost`, add:
```kotlin
composable<Screen.BudgetHistory> {
    com.finora.app.features.budgets.BudgetHistoryScreen(
        onNavigateBack = { navController.navigateUp() }
    )
}
```

Update the existing `BudgetScreen` composable call to pass a navigation callback:
```kotlin
composable<Screen.Budgets> {
    BudgetScreen(
        onNavigateBack = { navController.navigateUp() },
        onNavigateToHistory = { navController.navigate(Screen.BudgetHistory) }
    )
}
```

**Step 4: Add "Historique" button in BudgetScreen**

In `BudgetScreen.kt`, add `onNavigateToHistory: () -> Unit` parameter to the composable. In the `TopAppBar` or near the top of the screen, add:
```kotlin
TextButton(onClick = onNavigateToHistory) {
    Text("Historique")
}
```

**Step 5: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/features/budgets/BudgetHistoryViewModel.kt \
        app/src/main/kotlin/com/finora/app/features/budgets/BudgetHistoryScreen.kt \
        app/src/main/kotlin/com/finora/app/ui/navigation/NavGraph.kt \
        app/src/main/kotlin/com/finora/app/features/budgets/BudgetScreen.kt
git commit -m "feat: add Budget History screen with 3-period bar chart trend"
```

---

## TASK 13 — Screen 3: Goal Detail Screen

**Files:**
- Create: `app/src/main/kotlin/com/finora/app/features/goals/GoalDetailViewModel.kt`
- Create: `app/src/main/kotlin/com/finora/app/features/goals/GoalDetailScreen.kt`
- Modify: `app/src/main/kotlin/com/finora/app/ui/navigation/NavGraph.kt`
- Modify: `app/src/main/kotlin/com/finora/app/features/goals/GoalsScreen.kt`

**Goal:** Full detail view per goal: progress bar, streak, contribution history (via transactions tagged to this goal), projected completion date, and a "Contribuer" CTA.

**Step 1: GoalDetailViewModel**

```kotlin
package com.finora.app.features.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.navigation.toRoute
import com.finora.app.domain.model.*
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class GoalDetailUiState(
    val goal: Goal? = null,
    val currentAmount: Long = 0L,
    val isCompleted: Boolean = false,
    val projectedCompletionLabel: String = "",
    val streakLabel: String = "",
    val progressFraction: Float = 0f
)

@HiltViewModel
class GoalDetailViewModel @Inject constructor(
    private val goalRepository: GoalRepository,
    private val transactionRepository: TransactionRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val goalId: Long = savedStateHandle.toRoute<com.finora.app.ui.navigation.Screen.GoalDetail>().goalId

    val uiState: StateFlow<GoalDetailUiState> = combine(
        goalRepository.getAllGoals().map { it.find { g -> g.id == goalId } },
        transactionRepository.getAllTransactions()
    ) { goal, transactions ->
        if (goal == null) return@combine GoalDetailUiState()

        val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val totalBalance = income - expense

        // Allocate balance to goals by priority (same logic as GoalsViewModel)
        var remaining = totalBalance
        var allocatedToThisGoal = 0L
        val allGoals = goalRepository.getAllGoals().first().sortedBy { it.targetAmount }
        for (g in allGoals) {
            val alloc = remaining.coerceAtLeast(0L).coerceAtMost(g.targetAmount)
            if (g.id == goalId) { allocatedToThisGoal = alloc; break }
            remaining -= alloc
        }

        val isCompleted = allocatedToThisGoal >= goal.targetAmount
        val fraction = (allocatedToThisGoal.toDouble() / goal.targetAmount.toDouble()).coerceIn(0.0, 1.0).toFloat()

        // Projected completion: based on 30-day surplus trend
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val thirtyDaysAgoMs = today.minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val recentIncome = transactions.filter { it.type == TransactionType.INCOME && it.occurredAt >= thirtyDaysAgoMs }.sumOf { it.amountPositive }
        val recentExpense = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= thirtyDaysAgoMs }.sumOf { it.amountPositive }
        val monthlySurplus = recentIncome - recentExpense
        val remaining2 = (goal.targetAmount - allocatedToThisGoal).coerceAtLeast(0L)
        val projectedLabel = when {
            isCompleted -> "Objectif atteint !"
            monthlySurplus <= 0 -> "Impossible avec le surplus actuel"
            else -> {
                val months = (remaining2.toDouble() / monthlySurplus.toDouble()).toLong().coerceAtLeast(1L)
                val completionDate = today.plusMonths(months)
                "Estimé: ${completionDate.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${completionDate.year}"
            }
        }

        val streakLabel = when {
            goal.streakCount == 0 -> "Pas encore de streak"
            goal.streakCount == 1 -> "1 mois consécutif"
            else -> "${goal.streakCount} mois consécutifs 🔥"
        }

        GoalDetailUiState(
            goal = goal,
            currentAmount = allocatedToThisGoal,
            isCompleted = isCompleted,
            projectedCompletionLabel = projectedLabel,
            streakLabel = streakLabel,
            progressFraction = fraction
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GoalDetailUiState())
}
```

**Step 2: GoalDetailScreen**

```kotlin
package com.finora.app.features.goals

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.formatFcfa
import com.finora.app.domain.model.GoalKind

@Composable
fun GoalDetailScreen(
    onNavigateBack: () -> Unit,
    viewModel: GoalDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val goal = uiState.goal ?: return

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(goal.name) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Kind chip
            val kindLabel = when (goal.kind) {
                GoalKind.SAVINGS -> "Épargne"
                GoalKind.WEALTH_PATHWAY -> "Patrimoine"
                GoalKind.DEBT -> "Dette"
            }
            AssistChip(onClick = {}, label = { Text(kindLabel) })

            // Progress card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val progressLabel = if (goal.kind == GoalKind.DEBT) "Remboursé" else "Épargné"
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(progressLabel, style = MaterialTheme.typography.labelMedium)
                        Text("${uiState.currentAmount.formatFcfa()} / ${goal.targetAmount.formatFcfa()}", style = MaterialTheme.typography.labelMedium)
                    }
                    LinearProgressIndicator(
                        progress = { uiState.progressFraction },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = if (goal.kind == GoalKind.DEBT) Color(0xFFF44336) else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${(uiState.progressFraction * 100).toInt()}% complété",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Projection card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Projection", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(uiState.projectedCompletionLabel, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Streak card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Constance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(uiState.streakLabel, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Deadline
            goal.deadline?.let { dlMs ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Échéance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        val dlDate = java.time.Instant.ofEpochMilli(dlMs)
                            .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), dlDate)
                        Text(
                            if (daysLeft >= 0) "Dans $daysLeft jours (${dlDate})"
                            else "Dépassée le $dlDate",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (daysLeft < 0) Color(0xFFF44336) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
```

**Step 3: Add Screen.GoalDetail to NavGraph**

In `Screen` sealed interface:
```kotlin
@Serializable data class GoalDetail(val goalId: Long) : Screen
```

In `FinoraNavHost`:
```kotlin
composable<Screen.GoalDetail> {
    com.finora.app.features.goals.GoalDetailScreen(
        onNavigateBack = { navController.navigateUp() }
    )
}
```

Update the existing `GoalsScreen` composable call to pass a navigation callback:
```kotlin
composable<Screen.Goals> {
    GoalsScreen(
        onNavigateToDetail = { goalId -> navController.navigate(Screen.GoalDetail(goalId)) }
    )
}
```

**Step 4: Wire tap in GoalsScreen**

In `GoalsScreen.kt`, add `onNavigateToDetail: (Long) -> Unit = {}` parameter. On each goal card, add `Modifier.clickable { onNavigateToDetail(goal.id) }`.

**Step 5: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/features/goals/GoalDetailViewModel.kt \
        app/src/main/kotlin/com/finora/app/features/goals/GoalDetailScreen.kt \
        app/src/main/kotlin/com/finora/app/ui/navigation/NavGraph.kt \
        app/src/main/kotlin/com/finora/app/features/goals/GoalsScreen.kt
git commit -m "feat: add Goal Detail screen with progress, streak, projection, and deadline"
```

---

## TASK 14 — Screen 4: Data Health Dashboard

**Files:**
- Create: `app/src/main/kotlin/com/finora/app/features/settings/DataHealthViewModel.kt`
- Create: `app/src/main/kotlin/com/finora/app/features/settings/DataHealthScreen.kt`
- Modify: `app/src/main/kotlin/com/finora/app/ui/navigation/NavGraph.kt`
- Modify: `app/src/main/kotlin/com/finora/app/features/settings/SettingsScreen.kt`

**Goal:** Surface data quality stats: uncategorized %, backup age, duplicate events, DB size, worker last-run timestamps.

**Step 1: DataHealthViewModel**

```kotlin
package com.finora.app.features.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class DataHealthUiState(
    val totalTransactions: Int = 0,
    val uncategorizedCount: Int = 0,
    val uncategorizedPercent: Int = 0,
    val backupCount: Int = 0,
    val lastBackupLabel: String = "Jamais",
    val backupsDirSizeKb: Long = 0L,
    val lastRecurringRunLabel: String = "—",
    val lastAnalyticsRunLabel: String = "—",
    val lastReminderRunLabel: String = "—",
    val defaultCategoryId: Long = 1L
)

@HiltViewModel
class DataHealthViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault())

    val uiState: StateFlow<DataHealthUiState> = combine(
        transactionRepository.getAllTransactions(),
        categoryRepository.getAllCategories(),
        combine(
            preferenceManager.lastBackupEpochMs,
            preferenceManager.analyticsRefreshLastRunEpochMs,
            preferenceManager.reminderLastRunEpochMs,
            preferenceManager.recurringLastFailureEpochMs
        ) { a, b, c, d -> listOf(a, b, c, d) }
    ) { transactions, categories, prefs ->
        val defaultCatId = categories.find { it.name.equals("Sans catégorie", ignoreCase = true) }?.id ?: 1L
        val uncategorized = transactions.filter { it.categoryId == defaultCatId }
        val percent = if (transactions.isNotEmpty()) (uncategorized.size * 100 / transactions.size) else 0

        val backupDir = File(context.filesDir, "backups")
        val backupFiles = backupDir.listFiles { f -> f.extension == "json" }?.sortedByDescending { it.lastModified() } ?: emptyList()
        val backupSizeKb = backupFiles.sumOf { it.length() } / 1024

        val lastBackup = prefs[0]
        val lastAnalytics = prefs[1]
        val lastReminder = prefs[2]

        DataHealthUiState(
            totalTransactions = transactions.size,
            uncategorizedCount = uncategorized.size,
            uncategorizedPercent = percent,
            backupCount = backupFiles.size,
            lastBackupLabel = lastBackup?.let { fmt.format(Instant.ofEpochMilli(it)) } ?: "Jamais",
            backupsDirSizeKb = backupSizeKb,
            lastAnalyticsRunLabel = lastAnalytics?.let { fmt.format(Instant.ofEpochMilli(it)) } ?: "—",
            lastReminderRunLabel = lastReminder?.let { fmt.format(Instant.ofEpochMilli(it)) } ?: "—",
            defaultCategoryId = defaultCatId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DataHealthUiState())
}
```

**Step 2: DataHealthScreen**

```kotlin
package com.finora.app.features.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun DataHealthScreen(
    onNavigateBack: () -> Unit,
    viewModel: DataHealthViewModel = hiltViewModel()
) {
    val s by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Santé des données") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text("Vue d'ensemble", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HealthRow("Transactions totales", "${s.totalTransactions}", isGood = true)
                        HorizontalDivider()
                        HealthRow(
                            label = "Sans catégorie",
                            value = "${s.uncategorizedCount} (${s.uncategorizedPercent}%)",
                            isGood = s.uncategorizedPercent < 10,
                            badColor = Color(0xFFF57C00)
                        )
                    }
                }
            }

            item { Text("Sauvegardes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HealthRow("Dernière sauvegarde", s.lastBackupLabel, isGood = s.lastBackupLabel != "Jamais")
                        HorizontalDivider()
                        HealthRow("Fichiers de sauvegarde", "${s.backupCount} (${s.backupsDirSizeKb} Ko)", isGood = s.backupCount > 0)
                    }
                }
            }

            item { Text("Workers en arrière-plan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HealthRow("Analytics", s.lastAnalyticsRunLabel, isGood = s.lastAnalyticsRunLabel != "—")
                        HorizontalDivider()
                        HealthRow("Rappels", s.lastReminderRunLabel, isGood = s.lastReminderRunLabel != "—")
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String, isGood: Boolean, badColor: Color = Color(0xFFF44336)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (isGood) Color(0xFF4CAF50) else badColor
        )
    }
}
```

**Step 3: Add route to NavGraph**

In `Screen` sealed interface:
```kotlin
@Serializable data object DataHealth : Screen
```

In `FinoraNavHost`:
```kotlin
composable<Screen.DataHealth> {
    com.finora.app.features.settings.DataHealthScreen(
        onNavigateBack = { navController.navigateUp() }
    )
}
```

Update `SettingsScreen` composable call to pass navigation:
```kotlin
composable<Screen.Settings> {
    SettingsScreen(
        onNavigateToBudgets = { navController.navigate(Screen.Budgets) },
        onNavigateToRecurringRules = { navController.navigate(Screen.RecurringRules) },
        onNavigateToCategories = { navController.navigate(Screen.Categories) },
        onNavigateToWaveInbox = { navController.navigate(Screen.WaveInbox) },
        onNavigateToDataHealth = { navController.navigate(Screen.DataHealth) }
    )
}
```

**Step 4: Add entry in SettingsScreen**

In `SettingsScreen.kt`, add `onNavigateToDataHealth: () -> Unit` parameter. Add a `ListItem` or `TextButton` in the relevant settings section:
```kotlin
ListItem(
    headlineContent = { Text("Santé des données") },
    supportingContent = { Text("Catégories manquantes, sauvegardes, workers") },
    modifier = Modifier.clickable { onNavigateToDataHealth() }
)
```

**Step 5: Screen 5 — Annual Report Settings entry**

Since `Screen.AnnualReport` is already wired from Home, also add it to Settings for discoverability:

In `SettingsScreen.kt` (same `onNavigateToAnnualReport: () -> Unit` parameter added):
```kotlin
ListItem(
    headlineContent = { Text("Rapport annuel") },
    supportingContent = { Text("Résumé complet de l'année financière") },
    modifier = Modifier.clickable { onNavigateToAnnualReport() }
)
```

In `NavGraph.kt`, update SettingsScreen composable call:
```kotlin
composable<Screen.Settings> {
    SettingsScreen(
        ...,
        onNavigateToDataHealth = { navController.navigate(Screen.DataHealth) },
        onNavigateToAnnualReport = { navController.navigate(Screen.AnnualReport) }
    )
}
```

**Step 6: Commit**
```bash
git add app/src/main/kotlin/com/finora/app/features/settings/DataHealthViewModel.kt \
        app/src/main/kotlin/com/finora/app/features/settings/DataHealthScreen.kt \
        app/src/main/kotlin/com/finora/app/ui/navigation/NavGraph.kt \
        app/src/main/kotlin/com/finora/app/features/settings/SettingsScreen.kt
git commit -m "feat: add Data Health Dashboard and Annual Report entry in Settings"
```

---

## Execution Order Summary

| Task | Category | Impact | Files touched |
|------|----------|--------|---------------|
| 1    | Bug 6    | Low    | GoalDao, GoalRepositoryImpl |
| 2    | Bug 8    | Low    | PredictSalaryUseCase |
| 3    | Bug 7    | Low    | HomeViewModel |
| 4    | Bug 3    | Medium | CreateSnapshotUseCase |
| 5    | Bug 1    | High   | TransactionRepository, TransactionRepositoryImpl, TransactionsViewModel |
| 6    | Bug 2    | Medium | HomeViewModel |
| 7    | Bug 4    | Medium | New HealthScoreHistoryRepository, DatabaseModule, HomeViewModel |
| 8    | Bug 5    | Low    | HomeViewModel |
| 9    | Feat 1   | Medium | New SpendingVelocityWorker, FinoraApp |
| 10   | Feat 3   | Medium | Goal, GoalsViewModel, GoalsScreen |
| 11   | Feat 4   | High   | New CalendarViewModel+Screen, NavGraph, HomeScreen |
| 12   | Screen 2 | High   | New BudgetHistoryViewModel+Screen, NavGraph, BudgetScreen |
| 13   | Screen 3 | High   | New GoalDetailViewModel+Screen, NavGraph, GoalsScreen |
| 14   | Screen 4+5 | High | New DataHealthViewModel+Screen, NavGraph, SettingsScreen |
