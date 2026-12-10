# Finora design system: implementation map

**The contract is `/DESIGN.md` at the repo root** (organic, expressive native mobile design).
Read it first. This file maps it to Finora's tokens and components. If they disagree, the root
contract wins; record any deliberate deviation in the list at the bottom of this file.

In short: warm ivory canvas, one deep forest-green hero per screen, muted sage / lilac / sand
surfaces for category and hierarchy, bold editorial titles, generous rounded shapes,
capsule buttons, a floating navigation pill, press feedback that springs back. Calm, never
noisy: no gradients, no outlines everywhere, no card per list row. French UI, FCFA.
Never hard-code a colour, size or curve in a screen.

## Colour (`MaterialTheme.colorScheme`, extensions in `ui/theme/Color.kt`)
| Contract role | Compose access |
|---|---|
| Canvas | `background` = `surface` |
| Surface (cards, sheets, dialogs) | `.card` = `surfaceContainer` |
| Surface subdued (fields, tracks, chips) | `surfaceVariant`; pressed `.surfacePressed` |
| Surface raised (floating nav, menus) | `.raised` = `surfaceContainerHigh*` |
| Text primary / secondary / tertiary | `onSurface` / `onSurfaceVariant` / `.textTertiary` |
| Outline subtle / interactive outline | `outlineVariant` (`.divider`) / `outline` |
| Primary / hero, on primary, hero muted content | `primary`, `onPrimary`, `.heroMuted` |
| Sage / lilac / sand surfaces + content | `primaryContainer` / `secondaryContainer` / `tertiaryContainer` (+ `on*`), or `.sage` `.lilac` `.sand`, `accent(key)` |
| Success / warning / error | `.positive` / `.warning` / `.negative` = `error`, tints `.positiveContainer` / `.warningContainer` / `.negativeContainer` |
| Focus | `.focus` |
Accent surfaces carry category or hierarchy, never status. Status always has text or a sign too.

## Type (`ui/theme/Type.kt`, system sans until a licensed font such as Manrope is approved)
`displayLarge` 48/54 hero number; `headlineLarge` 36/42 screen title; `titleLarge` 26/32 large section,
sheet and dialog titles; `titleMedium` 20/26 section heading and card title; `titleSmall` 17/25 row title;
`bodyLarge` 17/25 default; `bodyMedium` 15/22; `bodySmall` 13/18 metadata; `labelLarge` 16/22 buttons;
`labelMedium` 13/18 labels, tags, eyebrows. Amounts use `style.tabular` (MoneyText does it).

## Spacing and shape (`ui/theme/Spacing.kt`)
`FinoraSpacing`: xs 4, s 8, m 16, l 24, xl 32, xxl 48, `gutter` 20 (screen side padding), `card` 20
(card padding), `section` 32 (between sections), `minTouch` 48. `FinoraRadius`: s 12, field 18, card 24,
hero 32, sheet 32. `FinoraShapes`: `tag` 12, `small` 18 (fields, pressed rows), `card` 24, `hero` 32,
`pill`, `sheet` 32 top, `dialog` 28. Focus: `Modifier.finoraFocus()` before clickable; 2dp ring 2dp
outside, keyboard/D-pad only, on the focused element alone; never on text fields.
Only the floating nav has a shadow. No gradients, no glass.

## Motion (`ui/theme/Motion.kt`)
- Animate only occasional things. NO animation for tab switches, list items inserted while typing/filtering,
  digits while typing, search results. Tab routes use `EnterTransition.None`/`ExitTransition.None`.
- Every animation needs a purpose: press feedback, spatial continuity, avoiding a jarring change.
- Easing: `FinoraEasing.Out` for enter/exit/press, `InOut` for on-screen movement, `Drawer` for sheets.
  Never ease-in, never linear (except progress).
- Durations (`FinoraDuration`): press 120, small 180, page 250 / exit 200, sheet 320 / exit 220. Exit < enter. UI < 300ms.
- Never start from scale 0: `finoraEnter()` = fade + scale 0.95. Animate alpha and graphicsLayer only.
- `Modifier.pressScale(interactionSource)` on everything pressable: 100 ms ease-out down, spring back
  (damping 0.8, stiffness 450). 0.97 small controls, 0.98 large surfaces. Built into buttons, rows, nav.
- Reduced motion: `LocalReducedMotion.current` (system animator scale 0). No slide/scale, keep 150ms fades.
  All helpers (`finoraTween`, `finoraEnter/Exit`, `finoraExpand/Collapse`, nav transitions) obey it.
- NavGraph: `val t = rememberFinoraNavTransitions()` then pass `t.enter/t.exit/t.popEnter/t.popExit`
  (fade + 24dp slide, ease-out, 250/200ms). Also `finoraEnterTransition(slidePx, reduced)` etc.

