# 🧠 Finora Intelligence Roadmap: From Calculator to Co-Pilot

**Status:** Draft
**Date:** 2026-02-22
**Goal:** Transform Finora into an intelligent financial strategist using local-first algorithms and ML.

---

## 🔴 MUST HAVE (The "Context" Layer)
*Features that make the app "Smart" and "Clean" without requiring user effort.*

### 1. Smart Merchant Sanitizer (Regex + ML)
*   **Problem:** `UBER *TRIP 8485` vs `Uber`. Dirty data ruins charts.
*   **Solution:** A local text cleaning engine. It strips transaction IDs, weird codes, and location suffixes to normalize merchant names.
*   **UX:** Invisible. The user just sees clean, beautiful lists.

### 2. Intelligent Categorization Engine (Naïve Bayes)
*   **Problem:** Manual categorization is friction.
*   **Solution:** A lightweight classifier that learns from your history. "You categorized 'Carrefour' as 'Groceries' 3 times? Next time, I'll do it automatically."
*   **UX:** When adding a transaction, the category is pre-selected. "Is this Groceries? (Yes/No)".

### 3. Fuzzy Duplicate Detection
*   **Problem:** Manual entry + CSV import = Double counting.
*   **Solution:** Probabilistic matching. Same amount + Same date + Similar name (e.g., "McDo" vs "McDonalds") = 90% match.
*   **UX:** A "Cleanup" card appears in Insights: "We found 3 potential duplicates. Merge them?"

### 4. Recurring Bill Discovery
*   **Problem:** Users forget to add recurring rules for subscriptions.
*   **Solution:** Pattern recognition. "We noticed 4,999 FCFA leaves your account on the 4th of every month. Is this 'Netflix'?"
*   **UX:** One-tap creation of Recurring Rules from the Transaction history.

### 5. "True Balance" (Adaptive Safe-to-Spend)
*   **Problem:** Balance is 500k, but Rent (200k) is due tomorrow. User feels rich but is poor.
*   **Solution:** `Current Balance - (Sum of Predicted Bills for next 7 days)`.
*   **UX:** A new widget on Home: "Safe to Spend: 300k" (with a small subtitle "200k reserved for bills").

---

## 🟠 SHOULD HAVE (The "Advisor" Layer)
*Coaching features that proactively guide behavior.*

### 6. Lifestyle Inflation Monitor
*   **Problem:** Income goes up, spending goes up. Wealth stays flat.
*   **Solution:** Trend analysis on *discretionary* categories only.
*   **UX:** An alert: "Heads up! Your income rose by 10%, but your 'Fun' spending rose by 15%."

### 7. Smart Budget Adjustments (Seasonality)
*   **Problem:** Fixed budgets fail in December (Holidays) or Summer (Vacation).
*   **Solution:** Time-series forecasting (ARIMA). "You usually spend 50% more on 'Food' in December. Shall we boost your budget to avoid a red alert?"
*   **UX:** Proactive budget modification suggestions at the start of the month.

### 8. The "Impulse Control" Interceptor
*   **Problem:** High-value purchases on weekends.
*   **Solution:** Anomaly detection on *time* and *amount*.
*   **UX:** If you log a large expense at 2 AM on a Saturday: "Whoa, big spender! Mark this as 'Regret' or 'Planned'?" (Adds a playful tag).

### 9. Debt Snowball Simulator
*   **Problem:** Users have multiple debts and don't know which to pay first.
*   **Solution:** An optimizer algorithm. User inputs debts + interest rates. The app calculates the optimal payoff order (Avalanche vs Snowball) and projects the "Freedom Date".
*   **UX:** A visual "Debt Mountain" that shrinks over time.

### 10. "Ghost Subscription" Hunter
*   **Problem:** Free trials that turned into paid subscriptions.
*   **Solution:** Detect new recurring patterns that didn't exist 3 months ago.
*   **UX:** "New monthly charge detected: 'Adobe Creative Cloud'. Did you authorize this?"

---

## 🟡 COULD HAVE (The "Simulator" Layer)
*Features that let users play with future scenarios.*

### 11. Monte Carlo "Wealth Forecast"
*   **Problem:** Linear projections are unrealistic. Life is random.
*   **Solution:** Run 1,000 simulations with random variance (car breaks down, bonus received). Show the *probability* of hitting a goal.
*   **UX:** "You have an 85% chance of buying that house by 2028. (Best case: 2027, Worst case: 2030)."

### 12. "Can I Afford It?" Decision Engine
*   **Problem:** Impulse buying anxiety.
*   **Solution:** A sandbox mode. User types "Buy iPhone (800k)". App re-runs all forecasts.
*   **UX:** Visual impact: "If you buy this, your 'Emergency Fund' goal will be delayed by 4 months."

