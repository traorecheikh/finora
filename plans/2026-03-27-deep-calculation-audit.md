# Deep Calculation Audit

Date: 2026-03-27
Workspace: `/Users/macbook/Playground/Finance`
Method: direct local code audit plus targeted unit-test execution
Scope: home metrics, assistant metrics, insights, spending capacity, forecast, health score, goals, debts, and math test coverage
Status: completed

## Executive Summary

The app does not have one financial model. It has multiple independent calculation engines with different time windows, different source filters, different optimism rules, and different UI labels.

The main failure is structural:

1. Home, Assistant, Insights, Forecast, Spending Capacity, Health, Goals, and Debts all compute money state separately.
2. The app mixes raw ledger truth, smoothed heuristics, and predictive simulation without clearly separating them.
3. Several user-facing labels claim periods or formulas that the code does not actually use.
4. The existing unit-test layer is partially broken, partially stale, and too weak to guard regressions in the most important math paths.

## Confirmed Critical Findings

### 1. Daily safe-to-spend double-counts today's expenses

- `ComputeSpendingCapacityUseCase` derives `bufferUntilPayday` from `currentBalance`, then subtracts `todayExpense` again when computing `dailySafeSpend`.
- Since today's expenses have already reduced `currentBalance`, the same spend is counted twice.
- Files:
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCase.kt:81`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCase.kt:85`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCase.kt:90`

### 2. Large real expenses are intentionally softened before they reach forecast, burn rate, and health

- `ExpenseWindowProfile` caps large expenses at an inferred outlier threshold instead of keeping raw spend.
- Forecast and spending-capacity both consume the adjusted totals, so real one-off cash hits can disappear from user-facing math.
- This is not accidental. The tests explicitly protect that optimism.
- Files:
  - `app/src/main/kotlin/com/finora/app/domain/usecase/shared/ExpenseWindowProfile.kt:37`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/shared/ExpenseWindowProfile.kt:45`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/forecast/ComputeForecastUseCase.kt:76`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCase.kt:92`
  - `app/src/test/kotlin/com/finora/app/domain/usecase/forecast/ComputeForecastUseCaseTest.kt:113`
  - `app/src/test/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCaseTest.kt:21`

### 3. The same transaction set is filtered differently depending on the screen

- Home and Assistant include all sources in their rolling windows.
- Insights excludes `source == "initial"` for some 30-day metrics.
- Forecast excludes `initial` for coverage and recent income, but spending-capacity still counts those entries in budget and today's expense math.
- Result: the same imported/opening transactions can change balance, flow, forecast confidence, and safe-spend differently across surfaces.
- Files:
  - `app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt:159`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:159`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt:85`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/forecast/ComputeForecastUseCase.kt:87`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/shared/ExpenseWindowProfile.kt:31`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCase.kt:51`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCase.kt:86`

### 4. “Month” does not mean one thing in this app

- Spending-capacity budgets use payday-to-payday monthly logic.
- Home and Assistant compute “month” from calendar month start.
- Insights label rolling 30-day logic as `ce mois`.
- Result: “monthly flow”, “budget pressure”, and “this month” messages are not comparable even when shown together.
- Files:
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCase.kt:41`
  - `app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt:159`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:171`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt:77`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt:105`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt:180`

### 5. Insights suppress recent warnings using an all-time balance heuristic

- `GenerateInsightsUseCase` computes `currentBalance` from full-history income minus expense.
- It then uses `currentBalance > expense30 * 10` as `isStartingMonthPanic` to suppress 30-day alerts.
- Old/imported balance can therefore mute warnings about current overspending or missing income.
- Files:
  - `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt:81`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt:103`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt:105`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt:139`

### 6. Health score mixes stale and incompatible horizons