## Components (package `com.finora.app.core.ui`)
| Component | When |
|---|---|
| `FinoraButton(onClick, text, variant = Primary/Secondary/Warning, fullWidth = true, leadingIcon)` | Capsule, 56dp. Primary = forest, Secondary = sage, Warning = error (destructive only). One Primary per screen, never two side by side. |
| `FinoraTextButton(text, onClick)` | Quiet primary-coloured text action ("Annuler", "Je ne sais pas"). |
| `FinoraIconButton(onClick, icon, contentDescription)` | Icon-only, 48dp, always a French verb description. |
| `FinoraBackLink(onClick)` | "Retour" at the top of question pages. |
| `QuestionPage(title, onPrimary, onBack, hint, error, primaryLabel = "Continuer", caption, onErrorClick) { field }` | Infrequent flows (add goal, debt, budget, onboarding): one question per screen. Title is the label; give the field `label = null`. Full screen; handles IME and system insets. |
| `FinoraTextField(..., label, hint, error)` / `FinoraAmountField(value, onValueChange, label, error, hint)` | 56dp, 18dp radius, subdued fill, persistent label; primary ring while editing, error ring + tint on error. Amount stores digits only, shows "12 500" + FCFA. |
| `FinoraFormGroup(label, hint, error) { }` | Wrap any custom control: label, hint, control, then red error with icon below. |
| `ErrorSummary(listOf(msg to { focusRequester.requestFocus() }))` | Top of a form after a failed submit, always with inline errors. |
| `RadioGroup(options, selected, onSelect, optionLabel, legend, hint, error)` | Pick one, 2 to ~6 options. |
| `CheckboxGroup(options, checked, onCheckedChange, optionLabel, ...)`, `FinoraCheckbox(checked, onCheckedChange, label)` | Pick any. |
| `SummaryList(listOf(SummaryRow(key, value, "Modifier", onChange)))` | "Vérifiez vos réponses" before saving. |
| `ConfirmationPanel(title, body)` | After saving a multi-step flow ("Objectif créé"). |
| `ActionRow(title, onClick, value, supporting, leadingIcon)` / `FinoraRow(onClick) { }` | Whitespace rows on the canvas (no card per row), 64dp+, 20dp gutter, rounded pressed tone, inset separator. Leading icon becomes an `IconBubble` (sage/lilac/sand). Place them full width. |
| `TaskListRow(title, status, onClick, statusTone)` | Setup checklists. |
| `SectionHeading(text, actionLabel, onAction)` | H2 inside a screen. |
| `FinoraTag(text, tone = Neutral/Positive/Negative)` | Short status ("Dépassé", "Payé"). |
| `MoneyText(amount, tone, style, signed, hidden)` | EVERY amount. Provide `LocalAmountsHidden` once at the root. |
| `InsetText(text)` / `WarningText(text)` / `Details(summary = "Aide") { }` | Aside / must-not-miss consequence / optional help. |
| `FinoraConfirmDialog(title, confirmLabel, onConfirm, onDismiss, destructive, body)` | Before destructive or irreversible actions. |
| `GuardedBottomSheet` / `FinoraBottomSheet(isDirty)` | Short frequent forms (add expense). |
| `FinoraSnackbarHost(hostState)` + `rememberUndoSnackbar` | Undo after delete. Use instead of SnackbarHost. |
| `FinoraSegmented(options, selected, onSelect, label)` | 2 to 4 mutually exclusive views or types (Dépense / Revenu, Semaine / Mois). Sliding capsule, haptic tick. |
| `FinoraChip(label, selected, onClick)` | Filters and quick picks (categories, periods). Check icon when selected. |
| `FinoraSwitch(checked, onCheckedChange, label, supporting)` | On/off settings. Whole row toggles. |
| `FinoraProgressBar(progress, tone, contentDescription)` | Budget use, goal progress. Never a raw Box bar. |
| `FinoraCard(tone = Surface/Sage/Lilac/Sand/Hero, onClick)` | Content blocks. One Hero per screen at most; tints are hierarchy/category, not status. |
| `FinoraGroup(title) { rows }` | Settings and detail facts: one rounded surface with rows inside. |
| `FinoraSearchField(value, onValueChange)` | Search at the top of long lists. |
| `RollingMoneyText(amount, style, color)` | Amounts that change while visible (hero balance, totals). |
| `StatusDot(text, tone)` | Compact status in dense rows. |
| `rememberFinoraHaptics()` -> `tick()` / `confirm()` / `reject()` | tick on selection change, confirm after a successful save/payment, reject when submit fails validation. Never on plain navigation taps. |
| `String.frTypo()` | Narrow no-break space before ? ! ; : in French titles and sentences (already applied in top bars, sheet titles, form labels). |
| `FinoraButton(..., loading = true)` | While saving: keeps label and width, shows a spinner, ignores taps. |
| `FinoraTopBar(title, onBack, actions)`, `FinoraEmptyState`, `FinoraLoading`, `FinoraTimePickerDialog`, `FinoraMenuOption`, `FinoraDualRing` | As named. |
Material `Card`, `Button`, `OutlinedTextField`, `FilterChip` etc. should be replaced by the above when restyling.