### 13. Inflation-Adjusted Reality
*   **Problem:** 1M FCFA in 2030 is not 1M FCFA today.
*   **Solution:** Apply CPI (Consumer Price Index) logic to long-term goals.
*   **UX:** "To have the buying power of 1M today, you actually need to save 1.2M by 2030." (Brutal honesty mode).

### 14. Weekend vs. Weekday Persona
*   **Problem:** Users behave differently on weekends.
*   **Solution:** Segmented analytics. "You are a saver Mon-Fri, but a spender Sat-Sun."
*   **UX:** A "Jekyll & Hyde" chart comparing weekday vs weekend habits.

### 15. Category "Splitting" AI
*   **Problem:** "Supermarket" (50k) includes Food (30k) and Alcohol (20k).
*   **Solution:** Heuristic prompting. "This grocery bill is 2x your average. Does it contain non-food items?"
*   **UX:** A slider to quickly split a transaction into two categories.

---

## ⚪ WOULD BE NICE (The "Vibe" & "Visionary" Layer)
*High-effort, high-reward features that define the brand.*

### 16. Financial "Vibe" Personality (Psychometrics)
*   **The Idea:** Assign a "Money Persona" based on spending habits.
*   **Types:** "The Monk" (High savings), "The Hedonist" (High dining), "The Strategist" (High investment).
*   **UX:** A badge on the profile: "You are a Level 5 Strategist."

### 17. The "Rainy Day" Stress Test
*   **The Idea:** Simulate a disaster. "What if I lose my job tomorrow?"
*   **The Tech:** Burn rate calculation vs Liquid Assets.
*   **UX:** A fire drill mode. "You have 142 days of survival runway. Here is where to cut first."

### 18. Peer Benchmarking (Privacy-Preserving)
*   **The Idea:** "Is 50k for electricity normal?"
*   **The Tech:** Federated Learning (averages computed locally, only aggregates shared).
*   **UX:** "You spend 20% less on utilities than similar users. Good job!"

### 19. "Time Travel" Rewind
*   **The Idea:** "What if I had invested that 50k in Bitcoin instead of shoes?"
*   **The Tech:** Historical asset price API lookup.
*   **UX:** A "Pain/Gain" calculator. "That 2020 pizza is now worth 400k in potential equity."

### 20. Smart "Emergency" Detection
*   **The Idea:** The app detects a massive, uncharacteristic outflow (Medical/Car).
*   **The Tech:** Outlier detection (Z-score > 3).
*   **UX:** Automatically excludes this from "Average Monthly Spend" so it doesn't ruin your budget stats for the rest of the year. "Marked as One-Off Event."

---

## 🏗️ Implementation Priority (Next Steps)

1.  **P0 (Ship Blockers):** Currency precision migration to `Long`, ML confidence contract, query/index optimization, background scheduling policy.
2.  **Phase 1 (Data Hygiene + Fast Capture):** Merchant Sanitizer, fuzzy duplicates, bulk entry, templates, recurring discovery.
3.  **Phase 2 (Advisor + Co-Pilot):** Smart categorization, behavioral reminders, anomaly/risk coaching.
4.  **Phase 3 (Simulator):** Scenario engine, Monte Carlo, debt optimizer.

---

## 🆕 Approved Missing Must-Haves (Integrated)
*Explicitly added from product review feedback.*

### 21. Behavioral Reminder Engine (Streak Psychology)
*   **Problem:** Users churn when value is not reinforced between review sessions.
*   **Solution:** Scheduled reminders using behavioral framing (streaks, completion momentum, near-goal nudges).
*   **UX:** "3 transactions restantes cette semaine pour garder votre streak."

### 22. Bulk Entry Mode (Weekly Logging)
*   **Problem:** Many users log in batches, not in real time.
*   **Solution:** Fast multi-row entry sheet with keyboard-first flow, duplicate pre-check, and category carry-forward.
*   **UX:** Add 5-20 transactions in one session with minimal taps.

### 23. Transaction Templates (One-Tap Common Entries)
*   **Problem:** Re-entering repetitive operations wastes effort.
*   **Solution:** Reusable templates (amount + category + merchant + type + optional cadence hint).
*   **UX:** "Transport quotidien: 500 FCFA" → one tap add.

### 24. Real Co-Pilot Loop (Not Just Analytics)
*   **Anticipate:** "Tu achètes souvent un forfait data le 5. Ajouter maintenant ?"
*   **Warn:** "Cette dépense va mettre le solde projeté sous zéro."
*   **Explain Simply:** human text first, metrics second.
*   **Learn from corrections:** each rejection/update improves future suggestions.

---

## ✅ Reality Check Extension (Code Audit, 2026-02-22)
*This section extends the roadmap above. It does not replace it.*

