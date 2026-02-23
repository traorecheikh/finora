# Finora UX PRD Finalization Plan (Decision-Complete)

  ## Summary

  Finora is an Android offline-first personal finance intelligence app for a
  single end user (you), optimized for wealth growth with lifestyle stability,
  strict privacy, and weekly decision loops.
  The final UX prioritizes: fast capture, deep weekly review, 90-day forecasting,
  high-signal recommendations, and local-only processing with optional user-
  initiated cloud backup.

  ## Product Identity

  - Product name: Finora
  - Positioning: premium technical personal finance intelligence app
  - Primary language: French
  - Terminology style: technical finance language
  - Numeric format: French locale
  - Date format: YYYY-MM-DD
  - Tone: analytical-technical, metric-first
  - Warning tone for deterioration: strong urgency wording

  ## Scope Boundary (V1 Production UX)

  - Included: transaction capture, recurring logic, budgets, 90-day forecast,
    runway, goals, insights, anomaly detection, health score, exports, JSON
    import migration, privacy/security, notifications, settings controls.
  - Included as optional toggle: debt module.
  - Excluded: investment tracking, tax module, automatic bank/mobile money sync,
    family multi-user mode.
  - Data model policy: single solid balance worldview, no account transfer
    workflows.

  ## Core UX Architecture

  - Navigation: bottom tabs + drill-in.
  - Primary tabs: Home, Transactions, Insights, Goals, Settings.
  - Home top priority: today status strip + stacked KPI cards.
  - KPI set always present: savings rate trend, net worth trend (as insights
    card, not dedicated tab), runway.
  - Quick entry surface: context auto-detect entry with explicit type override.
  - Transaction model: only Income and Expense; amount input is always positive;
    type determines sign.
  - List style: comfortable cards, newest-first default.
  - Search: transactions + merchants + notes + insights metadata.
  - Filters: user-saved custom presets supported.
  - Drill-down depth: 3+ levels for weekly deep-dive analytics.

  ## Weekly-Cadence UX (Primary Rhythm)

  - Primary rhythm: weekly review + quick capture during week.
  - Weekly review target duration: 20–30 minutes.
  - Daily capture remains lightweight but dashboard is tuned for weekly
    decisions.
  - Notification timing: user-defined delivery windows.
  - Reminder style: direct numeric wording.
  - Snooze: single global snooze policy.

  ## Data Capture and Onboarding

  - Onboarding mode: full setup upfront before normal use.
  - Required onboarding inputs: one total starting balance, recurring core items,
    baseline preferences.
  - Historical bootstrap: up to last 3 months.
  - Legacy migration support: JSON import with guided field mapper.
  - Import acceptance rule: prioritize amount+date+type.
  - Uncertain imported rows: skipped (not quarantined/imported).
  - Import feedback: sample+stats preview before commit + downloadable skipped-
    row report.

  ## Intelligence and Recommendation Engine

  - Forecast horizon: 90 days.
  - Forecast basis: conservative income baseline + dynamic safety buffer.
  - Budget cadence: weekly and monthly both first-class.
  - Recommendation ranker: impact/effort matrix.
  - Optimization objective: lifestyle stability first (not maximum austerity).
  - Health score prominence: secondary but visible.
  - Health score explainability: factor breakdown + delta reasons.
  - Category learning: learns from every correction.
  - Anomaly sensitivity: moderate confidence.
  - Duplicate detection: propose merge/delete, never auto-mutate.
  - Automation boundary: no data mutation without explicit user confirmation.
  - Sparse data behavior: insights remain visible with confidence downgrade.
  - Forecast divergence behavior: dedicated variance card + recalibration prompt.
  - Negative balance behavior: crisis mode banner with prioritized actions.

  ## Security, Privacy, and Permissions

  - Privacy promise: local-first with optional cloud backup initiated by user.
  - Internet permission: allowed for future optional modules.
  - Permission set: notifications + file access.
  - Notification engine: local-only scheduling/computation.
  - App lock: session-timeout biometric lock.
  - Backup behavior: manual only.
  - Restore policy: snapshot current state, then replace with backup.
  - Receipt attachments: excluded.

  ## Reports and Output

  - Export priority format: CSV.
  - History retention: unlimited raw history, no archival summarization.
  - Dashboard style: command-center density with clear hierarchy.
  - Startup priority (<2s target): home KPIs + quick entry first; deeper panels
    lazy load.

  ## Important Public Interfaces / Types

  - TransactionType: INCOME | EXPENSE
  - Transaction: { id, occurredAt, amountPositive, type, categoryId, merchant?,
    note?, recurringRuleId?, source=manual|import }
  - RecurringRule: { id, label, type, amountPositive, cadence, nextDate, active }
  - Budget: { id, period=weekly|monthly, scope=global|category, limit,
    rolloverPolicy }
  - ForecastPoint: { date, projectedBalance, confidence, bufferApplied }
  - Insight: { id, kind, title, action, expectedImpact, confidence, urgency }
  - HealthScore: { value, components, delta, deltaReasons }
  - ImportJob: { id, format=json, mappingConfig, acceptedCount, skippedCount,
    skippedReportPath }
  - UserPreferences: { language, dateFormat, numberFormat, notificationWindows,
    snoozeGlobal, moduleToggles, advancedDefaults }

  ## Personal End-User Story (Single Master Narrative)

  I open Finora once a week for a 20–30 minute review window.
  On the home command center, I immediately see my three stacked core metrics:
  savings trend, net worth trend, and runway, then a 90-day forecast with
  highlighted risk points.
  During the week, I add income or expense quickly with positive amount input
  while Finora infers intent and category; I correct anything wrong and the app
  learns instantly.
  At review time, I drill deep into trend-first analytics, compare against
  rolling baselines and prior periods, and use saved filters to isolate patterns.
  Finora surfaces high-impact, low-effort actions with explicit expected impact
  and confidence, but never changes my data automatically.
  If my projected balance turns risky, crisis mode appears with concrete actions;
  if model drift is detected, I get a variance card and recalibration prompt.
  I export CSV when I want external analysis, keep all data local by default, and
  manually back up when I decide.

  ## Test Cases and Scenarios

  1. Onboarding full setup blocks completion until recurring core set is
     configured.
  2. Entry flow validates positive-only amounts and correct sign assignment from
     selected type.
  3. Weekly+monthly budget engine computes both periods without conflict.
  4. Conservative income baseline + dynamic buffer affects forecast availability
     correctly.
  5. 90-day forecast renders with confidence bands and low-point detection.
  6. Recommendation list sorts by impact/effort and includes
     action+impact+confidence format.
  7. Duplicate detection proposes action but performs no mutation without
     confirmation.
  8. Category correction updates future prediction behavior on similar entries.
  9. Sparse-data weeks downgrade confidence rather than hiding insights.
  10. Forecast-vs-actual divergence triggers variance card and recalibration
     prompt.
  11. Negative projected balance triggers crisis mode banner and action list.
  12. JSON import guided mapper supports preview stats and downloadable skip
     report.
  13. Import rejects uncertain rows and preserves accepted row integrity.
  14. Search returns insights metadata in addition to ledger content.
  17. Biometric timeout lock re-authenticates after inactivity threshold.
  19. Startup renders home KPI surface and quick entry within performance target.
  20. Unlimited history remains queryable with acceptable scroll/search
     responsiveness.

  ## Assumptions and Defaults Chosen

  - Single-user product only.
  - Single solid balance mental model is intentional despite optional future
    extensibility.
  - FCFA-first behavior remains default even if future multi-currency is added.
  - Internet permission exists but no automatic sync behavior is enabled.
  - Debt module ships as disabled-by-default optional feature.
  - High-end device preference is respected, but core performance constraints
    remain enforced on mid-range targets for robustness.
