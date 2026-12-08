# Finora design system (read this before restyling a screen)

Calm neutral black and white in the spirit of the GOV.UK Design System. Colours from Adobe Leonardo
(`design/leonardo/palette.json`). Motion per Emil Kowalski. French UI, FCFA. Never hard-code a colour,
size or curve in a screen: use the tokens and components below. Deprecated `FinoraBlue/Green/Red/Orange`,
`Light*/Dark*`, `Positive/Negative/Warning` still compile; replace them when you touch a file.

## Colour (`MaterialTheme.colorScheme`, extensions in `ui/theme/Color.kt`)
| Use | Role |
|---|---|
| Page and sheet background | `background` = `surface` |
| Cards, grouped areas, Secondary button | `surfaceVariant` / `surfaceContainer*` (surfaceAlt) |
| Pressed row / secondary button | `.surfacePressed` |
| Body text / muted text (hints, captions) | `onSurface` / `onSurfaceVariant` |
| Primary button fill, headings ink | `primary` (black in light, white in dark), text on it `onPrimary` |
| Input and control borders (3:1) | `outline` |
| Decorative separators | `outlineVariant` = `.divider` |
| Money in / overspending, errors | `.positive` (green) / `.negative` = `error` (red) |
| Tag and banner tints | `.positiveContainer` / `.negativeContainer` = `errorContainer` |
| Keyboard focus | `.focus` (#FFDD00) with `.onFocus` (#0B0C0C), same in both themes |
| Caution | `.warning` is neutral muted text. No orange, no violet, no accent colours. |
Green and red are only for money direction and errors. Never use colour alone: add a sign, a word or a tag.

## Type (`MaterialTheme.typography`, `ui/theme/Type.kt`; weights 400/700 only, system sans)
`displayLarge` 40/44 bold tnum: balance (one per screen). `displayMedium` 32/38, `displaySmall` 24/30: other amounts.
`headlineLarge` 32/38 bold: page H1, question title, confirmation. `titleLarge` 24/30: top bar, sheet, dialog title.
`titleMedium` 19/28 bold: section heading. `titleSmall` 16/24 bold: row title, summary key.
`bodyLarge` 16/24: body (default Text style). `typography.lead` 19/28: intro paragraph.
`bodySmall` (= `typography.caption`) 14/20 with `onSurfaceVariant`: metadata. `labelLarge` 16 bold: buttons.
`labelMedium` 14 bold: tags. Nothing under 14sp. Amounts: `style.tabular` (MoneyText does it). Mark headings
with `semantics { heading() }`. Use `heightIn`/`sizeIn`, never fixed heights on text: 200% font must not clip.

## Spacing and shape (`ui/theme/Spacing.kt`)
`FinoraSpacing`: xs 4, s 8, m 16 (screen side padding), l 24 (between form groups/sections), xl 32, xxl 48,
`minTouch` 48. `FinoraShapes.small` 4dp (inputs, buttons, cards, tags), `.none` (full-width rows),
`.sheet` 12dp top corners, `.dialog` 12dp. `FinoraBorder`: input 2dp, focus 3dp, bar 4dp.
Focus: `Modifier.finoraFocus()` (3dp yellow outline + ink underline), placed BEFORE clickable/focusable.
No shadows, no tonal elevation, no gradients.

## Motion (`ui/theme/Motion.kt`)
- Animate only occasional things. NO animation for tab switches, list items inserted while typing/filtering,
  digits while typing, search results. Tab routes use `EnterTransition.None`/`ExitTransition.None`.
- Every animation needs a purpose: press feedback, spatial continuity, avoiding a jarring change.
- Easing: `FinoraEasing.Out` for enter/exit/press, `InOut` for on-screen movement, `Drawer` for sheets.
  Never ease-in, never linear (except progress).
- Durations (`FinoraDuration`): press 120, small 180, page 250 / exit 200, sheet 320 / exit 220. Exit < enter. UI < 300ms.
- Never start from scale 0: `finoraEnter()` = fade + scale 0.95. Animate alpha and graphicsLayer only.
- `Modifier.pressScale(interactionSource)` on everything pressable (built into FinoraButton, rows, links).
- Reduced motion: `LocalReducedMotion.current` (system animator scale 0). No slide/scale, keep 150ms fades.
  All helpers (`finoraTween`, `finoraEnter/Exit`, `finoraExpand/Collapse`, nav transitions) obey it.
- NavGraph: `val t = rememberFinoraNavTransitions()` then pass `t.enter/t.exit/t.popEnter/t.popExit`
  (fade + 24dp slide, ease-out, 250/200ms). Also `finoraEnterTransition(slidePx, reduced)` etc.

## Components (package `com.finora.app.core.ui`)
| Component | When |
|---|---|
| `FinoraButton(onClick, text, variant = Primary/Secondary/Warning, fullWidth = true, leadingIcon)` | One Primary per screen; Warning = destructive only; `fullWidth = false` in dialogs/inline. |
| `FinoraTextButton(text, onClick)` | Underlined link-style action ("Annuler", "Je ne sais pas"). |
| `FinoraIconButton(onClick, icon, contentDescription)` | Icon-only, 48dp, always a French verb description. |
| `FinoraBackLink(onClick)` | "Retour" at the top of question pages. |
| `QuestionPage(title, onPrimary, onBack, hint, error, primaryLabel = "Continuer", caption, onErrorClick) { field }` | Infrequent flows (add goal, debt, budget, onboarding): one question per screen. Title is the label; give the field `label = null`. Full screen; handles IME and system insets. |
| `FinoraTextField(..., label, hint, error)` / `FinoraAmountField(value, onValueChange, label, error, hint)` | Inputs. Amount stores digits only, shows "12 500" + FCFA. |
| `FinoraFormGroup(label, hint, error) { }` | Wrap any custom control to get label/hint/error + red bar. |
| `ErrorSummary(listOf(msg to { focusRequester.requestFocus() }))` | Top of a form after a failed submit, always with inline errors. |
| `RadioGroup(options, selected, onSelect, optionLabel, legend, hint, error)` | Pick one, 2 to ~6 options. |
| `CheckboxGroup(options, checked, onCheckedChange, optionLabel, ...)`, `FinoraCheckbox(checked, onCheckedChange, label)` | Pick any. |
| `SummaryList(listOf(SummaryRow(key, value, "Modifier", onChange)))` | "Vérifiez vos réponses" before saving. |
| `ConfirmationPanel(title, body)` | After saving a multi-step flow ("Objectif créé"). |
| `ActionRow(title, onClick, value, supporting, leadingIcon)` / `FinoraRow(onClick) { }` | Menus (Plans, Réglages), list items that open a detail. |
| `TaskListRow(title, status, onClick, statusTone)` | Setup checklists. |
| `SectionHeading(text, actionLabel, onAction)` | H2 inside a screen. |
| `FinoraTag(text, tone = Neutral/Positive/Negative)` | Short status ("Dépassé", "Payé"). |
| `MoneyText(amount, tone, style, signed, hidden)` | EVERY amount. Provide `LocalAmountsHidden` once at the root. |
| `InsetText(text)` / `WarningText(text)` / `Details(summary = "Aide") { }` | Aside / must-not-miss consequence / optional help. |
| `FinoraConfirmDialog(title, confirmLabel, onConfirm, onDismiss, destructive, body)` | Before destructive or irreversible actions. |
| `GuardedBottomSheet` / `FinoraBottomSheet(isDirty)` | Short frequent forms (add expense). |
| `FinoraSnackbarHost(hostState)` + `rememberUndoSnackbar` | Undo after delete. Use instead of SnackbarHost. |
| `FinoraTopBar(title, onBack, actions)`, `FinoraEmptyState`, `FinoraLoading`, `FinoraTimePickerDialog`, `FinoraMenuOption`, `FinoraDualRing` | As named. |
Material `Card`, `Button`, `OutlinedTextField`, `FilterChip` etc. should be replaced by the above when restyling.

## Content rules (GOV.UK, in French)
- Plain French, short sentences, "vous". No jargon ("reste à vivre" is fine; "solde disponible net" is not).
- Front-load the important word: "Courses : 12 500 FCFA restants", not "Il vous reste ... pour les courses".
- Sentence case everywhere ("Ajouter une dépense"), no title case, no full stop in buttons, titles or tags.
- Buttons say what happens: "Ajouter la dépense", "Supprimer le budget", not "OK" / "Valider".
- Frequent tasks (add expense) stay in one short sheet. Infrequent flows: one question per page with
  QuestionPage, then a "Vérifiez vos réponses" SummaryList, then save, then ConfirmationPanel.
- Errors: ErrorSummary at top + inline error on the field, same text. Say what to do: "Entrez un montant",
  "Le montant doit être supérieur à 0", never "Champ invalide".
- Hints go under the label, not in placeholders. Numbers: "12 500 FCFA" (MoneyText / formatFcfaFr). Dates: formatDateFr.
- Every icon-only control has a French contentDescription; decorative icons `null`. Touch targets ≥ 48dp.