### What already exists today (verified)
- **Deterministic 90-day forecast** with recurring rules + conservative baseline + confidence bands.
- **Rule-based insights engine** (static if/then financial signals with urgency/confidence scores).
- **Basic duplicate detection** (amount/type/time-window match).
- **Health score + runway** from savings, budget adherence, runway, and current balance.

### What is missing or only partial (verified)
- **No merchant sanitizer** pipeline (raw merchant strings are stored directly).
- **No learning categorization model** (category defaults, no user-correction learning loop).
- **No fuzzy duplicate matching** (merchant similarity and probabilistic scoring absent).
- **No recurring/subscription discovery** (rules are user-created manually).
- **No anomaly engine** (weekend/time behavioral outlier detection missing).
- **No optimizer/simulator layer** (debt optimizer, Monte Carlo, what-if engine absent).
- **No explainability framework** (reason traces beyond static insight text).
- **No ML stack dependencies** in app modules (no on-device model runtime currently integrated).
- **No behavioral reminder/streak engine** yet.
- **No bulk-entry mode** for weekly logging.
- **No transaction template system** for one-tap recurring manual entries.
- **No confidence policy contract** defining what happens at 60% model confidence.
- **No explicit query/index performance plan** for large-history intelligence scans.
- **No formal background scheduling policy** for forecast/insight recomputation under battery constraints.
- **Currency stored as `Double`**, not integer minor units, which is risky for financial precision.
- **No automated test suite currently present** under `app/src/test` or `app/src/androidTest`.

### Verdict
- Your statement is **mostly correct**: Finora has an analytics foundation, but it is not yet an adaptive financial intelligence system.
- Current maturity is best described as: **Level 1.5/5 (descriptive + basic predictive heuristics)**.

---

## 🧩 Final Unified Plan (Builds on Sections 1-20 Above)
*Keep your original MUST/SHOULD/COULD/WOULD scope. Add this execution spine so delivery is measurable and safe.*

### P0 — Ship Blockers (Mandatory Before Any Intelligence Release)
*Priority Zero: no exception.*

- **Money precision migration first:** replace `Double` currency with `Long` in smallest unit (`1 FCFA = 1 unit`).
- **Migration + compatibility:** Room migration scripts, DTO mapping, CSV/JSON import/export conversion, UI formatter updates.
- **ML confidence contract (hard rule):**
  - confidence `>= 85%`: prefill suggestion, user can accept quickly.
  - confidence `60% - 84%`: ask explicit confirmation (never silent guess).
  - confidence `< 60%`: do not guess; show top choices/default fallback.
  - **Direct answer to product question:** at **60%**, the app **asks**.
- **Query/index optimization baseline:**
  - indexes for `occurredAt`, `type`, `categoryId`, normalized merchant key, and recurring candidate keys.
  - pre-aggregated daily/weekly materialized metrics for insights/forecast inputs.
  - incremental scan watermark to avoid full-history rescans.
- **Background scheduling policy (WorkManager):**
  - recurring discovery, forecast refresh, and insight recomputation run off main thread.
  - unique work names + backoff + constraints (`batteryNotLow`, network optional).
  - jobs must be chunked for large ledgers (10k+ transactions) and cancellable.
- **Test harness required before rollout:** deterministic fixtures + performance benchmarks + regression tests.

### Phase 1 — Data Hygiene + Fast Capture UX (2-4 weeks)
- Implement **Smart Merchant Sanitizer** (regex + canonicalization dictionary).
- Upgrade duplicate detection to **fuzzy probabilistic matching**.
- Ship **Bulk Entry Mode** for weekly logging.
- Ship **Transaction Templates** with one-tap add and quick-edit.
- Implement **Recurring Bill Discovery** as background incremental analysis.
- Ship **True Balance / Safe-to-Spend** widget with assumptions disclosure.

### Phase 2 — Advisor + Co-Pilot Behaviors (3-5 weeks)
- Implement **Intelligent Categorization Engine** with correction learning loop.
- Implement **Behavioral Reminder Engine** (streak nudges, completion nudges, risk nudges).
- Implement **Lifestyle Inflation Monitor**.
- Implement **Impulse/Anomaly detector** (time/day/context-aware).
- Implement **Ghost Subscription Hunter**.
- Implement **Co-Pilot Guardrails**:
  - anticipates likely actions,
  - warns before likely mistakes,
  - explains in plain language first.

### Phase 3 — Simulator Layer (4-6 weeks)
- Add **Can-I-Afford-It Scenario Engine** with goal-delay/runway impact.
- Upgrade forecast to **hybrid stack** (heuristic + seasonality model).
- Add **Monte Carlo Wealth Forecast** with percentile outputs.
- Add **Debt payoff optimizer** (Avalanche/Snowball + savings projection).