## Reach zones (One UI)

- Flow pages (`QuestionPage`, `FlowPage` with a title, `CheckAnswersPage`) use `ThumbZoneColumn`:
  the top ~38 % of a tall body is a reading area; answers and fields start right under it, around
  mid-screen, in thumb reach. The primary button stays pinned at the bottom.
- In a styled flow (`FlowSteps(style = FlowStyle(name, icon, accent))`) the reading area is filled by
  `FlowHeader`: a rounded panel in the flow's accent with a round back button and an "N sur M" pill
  at the top, a large faint icon, and the eyebrow ("Dette · Moussa"), title and hint at the bottom.
  The page's caption joins the eyebrow. The chosen answer fills with the same accent.
- Never bottom-anchor the whole page, and never leave the reading area empty: a lone back link above
  an empty band reads as broken.
- Under 560dp of body (keyboard up, small phone, large font) the reading area collapses to its
  content; nothing may be pushed off screen or panned.
- Sheets pin their primary button under the scrolling fields, right above the keyboard.
- Choices people act on go in the lower two thirds; the top is for reading (titles, figures).

## Colour ratios (Leonardo)

Each colour is placed by its WCAG contrast ratio against what it sits on (hue kept, lightness solved
in OKLCH), so a step means the same thing in every hue and in both themes. `PaletteContrastTest` pins them.

| Pair | Light | Dark |
|---|---|---|
| Tile (sage, lilac, sand, tints) vs canvas | 1.16 | 1.55 |
| Ink on its tile | 7.5 | 8.5 |
| Status ink (green, red, amber) vs canvas | 6.0 | 10 |
| Text / muted / tertiary vs canvas | 13 / 6.0 / 4.9 | 15 / 8.0 / 6.6 |
| Border / divider vs canvas | 3.7 / 1.19 | 4.45 / 1.62 |
| Hero inset vs hero | 1.3 | 1.3 |
| Segment thumb vs track | 1.23 | 1.9 |

No alpha on text or icons: a translucent colour has no fixed ratio. Add a token instead.

## Content rules (in French)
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

## Deviations from the root contract (keep this list honest)
- Typeface: none. Manrope (variable, SIL OFL, licence in `assets/licenses/manrope-OFL.txt`) is bundled
  as `res/font/manrope.ttf` and used for every style.
- Package layout stays `core/ui` + `ui/theme` instead of `ui/designsystem/...`: the contract says not
  to migrate architecture just for this.
- Screens written before the contract still use `FinoraSpacing.m` (16) as gutter in places; move them
  to `FinoraSpacing.gutter` when you touch them.
- Horizontal chip rows use `Modifier.bleedHorizontally()` with gutter content padding, so they scroll
  off the screen edge rather than the margin.

## Primitives added during the polish passes

- `FinoraBottomAction`: a screen's single main action, a full-width capsule pinned in the thumb zone. A 32dp fade is drawn above it, over the content, and takes no layout space. Use it instead of a "+" in the top bar.
- `Modifier.finoraEnter(order)`: one-time entrance (fade plus a 12dp rise, 320ms, 50ms per `order`). Skipped under reduced motion.
- `ActionRow(accent = n)`: pins the icon tile colour, so neighbouring rows cycle sage → lilac → sand.
- `FinoraConfirmDialog`: rendered as a bottom sheet, with full-width answers in the thumb zone. A destructive confirmation ticks when it opens.
- `SaveSignal` / `ConfirmOnSave`: the success haptic fires only after a ViewModel reports a completed write.
- `formatRelativeDateTimeFr()`: "aujourd'hui à 21:58", "hier à …", otherwise the full date.
- `FinoraEmptyState(body = …)`: a short title plus one sentence of guidance. Inside a lazy list, pass `Modifier.fillParentMaxHeight(0.7f)` so it sits low, near the action it points to.
- `LocalTabReselect` / `ScrollToTopOnTabReselect(state)`: tapping the current tab again scrolls its page back to the top.
- `formatFcfaFrOf(Long)`: the plain (non-composable) FCFA formatter for ViewModels, workers and notifications.
- `Modifier.focusOnAppear()`: focuses a step's only field and opens the keyboard after the page transition.
- `CharactersLeft(length, max)`: a quiet "Encore N caractères" under a capped field, shown only in the last quarter of the limit.
- `FinoraConfirmDialog(showDismiss = false)`: a single button for a plain acknowledgement.
- `FinoraTextField` puts the cursor at the end of a pre-filled value; selection is kept while typing.
- `AiConsentCopy`: the one wording for AI consent, used by the assistant and Réglages.
- Notifications use `R.drawable.ic_notification`, never the colour launcher icon. Notification actions that open the app use `PendingIntent.getActivity`, never a broadcast that starts an activity (Android 12+ blocks it).