- `monthlyExpenses` is anchored to `latestObservedDate`, not the real current date, so the 30-day expense window can go stale after quiet periods.
- The same score then mixes that 30-day expense view with an all-time savings rate.
- `deltaReasons` are not real delta explanations; they are generic low/high component messages whenever `previousScore` exists.
- Files:
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeHealthScoreUseCase.kt:23`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeHealthScoreUseCase.kt:26`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeHealthScoreUseCase.kt:33`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeHealthScoreUseCase.kt:101`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeHealthScoreUseCase.kt:136`

### 7. Assistant has real state bugs, not just bad heuristics

- `netFlow30d` and `isNetFlow30dSafe` are defined in state but never assigned, so they stay at defaults.
- `isNetFlowMonthSafe` is driven by a 30-day heuristic, not month-to-date flow.
- Debt changes are not part of the main reactive combine chain; debt-only changes can leave assistant insights stale.
- Files:
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:81`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:169`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:175`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:331`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:388`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:402`

### 8. Assistant UI copy claims a formula the code does not use

- `treasuryMargin` and `monthlyDisposableIncome` are both set to `bufferUntilPayday`.
- `bufferUntilPayday` is `currentBalance - recurringUntilPayday`; it does not subtract habitual monthly expenses or budget overshoots.
- The Assistant screen explainer says the opposite.
- Files:
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:222`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:398`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt:400`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCase.kt:81`
  - `app/src/main/kotlin/com/finora/app/features/assistant/AssistantScreen.kt:253`

### 9. Goals ignore saved priority and understate pressure

- Goal allocation is driven by `targetAmount` ordering, not the persisted `priority`.
- `reorderGoals` updates priority in storage, but the math ignores it.
- Goal detail floors projected months and required monthly effort instead of rounding up, which makes the schedule look easier than it is.
- Files:
  - `app/src/main/kotlin/com/finora/app/domain/model/Goal.kt:23`
  - `app/src/main/kotlin/com/finora/app/features/goals/GoalsViewModel.kt:60`
  - `app/src/main/kotlin/com/finora/app/features/goals/GoalsViewModel.kt:165`
  - `app/src/main/kotlin/com/finora/app/features/goals/GoalDetailViewModel.kt:60`
  - `app/src/main/kotlin/com/finora/app/features/goals/GoalDetailViewModel.kt:80`
  - `app/src/main/kotlin/com/finora/app/features/goals/GoalDetailViewModel.kt:89`

### 10. Debt plans can be mathematically impossible and workflow integrity is weak

- Reimbursement plans use floor-biased division, so `amountPerPeriod * totalPeriods` can be less than the debt amount.
- Payoff date is advanced one cadence too far.
- Manual completion paths do not disable the recurring rule, so paid debts can keep generating scheduled expenses.
- New debts can leave their recurring rule unlinked because the code backfills `debtId` only if the flow has already emitted the fresh rule.
- Files:
  - `app/src/main/kotlin/com/finora/app/domain/usecase/debt/SuggestDebtReimbursementUseCase.kt:33`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/debt/SuggestDebtReimbursementUseCase.kt:40`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/debt/SuggestDebtReimbursementUseCase.kt:48`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/debt/SuggestDebtReimbursementUseCase.kt:56`
  - `app/src/main/kotlin/com/finora/app/domain/usecase/debt/ComputeDebtMetricsUseCase.kt:48`
  - `app/src/main/kotlin/com/finora/app/features/debts/DebtsViewModel.kt:86`
  - `app/src/main/kotlin/com/finora/app/features/debts/DebtsViewModel.kt:116`
  - `app/src/main/kotlin/com/finora/app/features/debts/DebtsViewModel.kt:124`
  - `app/src/main/kotlin/com/finora/app/features/debts/DebtsViewModel.kt:144`
  - `app/src/main/kotlin/com/finora/app/features/debts/DebtDetailViewModel.kt:45`

### 11. Forecast setup gating is stubbed

- `projectionSetupStatus` ignores its input and always returns complete.
- Any UX or validation path that relies on it is not checking real conditions.
- Files:
  - `app/src/main/kotlin/com/finora/app/domain/usecase/forecast/ComputeForecastUseCase.kt:314`

## Structural Diagnosis

### 1. No canonical financial state

The app has parallel finance engines in:

- `app/src/main/kotlin/com/finora/app/features/home/HomeViewModel.kt`
- `app/src/main/kotlin/com/finora/app/features/assistant/AssistantViewModel.kt`
- `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt`
- `app/src/main/kotlin/com/finora/app/domain/usecase/forecast/ComputeForecastUseCase.kt`
- `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCase.kt`
- `app/src/main/kotlin/com/finora/app/domain/usecase/health/ComputeHealthScoreUseCase.kt`
- `app/src/main/kotlin/com/finora/app/features/goals/GoalsViewModel.kt`
- `app/src/main/kotlin/com/finora/app/features/goals/GoalDetailViewModel.kt`
- `app/src/main/kotlin/com/finora/app/domain/usecase/debt/ComputeDebtMetricsUseCase.kt`
- `app/src/main/kotlin/com/finora/app/domain/usecase/debt/SuggestDebtReimbursementUseCase.kt`

That guarantees drift.

### 2. No shared time-window vocabulary

The code mixes:

- calendar month-to-date
- payday cycle
- rolling 30 days
- rolling 90 days
- include-today and exclude-today variants
- full-history totals

These are not centrally named or enforced, so labels and formulas drift apart.

### 3. No shared source-policy