### Phase 4 — Trust, Explainability, and Governance (2-3 weeks)
- Add transparent reason codes for each recommendation (human-readable).
- Add model cards in Settings (purpose, limits, freshness).
- Add per-feature controls (anomaly sensitivity, reminder intensity, module opt-out).
- Enforce local-first audit logs and no silent data mutation.

---

## 📊 Prioritization Rules for Every Feature in This Roadmap
- Ship only if it improves either:
  - **Decision quality** (fewer bad financial choices), or
  - **User effort reduction** (less manual correction).
- Every intelligence feature must have:
  - metric target,
  - fallback behavior,
  - explainability output,
  - rollback strategy.
- If a feature cannot beat baseline heuristics in offline evaluation, keep heuristic.

---

## 🧪 Acceptance Criteria (for roadmap completion)
- 100% of money calculations use integer minor units; no `Double` in domain money paths.
- Merchant normalization precision > 98% on labeled merchant fixtures.
- Categorization top-1 accuracy > 85% with confidence-based fallback prompts.
- At 60% confidence, system asks for confirmation in all suggestion flows (no silent guess).
- Duplicate detection precision > 95% at accepted threshold.
- 30-day forecast MAPE reduction of at least 20% vs current baseline method.
- At least 80% of recommendations include explicit reason + confidence + projected impact.
- Recurring discovery and insight recompute never run on UI thread and stay responsive at 10k+ transactions.
- Bulk entry can add 10 transactions in under 60 seconds on mid-range Android.
- Zero critical money-precision defects after numeric migration.
- Core intelligence modules covered by automated tests and deterministic fixtures.

---

## 🔗 Evidence Snapshot (Why this extension exists)
- Forecast today is heuristic and deterministic, not statistical/ML.
- Insights today are hard-coded rules, not adaptive learning.
- Duplicate detection today is strict equality-window logic, not fuzzy probabilistic matching.
- Transaction amounts are modeled as floating point (`Double`) rather than integer minor units.

---

## 🚧 Execution Log (2026-02-22, ongoing)
*This log extends the roadmap with implementation status. It does not replace scope.*

### P0 Status
- ✅ Money precision migrated to integer units (`Long`) in core entities + Room schema migrations.
- ✅ Confidence contract implemented (`>=85` prefill, `60-84` ask, `<60` no-guess).
- ✅ Query/index baseline added, including recurring candidate composite index.
- ✅ Background jobs scheduled with WorkManager constraints + backoff.
- ✅ Recurring discovery moved to chunked keyset scan (large-history safe path).
- 🟨 Remaining: expand deterministic performance benchmarks in test pipeline.

### Phase 1 Status
- ✅ Smart merchant sanitization wired into manual entry and import flows.
- ✅ Fuzzy duplicate matching with confidence scoring implemented.
- ✅ Bulk entry mode shipped (multi-line parse + duplicate pre-check).
- ✅ Transaction templates shipped (save/apply + usage bump).
- ✅ Recurring discovery worker implemented (incremental watermark).
- ✅ Safe-to-spend widget shipped on Home.

### Phase 2 Started Early (from approved missing must-haves)
- ✅ Intelligent categorization learning loop started (merchant→category learning table + confidence-based suggestion in add flow).
- ✅ Categorization model strengthened with approximate merchant matching (similar merchant history fallback).
- ✅ Behavioral reminder worker added (streak-framed daily reminder, notification-safe checks).
- ✅ Co-pilot warning before likely overdraft added in transaction flow.
- ✅ Co-pilot anticipation hint added on Home for upcoming recurring expenses.
- ✅ Co-pilot learns risk-warning overrides per merchant after explicit user confirmation.
- ✅ Anomaly rule started: weekend impulse spending alert in insights.
- ✅ Anomaly context extended: late-night high-spend detection.
- ✅ Ghost subscription hunter started: new recurring charge pattern detection in insights.
- ✅ Lifestyle inflation monitor started: discretionary spend growth vs income growth.
- ✅ Anomaly sensitivity is now user-tunable in Settings (faible/normal/élevée) and affects alert thresholds.
- ✅ Discretionary profile is now user-tunable in Settings (auto or custom category set).
- ✅ Anomaly precision tuned with 90-day historical baselines (weekend/night thresholds now dynamic).
- ✅ Added unit test fixtures for lifestyle-inflation profile behavior and anomaly-sensitivity thresholds.
- ✅ Added offline benchmark fixture suite with precision/recall/coverage assertions for categorization + anomaly rules.
- ✅ Added reason codes on insights + transparency cards in Settings (trust/explainability baseline).
- ✅ Added per-feature module toggles (anomaly rules, lifestyle inflation, ghost subscription) in Settings and runtime config.
- ✅ Added AI freshness indicators in Settings (last analytics refresh + reminder run timestamps).
- 🟨 Remaining: evaluate precision/recall on larger offline fixtures and calibrate thresholds.
