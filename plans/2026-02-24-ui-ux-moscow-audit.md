# Finora UI/UX + Logic Audit (MoSCoW)

Date: 2026-02-24
Scope: Android Compose app
Goal: Turn the "something feels missing everywhere" signal into an actionable backlog.

## Evidence anchors (key code signals)
- Transaction detail has non-functional actions (`Duplicate`, `Modele` placeholders).
- Transaction edit navigation currently routes transaction id as `waveSuggestionId`.
- Bulk import sheet uses a text field that is single-line by default.
- Date-range filter exists in ViewModel but has no UI control.
- Budget `rolloverPolicy` exists in state but no selector is exposed in the sheet.
- Language setting exists, but screens are mostly hardcoded strings.

## MUST (critical now)
1. Fix transaction edit flow routing bug (detail edit should open real edit, not wave suggestion path).
2. Implement `Dupliquer` action in transaction detail.
3. Implement `Modele` save action in transaction detail.
4. Fix bulk import input to true multiline editing.
5. Add per-line validation feedback for bulk import (invalid date/type/amount), no silent fallback.
6. Add undo for destructive actions (delete transaction, budget, recurring rule, category).
7. Add confirmation before `Tout valider` / `Tout ignorer` wave batch actions.
8. Hide `simulateWaveSuggestion()` debug entry in production.
9. Add robust loading/error/empty states with retry where async data is fetched.
10. Raise nav/readability accessibility baseline (tiny labels, hit targets, contrast checks).
11. Move user-facing text to string resources and wire real language switching.
12. Resolve IA navigation ambiguity: expose Insights route or consolidate into Assistant only.

## SHOULD (high value)
13. Add visible date range filter UI for transactions.
14. Add transaction sorting options (date, amount, merchant).
15. Add grouped transaction sections by day/week for scanability.
16. Add quick-add actions from home (expense, income, wave, transfer).
17. Let users set/adjust `nextDate` when creating recurring rules.
18. Expose budget `rolloverPolicy` selector in Add/Edit budget sheet.
19. Add category merge flow before delete (not only move-to-default).
20. Improve active filter clarity (chips + clear all + result count).
21. Show parsed wave details (fee, inferred category, confidence) before accept.
22. Add onboarding step indicator + back navigation between steps.

## COULD (nice uplift)
23. Add chart interactions (tooltip, scrub, selected point value/date).
24. Let users reorder/pin dashboard cards.
25. Add haptic feedback for confirm/dismiss critical interactions.
26. Add suggested prompts/chips in Assistant chat input.
27. Add appearance presets (`Light`, `Dark`, `System`, `High contrast`).

## WOULD (future strategic)
28. Run first-week in-app UX diagnostic to personalize defaults.
29. Add local UX telemetry (drop-offs, abort points) with explicit privacy controls.
30. Add automated Compose usability tests for key user journeys.

## Recommended implementation order (fastest value)
1. Must #1, #2, #3, #4, #5 (fix broken/unfinished flows first).
2. Must #6, #7, #8, #9 (safety + trust + reliability).
3. Must #10, #11, #12 + Should #13, #14, #18 (core UX coherence).