Rules for `initial`, `recurring`, and raw vs smoothed expenses are decided ad hoc inside each feature.

### 4. Heuristics are presented as truth

The app uses:

- outlier clipping
- heuristic safety flags
- predictive salary injection
- confidence heuristics

But UI labels often read like hard financial truth rather than advisory estimates.

## Verification and Test Coverage

### Targeted test run

Command run:

```bash
./gradlew --no-daemon --console=plain --no-configuration-cache :app:testDebugUnitTest \
  --tests com.finora.app.domain.usecase.forecast.ComputeForecastUseCaseTest \
  --tests com.finora.app.domain.usecase.health.ComputeSpendingCapacityUseCaseTest \
  --tests com.finora.app.domain.usecase.insight.GenerateInsightsUseCaseTest
```

Observed result:

- `ComputeForecastUseCaseTest`: 4 failures
- `GenerateInsightsUseCaseTest`: 4 failures
- `ComputeSpendingCapacityUseCaseTest`: 2 passes

### What the failures mean

1. Forecast JVM tests do not reach their assertions because forecast debug logging calls `android.util.Log.i` in a local unit-test path.
   Files:
   - `app/src/main/kotlin/com/finora/app/domain/usecase/forecast/ComputeForecastUseCase.kt:264`
   - `app/src/main/kotlin/com/finora/app/core/debug/FinanceDebugLogger.kt:256`
   - `app/src/main/kotlin/com/finora/app/core/debug/FinanceDebugLogger.kt:265`

2. Insight tests are partly stale:
   - ghost-subscription tests still assert `ghost_subscription`, but the code now emits `ghost_sub_${merchantKey}_${amount}`
   - weekend anomaly fixtures hard-code `2026-02-21`, but the use case depends on live `Instant.now()`, so they have clock drift
   Files:
   - `app/src/test/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCaseTest.kt:37`
   - `app/src/test/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCaseTest.kt:42`
   - `app/src/test/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCaseTest.kt:114`
   - `app/src/test/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCaseTest.kt:166`
   - `app/src/main/kotlin/com/finora/app/domain/usecase/insight/GenerateInsightsUseCase.kt:290`

3. Spending-capacity tests currently pass, but they encode optimistic behavior and use loose numeric bounds.
   Files:
   - `app/src/test/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCaseTest.kt:21`
   - `app/src/test/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCaseTest.kt:48`
   - `app/src/test/kotlin/com/finora/app/domain/usecase/health/ComputeSpendingCapacityUseCaseTest.kt:83`

### Missing or weak coverage

I found no dedicated unit tests under `app/src/test/kotlin` for:

- `HomeViewModel`
- `AssistantViewModel`
- `ComputeHealthScoreUseCase`
- `GoalsViewModel`
- `GoalDetailViewModel`
- `ComputeDebtMetricsUseCase`
- `SuggestDebtReimbursementUseCase`
- `DebtsViewModel`
- `DebtDetailViewModel`

That means several of the most user-visible and most fragile money calculations have no direct regression coverage.

## Repair Order

### Phase 1: stop the most misleading outputs

1. Fix `dailySafeSpend` so today’s spending is not subtracted twice.
2. Decide one source policy for `initial` and apply it everywhere.
3. Remove mislabeled UI claims where the math does not match the explainer.
4. Fix assistant state bugs: missing `netFlow30d`, wrong `isNetFlowMonthSafe`, stale debt reactivity.

### Phase 2: establish one canonical money model

1. Create one shared domain layer for:
   - current ledger balance
   - calendar month-to-date
   - rolling 30-day flow
   - payday-cycle buffer
   - raw expense baseline
   - smoothed advisory baseline, if kept
2. Make Home, Assistant, Insights, Forecast, Health, Goals, and Debts consume that shared state instead of recomputing locally.

### Phase 3: separate truth from advisory heuristics

1. Raw ledger metrics should stay raw.
2. Smoothed/outlier-adjusted guidance must be explicitly labeled as advisory.
3. Forecast confidence and safety heuristics should never overwrite or masquerade as actual cash truth.

### Phase 4: repair verification

1. Make forecast tests runnable by removing Android logging from JVM unit-test paths or stubbing it.
2. Replace live-clock insight tests with fixed-clock tests.
3. Add direct tests for health, goals, debts, and assistant/home shared metrics.
4. Tighten weak numeric assertions to deterministic or near-deterministic checks.

## Bottom Line

The app feels mathematically dishonest because it is not lying in one place. It is combining multiple inconsistent calculation systems, some of which intentionally smooth bad news, then labeling the results as if they were one coherent financial truth.

The fix is not a UI pass. It is a model unification project.
