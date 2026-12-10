# Finora: every design and UX detail

The contract is `/DESIGN.md`. This file lists every concrete decision taken to meet it, from the
largest to the smallest, so nothing is accidental. Each line: what you see or feel, then why.

## 1. Identity and philosophy

- Warm ivory canvas (#F3F1EB), never pure white pages: pure white is reserved for raised things (the nav pill), so depth reads without shadows.
- One deep forest-green hero per screen at most: the eye always knows where to land first.
- Sage, lilac and sand surfaces mean category or hierarchy, never status: status is always also a word or a sign.
- Green is money in, red is overspending and errors, amber is caution. Money direction is also shown by "+" / "−".
- Dark mode is authored, not inverted: deep green-black canvas (#171C19), pale-lime primary (#C9DCA7), its own tinted surfaces.
- No gradients, no glass, no neon, no outline on every card, no stock Material ripples or purple: calm and premium.

## 2. Typography

- Manrope variable font bundled (SIL OFL licence shipped in `assets/licenses/manrope-OFL.txt`): one file, six weight instances (400 to 800) through the wght axis.
- Hero number 48/54 sp, bold, tracking −1.5: the balance reads as an object, not a label.
- Screen titles 36/42, −1.0 tracking; section titles 26/32, −0.5; card titles 20/26, −0.2: negative tracking only on large sizes, never on small text.
- Body 17/25 by default (larger than Material's 16): easier reading for long French sentences.
- Metadata 13/18, labels 13/18 medium: the smallest text is never lighter than regular weight.
- All amounts use tabular figures: digits do not jitter when a number changes, and columns align.
- Line heights are in sp, so they grow with the user's font size; no text sits in a fixed-height box.
- Typographic minus "−" (U+2212) for money out, not a hyphen.
- Thousands separated with a narrow no-break space ("12 500 FCFA"), so an amount never wraps in the middle.
- French punctuation spacing: `frTypo()` inserts a narrow no-break space before ? ! ; : and inside « », applied automatically to top-bar titles, sheet titles and form labels, so "Combien ?" never leaves the "?" alone on a new line.
- Top-bar titles may wrap to two lines instead of being cut.
- Date eyebrow on Home in French with a capital first letter ("Mercredi 9 décembre").

## 3. Colour details

- Every text colour pairs with its background at 4.5:1 or more; outlines of controls at 3:1.
- Secondary text is a warm grey-green (#535E53), not a cold grey, so the palette stays organic.
- Text selection handles and highlight use the brand green (22 % alpha), not Material purple.
- Snackbar action uses the sage tone on the dark snackbar, so the action reads as the brand.
- Window background and splash screen use the canvas colour in both themes: no white flash at launch, no black flash in dark mode.
- Status bar and navigation bar are transparent (edge to edge); their icons switch light/dark with the theme.
- Disabled controls fade to 50 % instead of turning grey: they keep their identity.

## 4. Shape and space

- Radii: 12 for tags and icon tiles, 18 for fields and compact controls, 24 for cards, 32 for the hero card and sheets, capsule for buttons, search and the nav pill: big things are rounder than small things.
- Inner radii follow outer padding (the "Disponible aujourd'hui" box sits in the hero with a smaller radius).
- 20 dp screen gutter (16 was too tight for the new type scale); 20 dp card padding; 32 dp between sections; 8 to 12 dp between related items.
- Lists are whitespace rows on the canvas, not a card per row; separators are inset to the text, never edge to edge.
- Only the floating nav pill has a shadow (soft, 6 dp, 10 % black): everything else separates by tone.

## 5. Touch, focus and feedback

- Every pressable thing scales: 0.97 for controls, 0.98 for big surfaces, 100 ms down, then a spring back (damping 0.8, stiffness 450) with no bounce.
- Buttons also darken slightly while pressed (10 % of their text colour), so feedback is visible even with animations off.
- Material ripples are switched off app-wide; feedback is always scale plus tone.
- Keyboard / D-pad focus ring: 2 dp in the focus green, drawn 2 dp outside the element, only on the element that has focus (no double rings), never on text fields (their own border shows focus).
- Minimum target 48 dp everywhere; primary buttons 56 dp; list rows 64 dp.
- Haptics only when meaningful: a light tick when a selection changes (segment, chip, switch, tab), a confirm pulse after a save, a reject pulse when a submit fails. Never on ordinary taps. They follow the system "touch feedback" setting automatically.
- Reduced motion (system "remove animations"): no scale, no slide, no rolling digits; short fades only.

## 6. Components

- Primary button: forest capsule, 56 dp, 24 dp side padding, 16 sp semibold label. One per screen, never two side by side.
- Secondary button: sage capsule, never competes with the primary.
- Destructive button: error red, only with explicit wording ("Supprimer le budget").
- Loading button: keeps its label and width (no layout jump), a small spinner replaces the icon, taps are ignored, TalkBack hears "En cours".
- Text button: quiet, primary-coloured semibold text, no underline, 48 dp target.
- Text field: 56 dp, 18 dp radius, subdued fill, label always visible above (never only a placeholder); no outline at rest, one 2 dp green ring while typing, a red ring and a faint red fill on error; the error message sits under the field with an icon and is announced "Erreur : …".
- Amount field: digits only, live "12 500" grouping, "FCFA" suffix in muted text, numeric keyboard, pasted text cleaned.
- Radio: 24 dp ring that turns green with a green dot. Checkbox: 7 dp-rounded square that fills green with a white check. Whole row is the target.
- Segmented control: subdued capsule track, the selected capsule slides with a spring, labels never move.
- Chip: 36 dp visual inside a 48 dp target, 12 dp radius; selected = solid green with a check icon (state not by colour alone).
- Switch: 52 x 32 capsule, 24 dp thumb that springs across, a check inside the thumb when on; the whole row toggles.
- Progress bar: 8 dp capsule, fills with a 600 ms ease-out on first show; red only when over budget, always next to a word.
- Cards: surface, sage, lilac, sand or hero tones; whole card is one target when tappable, never nested buttons inside.
- Grouped section: one rounded surface with a small muted title above, rows inside (settings, details).
- Search: 52 dp capsule, search icon, clear button appears only when there is text, keyboard "Rechercher" action.
- Icon tiles: 44 dp, 12 dp radius, tinted sage / lilac / sand; a row keeps the same colour every launch (derived from its title) and neighbours differ.
- Tags: 12 dp radius, medium 13 sp label; neutral tags are subdued, not coloured.
- Status dot: 8 dp dot plus a word, for dense rows.
- Empty state: 64 dp sage circle with the icon, one short line, one optional action.
- Loading: layout-shaped skeleton blocks with the card radius, announced once as "Chargement".
- Bottom sheet: 32 dp top corners, a 4 x 32 dp handle, 20 dp gutters, title with French spacing, a round subdued close button; closing a dirty form asks before discarding.
- Snackbar: floating, 18 dp radius, inset from the edges, above the nav, undo action in sage.
- Confirmation panel: hero-radius forest panel, fades and scales in from 0.95, announced politely.
- Error summary: soft red card at the top of a failed form, takes focus, each error is a link to its field.

## 7. Navigation

- Floating white nav pill, 20 dp from the screen edges, above the system gesture area, soft shadow.
- Active tab is a solid forest capsule with light icon and label; inactive tabs are muted; colour change animates in 220 ms.
- Every tab keeps a visible label (icons alone are ambiguous) and a 56 dp target.
- Tab switches are instant (no page animation): they happen many times a day.
- Content scrolls clear of the pill; the pill hides on focused full-screen flows.

## 8. Home

- Editorial header: date eyebrow, then a large "Bonjour." with a full stop, like a sentence said to you.
- Settings is a round subdued button, not a bare icon.
- Hero card in forest green, 32 dp radius, at least 160 dp tall: balance in 48 sp, the hide/show eye in the corner.
- "Disponible aujourd'hui" sits in a lighter inset box inside the hero, with the muted hero text colour for its label.
- Hiding amounts replaces every figure in the app with "•••••" and TalkBack hears "Montant masqué".

## 9. Opérations

- Large title "Opérations", then a capsule search field: "Nom, catégorie ou note".
- Period filter is a segmented control (Tout · Ce mois · 7 jours), not chips: one choice, one sliding capsule.
- Day headers are quiet labels ("Aujourd'hui", "Hier", then the date), never shouted.
- Each row: 44dp category tile (stable tint per category), name, "Catégorie · heure" in grey, signed amount on the right.
- "Sans catégorie" is said in words, not left blank.
- Swipe to delete reveals a rounded red "Supprimer" tray; a tick fires when you cross the threshold.
- Load error shows the reason and a "Réessayer" button; active filters with no results offer "Effacer les filtres".

## 10. Add-operation sheet

- Order follows the thought: amount, Dépense/Revenu, category, date, name, note.
- Amount field is focused on open, numeric keyboard, "FCFA" suffix inside the field, larger text (20sp, tabular).
- Category chips scroll edge to edge: the row bleeds past the margins, but the first chip still lines up with the gutter. The cut-off chip at the screen edge tells you it scrolls.
- "Automatique" is the first chip and preselected; the chip row auto-scrolls to the chosen category.
- Date chips: Aujourd'hui · Hier · Autre date (with a calendar icon), so the common cases are one tap.
- The note field is multi-line and writes from the top, like paper; single-line fields centre their text.
- The button says the action with its object: "Ajouter la dépense" / "Ajouter le revenu".
- The sheet stops below the status bar, so a tall sheet never slides under the clock.
- Haptics: confirm on save, reject on an invalid amount.

## 11. Transaction detail

- Editorial header (amount, then name), facts grouped in one card.
- A fee is hidden when amounts are hidden.
- One primary action ("Modifier"); secondary rows "Dupliquer" and "Répéter".
- Delete is red text that states the consequence, never a red slab.
- If the operation no longer exists, it says so and offers "Retour".

## 12. Onboarding

- One question per screen, 36sp title, hint under the label, field 8dp below the hint.
- The keyboard's Done key submits the step.
- On the empty fixed-expenses step, the main button reads "Passer cette étape"; once something is added, it reads "Continuer".
- Added expenses sit in a card with their total; each has a bin icon labelled "Supprimer <nom>" for screen readers.
- Review page: muted label above, answer bold and tabular below ("Le 25 du mois"), "Modifier" aligned on the centre of each row.
- The back link is a 48dp target; its focus ring shows only for a keyboard.

## 13. Plans

- Large title plus one-line lead: "préparés une fois, suivis de temps en temps".
- Budgets (sage) and Objectifs (lilac) as two equal-height tiles with a count or "Aucun".
- Over budget shows a dot plus a word, never colour alone.
- Dettes, Paiements récurrents and Catégories are grouped in one card with their counts; "Simuler" sits in its own group.
- Group titles are flush with the gutter, like every other heading.

## 14. Budgets, objectifs, dettes

- Empty states: sage circle icon, one sentence that says what the feature does for you, one secondary capsule ("Nouveau budget", "Ajouter une dette").
- Header actions: back arrow, title, then text ("Historique") or "+" on the right.
- Progress bars animate to their value (600ms), rounded ends, colour by tone; over-limit turns red with a word.
- Radio groups and checkboxes tick by themselves, so a screen never double-ticks.

## 15. Réglages

- Groups: Sécurité et confidentialité, Finances, Wave, Sauvegarde, Import et export, Préférences, Application, then the restore action alone at the bottom.
- A row's value ("Le 25", "Non connecté") hugs the chevron on one line; the title takes the rest of the row.
- App lock is visibly disabled with the reason "Code du téléphone requis" when the phone has no lock.
- Assistant IA says plainly what it does: "Envoie vos montants à Gemini".
- "Dernière : 9 déc. 2026, 21:55" under Sauvegarder maintenant.
- "Restaurer une sauvegarde" is red, with "Remplace vos données actuelles" underneath.
- Version caption at the very bottom: "Finora · version 1.1.0".
- Theme follows the in-app "Thème sombre" switch.

## 16. Bilan, Capacité, Assistant, lock screen

- **Bilan.**
  - One key figure at 36sp, then a Gagné/Dépensé pair.
  - Categories card with share bars and "32 % des dépenses".
  - Forecast card with rounded joins.
  - Loans in lilac, capacity in sage.
  - The verdict is a dot plus a word.
- **Capacité.**
  - One answer, then a verdict card with a ratio bar against 30 %.
  - Breakdown card; the keyboard chains from field to field.
  - All figures tabular.
- **Assistant.**
  - Bubbles: yours sage on the right, Finora's on the card colour on the left. 24dp corners with a 12dp "tail" corner, at most 85 % of the width, text selectable.
  - Capsule input grows to 4 lines. The 56dp send button is disabled when the input is empty.
  - "Réponse en cours…" while it answers, plus suggestion capsules.
- **Lock screen.**
  - 72dp sage tile, "Finora est verrouillé", and one line on how to unlock.
  - Error panel with a retry hint and a reject haptic.

## 17. Money, everywhere

- Hero amounts: digits large, "FCFA" at 42 % size, baseline-aligned, slightly transparent: the number leads.
- Body-size amounts: the unit at 80 %, so it never drops below about 13sp.
- A figure that is too wide shrinks to fit (down to 60 %) instead of being cut.
- Zero never carries a sign or a colour: "0 FCFA" in grey, never "−0 FCFA" in red.
- Digits roll up when a value grows and down when it shrinks (220ms); this is instant under reduced motion.
- Screen readers hear the spoken amount, and "Montant masqué" when amounts are hidden.
- The default category is written "Solde initial" (French sentence case), not "Solde Initial".

## 18. Verified on a device

All of this was checked on an Android 17 emulator (1080×2400), in light and dark:
- onboarding, Home, the add sheet with the keyboard up, Opérations, Plans, Budgets, Dettes and Réglages;
- fixes found that way: double top inset, text-button misalignment, field spacing, the review-page hierarchy, "−0", baseline of the small unit, chip row clipping, sheet under the status bar, centred multi-line notes, settings value rows, group title indent, and a sunken-looking segmented thumb in dark mode.


## 19. One thumb

- Each list screen's main action (Nouveau budget, Ajouter une dette, Nouvel objectif, Ajouter un paiement, Ajouter une catégorie) is a full-width capsule pinned at the bottom.
  - It used to be a "+" in the top corner, out of reach of the thumb.
  - There is one bottom action per screen; Home and Opérations use the same one.
- Content scrolls under a 24dp fade above that button, never under a hard line.
- Empty states sit a little below the middle, close to the button they point to, not stuck under the title. They no longer carry their own button when the bottom action does the job.
- Confirmations are short bottom sheets, not centred dialogs:
  - title, then the consequence;
  - then two full-width answers in the thumb zone: the decision first, "Annuler" or "Continuer" just below.
- A destructive confirmation gives a light tick when it opens.
- Text actions in a header ("Historique") end on the gutter, not on the screen edge.

## 20. Alive, not busy

- **Greeting.** "Bonjour." during the day, "Bonsoir." from 18h until 5h.
- **Home entrance.** Sections arrive top to bottom (hero, Aujourd'hui, Comprendre et décider):
  - each fades in while rising 12dp, over 320ms, 50ms apart;
  - this plays once per visit, never on scroll, and never under reduced motion.
- **Aujourd'hui grows smoothly** when an entry is added (240ms), instead of pushing the page at once.
- **Opérations.** A new or deleted operation slides its neighbours into place.
- **Navigation.** The icon of the tab you just chose pops in (0.8 to 1, soft spring); the others stay still.
- **Saving.**
  - The success vibration fires only once the operation is really saved.
  - A short receipt follows: "Dépense ajoutée · 4 500 FCFA", "Revenu ajouté · …", "Modifications enregistrées".
- **Loading.** Budgets and Dettes never flash "Aucun budget" while loading. A skeleton appears only if loading takes longer than 250ms, and then fades in.
- **Icon tiles.** In a group, neighbouring tiles cycle sage → lilac → sand, so two rows next to each other never share a colour.

## 21. Words and settings

- The whole app says "vous". This includes Capacité, the assistant errors, the update messages, and the Home tips ("Bravo : vous épargnez 25 % ce mois-ci.").
- **Appearance** is a three-way choice: Système · Clair · Sombre.
  - "Système" follows the phone and is the default.
  - Anyone who had switched the old dark toggle on keeps dark.
- In dark mode, the segmented track drops to the canvas, so the selected option clearly stands out.
- "Aller plus loin" became "Comprendre et décider".
- "Envoie vos montants à Gemini" became "Vos montants sont envoyés à Google Gemini".
- The name and note of an operation are trimmed when saved, so blank lines typed by accident are never stored.

## 22. The phone only says "done" when it is done

- **Success vibration.** Every form now plays it only once the database confirms the write: budgets, goals, debts, categories, recurring payments, and money added to or taken from a goal. A save that fails or is skipped stays silent.
  - In code, each ViewModel raises `saveSignal.saved()` and the screen answers through `ConfirmOnSave`.
- **Double tap.** Tapping "Enregistrer" twice never saves the same operation twice.
- **Old category name.** Older installs had a category spelled "Solde Initial"; it is renamed "Solde initial" once, at launch.

## 23. Small kindnesses

- **Days, not timestamps.**
  - An operation's date reads "Aujourd'hui à 21:58" or "Hier à 08:10". The last backup reads "Dernière : aujourd'hui à 09:12".
  - Goal deadlines read "Échéance : dans 12 jours", "demain" or "12 mars 2027", never "12/03/2027". "Échéance:" also gained the French space before the colon.
- **Payday.** On payday the Home date line says "Mercredi 9 décembre · Jour de paie", and the day before, "· Paie demain".
- **A gentle check, not a block.** From 1 000 000 FCFA, the new-operation form says "Montant élevé : vérifiez le nombre de zéros.", because an extra zero is the most common typo.
- **Search.** A search with no result repeats what was typed: "Aucun résultat pour « taxi »".
- **Copy the amount.** Long-press the amount of an operation to copy it as plain digits, ready to paste in Wave. A tick and "Montant copié" confirm it.
- **Notes.** A note saved earlier with blank lines is trimmed when shown.
- **Onboarding reassures.**
  - "Vos données restent sur votre téléphone."
  - For the balance: "Une estimation suffit : vous pourrez la corriger."
  - For payday: "Payé en fin de mois ? Indiquez 31, Finora prend le dernier jour du mois." This is true: payday 31 becomes the 28th, 30th or 31st.
- **Screenshot protection.** It follows the app lock as it really works: on only when the lock is enabled and the phone has a PIN, pattern or password. Without one, the lock cannot protect anything, so screenshots stay allowed instead of being blocked for nothing.
- **Bottom fade.** The fade above the bottom button is drawn over the content, so rows dissolve under it instead of being cut by a hard edge.

## 24. Finishing touches

- **Last row clear of the fade.** Every screen with a bottom button leaves at least 32dp below its last row, the height of the fade. Scrolled to the end, the last row is fully readable. Home and Opérations went from 24dp to 32dp.
- **Tap the current tab again** and its page scrolls smoothly back to the top (Accueil, Opérations, Plans), the gesture every phone user expects.
- **Greeting with the first name** given at onboarding: "Bonsoir, Awa."
  - Only the first word is used, and only if it fits the headline (12 characters at most); otherwise just "Bonsoir.".
- **Privacy holds everywhere.** With amounts hidden, long-pressing an operation's amount copies nothing.
- **Large text checked.** At 130% text size, Home and Opérations wrap ("Gagné" moves to its own line) instead of overflowing or cutting text.

## 25. Two hundred more details

One line per change, numbered in the order they were made. Each was built, and the visible ones were checked on the emulator.

1. Opérations: each day header shows that day's net, quietly, in the label colour (hidden while searching; respects hidden amounts).
2. Opérations: Back clears an active search before leaving the tab.
3. Opérations: scrolling the list puts the keyboard away.
4. New budget: the limit step shows "Le mois dernier, vous avez dépensé X" for that scope or category.
5. New goal, "Pour quand ?": each deadline shows its monthly effort ("Dans 6 mois · 150 000 FCFA par mois").
6. New operation: typing a name suggests up to 3 of your own frequent names (last 90 days); one tap fills it, keeps the automatic category, and moves on to the note.
7. Those suggestions scroll into view above the keyboard as they appear.
8. Name field capitalises every word (shop and people names), not only the first.
9. Deleting an operation names it in the undo message: "« Marche Sandaga » supprimée".
10. Deleting a category names it and says how many operations moved: "« Transport » supprimée · 12 opérations déplacées".
11. The default category's refusal explains itself: "Cette catégorie sert par défaut : elle ne peut pas être supprimée."
12. Deleting a budget names it: "Budget « Transport » supprimé" / "Budget global supprimé".
13. Home hero: when nothing is available today, a kind line explains why ("Vos charges à venir passent d'abord…") instead of a bare 0.
14. Amounts written by formatFcfa() are the same on every phone ("12 500 FCFA"), never "12,500" on an English-language phone.
15. Wave notifications say "Opération Wave" (channel "Opérations Wave"), the app's own word.
16. Wave notes read "Wave · Awa (frais : 250 FCFA)" instead of "Wave: Awa (frais: 250F)".
17. Debt repayment rules and notes read "Remboursement · Awa" (no bare colon).
18. A recurring payment triggered by hand is noted "Ajouté à la main" instead of "Manuel: Loyer".
19. "Calcul en cours…" uses a real ellipsis.
20. Assistant goals summary speaks plainly: "Vos objectifs sont dans les temps." instead of "Trajectoire d'élite confirmée."
21. "Opération dupliquée" instead of "Transaction dupliquée".
22. "Paiement récurrent créé, chaque mois à la même date" instead of "Règle récurrente créée".
23. Recurring date conflict: "Ce paiement est déjà enregistré pour cette date."
24. Capacité screen is titled "Ce que je peux financer", like the rows that open it.
25. "Historique des budgets" instead of a bare "Historique".
26. Debt summary row "Qui doit" instead of "Sens".
27. Deleting a debt says where payments go: "Les paiements déjà enregistrés restent dans vos opérations."
28. Goal detail: "À mettre de côté par mois" instead of an ambiguous "Par mois".
29. Deleting a goal reassures: "L'argent déjà mis de côté reste dans votre solde."
30. Category name taken: "Une catégorie porte déjà ce nom".
31. Category sheets titled "Modifier la catégorie" / "Nouvelle catégorie".
32. Recurring form: "Premier paiement" instead of "Début".
33. Lock subtitle: "Empreinte, visage ou code du téléphone", matching the lock screen.
34. Import result: "1 opération importée" / "12 opérations importées" (right word, right plural).
35. Import errors explain: "Ce fichier est trop volumineux." / "Ce fichier n'est pas une sauvegarde Finora."
36. Merge refusal says why: "Impossible de fusionner avec la catégorie par défaut."
37. Restore check asks "Restaurer cette sauvegarde ?".
38. The default category's delete sheet explains: "« Sans catégorie » est la catégorie par défaut : elle ne peut pas être supprimée."
39. Home "Aujourd'hui": "Et 3 autres dans Opérations" became a real link, "Voir les 3 autres", that opens the Opérations tab.
40. Home: no "Dépensé 0 FCFA" on a day with only income.
41. Every percentage passed through frTypo gets a narrow no-break space before "%" (never wraps away from its number).
42. Home category shares and the savings tip use that same "25 %" spacing.
43. Bilan: "32 % des dépenses" and the credit ratio use the narrow space.
44. Capacité: the no-new-credit warning states the real ratio ("vos crédits prennent déjà 42 %…") instead of always "déjà à 30 %".
45. Capacité: interest rates read "5 %" not "5,0 %", with the narrow space.
46. Assistant: every figure (per day, net worth, projections, emergency fund) obeys "Masquer les montants".
47. Assistant: no double send; the send button is disabled while an answer is being written.
48. Assistant: the chat field carries a screen-reader label, "Votre question".
49. Assistant: "Mois couverts" reads "2,5 mois" (French decimal, with its unit; no trailing ",0").
50. Assistant: the 14-day chart labels days as "12 déc." instead of "12/12".
51. Assistant: highlighted days are written "12 mars", so the question sent reads "Pourquoi cette baisse du 12 mars ?".
52. Assistant: drops use a true minus sign (U+2212) instead of a hyphen.
53. Editing an operation survives rotation: the open edit is restored from its id.
54. The operation form counts a changed date or category as a change, so swiping it away asks before discarding.
55. The date picker for an operation cannot pick a day after today.
56. Negative-balance warning: "Votre solde passera sous zéro" / "Après cette dépense : −12 500 FCFA." with a true minus sign.
57. Fewer-alerts acknowledgement no longer speaks as "je": "Finora vous alertera moins pour ce type de dépense."
58. Empty states accept a guidance line under the title (new body parameter).
59. Opérations empty: "Aucune opération pour l'instant" + "Touchez « Ajouter une opération » en bas de l'écran pour commencer."
60. Empty states inside lists (Opérations, Objectifs, Catégories, Paiements récurrents, Wave) sit low on the screen, near the bottom button, instead of under the filters.
61. Objectifs empty state: short title + guidance line instead of one long sentence.
62. Paiements récurrents empty state: title + "ajoutez-les une fois, Finora s'en souvient."
63. Wave inbox empty: "Tout est à jour" + "Les nouvelles opérations Wave apparaîtront ici."
64. "Répéter chaque mois" tapped twice does not create a twin rule; it says "Cette opération est déjà répétée chaque mois".
65. Repeat confirmation says when: "Paiement récurrent créé · le 9 de chaque mois".
66. Operation detail names the category once (its own row), not also in the eyebrow.
67. Bilan is titled with its month: "Bilan de décembre".
68. Bilan: with no income set, "Ce que je peux financer" explains how to unlock it instead of a heading over nothing.
69. Bilan forecast: "Plus bas, le 12 décembre" (no year when it is this year).
70. Budget rows end with "par mois" / "par semaine" instead of "mensuel" / "hebdomadaire".
71. Budget summary labels the amount "Limite", what it really is.
72. "Budget enregistré" repeats what was set: "85 000 FCFA par mois · Transport".
73. (Bilan/Budget) Weekly budgets read naturally everywhere ("par semaine").
74. Debt detail shows "Dette" as its title while loading, never a blank bar.
75. Goal detail shows "Objectif" while loading.
76. Debt detail leaves 32dp under its last block, clear of the bottom button.
77. Goal detail leaves the same 32dp.
78. A late debt keeps "40 % remboursé · prochain le 12 janv." next to its "En retard" tag instead of losing it.
79. Putting money into a goal or taking it out shows a receipt: "25 000 FCFA ajoutés à « Voyage »" / "retirés de".
80. Paiements récurrents: an open edit, delete or "add now" confirmation survives rotation.
81. Paiements récurrents totals are monthly equivalents (weekly × 52/12, yearly ÷ 12…), so they add like with like.
82. Those totals are labelled "Entrées par mois" / "Sorties par mois".
83. Deleting a recurring payment says "Les opérations déjà créées restent."
84. Deleting a recurring payment can be undone ("« Loyer » supprimé" · Annuler).
85. "Ajouter maintenant ?" says what will happen: "Une dépense de 150 000 FCFA sera ajoutée aujourd'hui."
86. "Ajouter maintenant" vibrates only after the operation is written, then shows "Dépense ajoutée · 150 000 FCFA".
87. Pausing or resuming a recurring payment confirms it: "« Netflix » mis en pause" / "repris".
88. Recurring form: changing only the rhythm, type, category or a date counts as a change, so a swipe-away asks first.
89. Edit forms say "Enregistrer les modifications" (recurring, categories), like the operation form.
90. Category icons in recurring-form chips are 16dp, the same as in the operation form, so chips match across sheets.
91. Editing a category survives rotation.
92. Deleting a category with operations says where they go when no target is picked: "…Sans choix, elles iront dans la catégorie par défaut."
93. Réglages: the Wave row refreshes when you come back from the system access screen, instead of still saying "Non connecté".
94. Refused notifications are not a dead end: "Notifications désactivées. Autorisez-les dans les réglages du téléphone." with an "Ouvrir" action.
95. "Sauvegarder maintenant" shows "Sauvegarde en cours…" while it runs.
96. "Exporter une sauvegarde" (Fichier JSON, à garder en lieu sûr) instead of a bare "Exporter".
97. "Partager une sauvegarde" instead of "Partager".
98. "Exporter en CSV" with "Pour un tableur (Excel, Sheets)" instead of "Export CSV".
99. Backups to restore are listed as "Aujourd'hui à 21:55" / "Hier à …".
100. "Rappels" says what it covers ("Paiements à venir et budgets") and asks for the notification permission when switched on.
101. Confirmation sheets can show a single button for a plain acknowledgement (no "OK" + "Fermer" doing the same thing).
102. "Finora est à jour" says which version: "Vous avez la dernière version (1.1.0)." with one "OK".
103. A failed update check is titled "Vérification impossible" and offers "Réessayer".
104. Its message no longer repeats the title: "Vérifiez votre connexion, puis réessayez."
105. "Rechercher une mise à jour" shows "Recherche…" while checking (the version stays in the footer, said once).
106. The download progress reads "42 %" with the narrow space.
107. Every one-question step (goal name and amount, debt name and amount, budget limit, payday, onboarding balance) opens focused with the keyboard up.
108. New modifier focusOnAppear(): focuses after the page transition, so the keyboard never fights the slide.
109. New goal / new debt: going back from the first step with something typed asks "Abandonner les modifications ?" instead of losing it silently.
110. Going back through flow steps keeps every answer already typed.
111. The review step no longer shows the monthly effort twice (row + hint); the hint stays.
112. A goal's advice respects "Masquer les montants": "Mettez un peu plus de côté chaque mois" instead of revealing the figure.
113. Goal advice when the month is in the red is kind, not a verdict: "Ce mois-ci, les dépenses dépassent les revenus : l'objectif peut attendre un peu."
114. Goal advice when behind says why: "…de plus de côté chaque mois pour tenir l'échéance."
115. Goal on track is encouraged: "Vous êtes dans les temps. Continuez comme ça."
116. Today's list on Accueil never shows a vague "Opération": it falls back to the note's first line, then "Revenu"/"Dépense".
117. Réglages → Préférences → "Prénom": set or change the name used by the greeting ("Bonsoir, Awa.") at any time; blank removes it.
118. The name page explains itself: "Votre prénom, pour vous saluer sur l'accueil. Laissez vide pour ne pas l'afficher."
119. Names are tidied on save (trimmed, inner spaces collapsed) and capped at 30 characters.
120. Réglages keeps its scroll position when you come back from a question page (délai, jour de paie, prénom…).
121. Every pre-filled text field puts the cursor at the end, so editing "Loyer" types after it, not before (fixed once in FinoraTextField).
122. Every "Abandonner les modifications ?" prompt says what is at stake: "Ce que vous avez saisi sera perdu."
123. Deleting a goal returns to the list with a receipt: "« Voyage » supprimé".
124. Deleting a debt returns to the list with a receipt: "Dette « Moussa » supprimée".
125. Dettes now has a snackbar area, so its messages have somewhere to appear.
126. Capped names warn before the limit: "Encore 5 caractères" … "Longueur maximale atteinte" (debt, goal, category, first name), only in the last quarter.
127. New CharactersLeft primitive, right-aligned under the field, quiet bodySmall.
128. One AI consent text everywhere (assistant and Réglages): same title, same promise.
129. The consent says exactly what leaves the phone: "votre question et quelques totaux (solde, marge, projection). Jamais le détail de vos opérations."
130. It says how to change your mind: "Vous pouvez arrêter à tout moment dans Réglages."
131. Declining is "Pas maintenant", not a hard "Refuser".
132. Notifications use the monochrome Finora glyph (ic_notification) instead of the colour launcher icon, which Android draws as a white square.
133. Weekly reminder is titled "Finora", not "Finora Co-pilot".
134. Weekly reminder speaks French, not franglais: no "streak", "logger" or "transactions".
135. Weekly reminder agrees in number: "Encore 1 opération…" / "Encore 3 opérations…".
136. Weekly reminder on a complete week is a compliment: "Belle semaine : vos opérations sont à jour. Continuez demain."
137. Budget alert title without alarm emoji: "Un budget part vite" / "2 budgets partent vite".
138. Budget alert text reads "Courses : 62 % déjà dépensé avant la mi-mois." (or "mi-semaine"), with French spacing.
139. Tapping the budget alert opens Budgets (it used to do nothing).
140. Notification channels have plain names in the system settings: "Rappels", "Alertes de budget", "Opérations Wave" (one name for the Wave channel, not two).
141. Channel descriptions explain the benefit: "Un petit rappel pour noter vos dépenses.", "Propose d'enregistrer chaque paiement Wave détecté."
142. Wave notification "Modifier" works on Android 12+: it opens the app directly instead of through a broadcast the system blocks.
143. Tapping the Wave notification itself opens the operation for review (it used to do nothing).
144. Opening a Wave suggestion from its notification removes the notification.
145. Wave notification reads as a sentence: "Payé 5 000 FCFA à Awa" / "Reçu 5 000 FCFA de Awa" instead of "Payé 5 000 FCFA (Awa)".
146. With no counterparty it just says "Payé 5 000 FCFA", never "()".
147. The recurring-payment calendar matches the operation calendar (card colour, dialog radius, no grey tint).
148. Searching Opérations shows how many matched ("1 résultat" / "12 résultats"), announced by TalkBack.
149. The count is honest with paging: "Plus de 50 résultats" until the last page has loaded.
150. A search that finds nothing with a period active names the second filter: "Recherche limitée à : ce mois."
151. Budget history months are French ("nov.", "déc.") instead of English enum names ("Nov", "Dec").
152. Weekly history bars are labelled by their start date ("12/11") instead of a cryptic "S-2".
153. Budget history uses the list's words: "Toutes les dépenses" (not "Global"), "Sans catégorie" for a removed category.
154. Wave bulk receipts agree in number: "1 opération ajoutée" / "3 opérations ajoutées" (and "ignorée(s)").
155. Wave accept vibrates with the receipt, after the write, never on a tap that then finds the item already handled.
156. "Ajouter N opérations ?" hides its total when amounts are hidden.
157. The new-budget limit hint ("Le mois dernier, vous avez dépensé …") stays out when amounts are hidden.
158. Assistant: no empty bubble next to "Réponse en cours…"; the reply appears once it has words.
159. Assistant: a rotation no longer overwrites what you typed with the suggested question.
160. Bilan: with no income, the "Ajoutez vos revenus…" guidance actually shows instead of a negative "Reste" and "Risqué".
161. Bilan and Capacité phrase the ratio the same way: "Crédits : 42 % du revenu (max 30 %)".
162. Capacité with no income: an empty state "Ajoutez vos revenus" with a button to Paiements récurrents, not a dead end of negatives.
163. Capacité never claims "déjà 30 %" when the real ratio is lower: it states the true figure.
164. One name for one figure: "Mensualité de crédit possible" on both Bilan and Capacité.
165. One name for one figure: "Reste chaque mois" everywhere (was "Reste" / "Reste par mois").
166. "sans intérêt" (singular, as French writes it).
167. Capacité's loading skeleton lines up with the content (gutter only, no extra inset).
168. Bilan groups uncategorised spending as "Sans catégorie", the app's word, not "Autres".
169. "Meilleur mois : décembre", lowercase mid-sentence as French writes it.
170. Operation detail title falls back like Accueil: name → first line of the note → category → "Revenu"/"Dépense", never "Opération".
171. Operation detail always shows the Catégorie row; without one it says "Sans catégorie".
172. Assistant's month summary says "Reste ce mois" instead of "Bilan", which is a screen's name.
173. Assistant peak suggestion is a question in the "vous" register like its pair: "Pourquoi cette hausse du 12 mars ?"
174. Budgets empty state: title "Aucun budget pour l'instant" + body "Fixez une limite : Finora vous prévient avant de la dépasser."
175. Budget history empty state split the same way: title + "Les périodes passées de vos budgets apparaîtront ici."
176. Accueil's repayment reminder counts down: "Dans 4 jours" for the coming week.
177. Further repayment dates drop the year when it is this year ("12 janv.").
178. The reminder is called "Prochain remboursement", not "Prochaine dette".
179. Notes that start with a blank line still give Accueil a real title (first non-blank line, trimmed).
180. Onboarding fixed-expense name warns before its 40-character limit.
181. Onboarding: the error link after a failed save retries the save instead of doing nothing.
182. Loading skeletons on Accueil, Plans, Bilan, Assistant line up with the content (no extra 4dp inset).
183. Bilan forecast with hidden amounts still tells TalkBack when the low point comes.
184. "Posez une question ou essayez :" (no comma before "ou").
185. Rollover hint is one clean sentence: "Ce qui reste s'ajoute à la période suivante ; un dépassement s'en déduit."
186. Removed an unused score card whose "72 / 100" contradicted the assistant's "72 sur 100".
187. "Dupliquer" leaves the screen and says "Opération dupliquée" only once the copy is written; a failure stays with "La copie n'a pas pu être enregistrée. Réessayez."
188. Wave sheet's main button names the task and its size: "Valider les 3 opérations" / "Valider l'opération" instead of "Voir les opérations".
189. Wave sheet, not yet connected: says what the system screen is for ("Dans l'écran suivant, activez Finora, puis revenez ici.").
190. Réglages states the version once, in the footer (no second copy under "Rechercher une mise à jour").
191. Restoring says what protects you: "Par sécurité, Finora sauvegarde d'abord vos données actuelles." (it does).
192. The backup chosen for a restore is named relatively ("Hier à 21:55"), like in the list just before.
193. Marking a debt as settled confirms it: "Dette soldée. Bravo."
194. If that also stopped its automatic repayment, it says so: "Dette soldée. Le remboursement automatique est arrêté."
195. The contribution that completes a goal is celebrated: "Objectif « Voyage » atteint. Bravo !" instead of the usual receipt.
196. Paiements récurrents: the next date reads "Prochain : demain" instead of tomorrow's date.
197. A paused recurring payment says "· En pause" instead of only turning grey.
198. Each budget row says what is left: "Reste 12 000 FCFA", or "Dépassé de 4 500 FCFA" in red.
199. That line follows "Masquer les montants".
200. A reached goal no longer says "Atteint" three times: the "Fin estimée : Atteint" row is dropped (tag and bar already say it).

## 26. A third round of two hundred

Same rules as section 25: one line per change, numbered in order, each one built, the visible ones checked on the emulator in light mode (and dark where colours changed). This round also fixed real bugs found along the way; they are marked "Bug:".

1. Colour, Leonardo method: every accent tile (sage, lilac, sand, red tint) sits at exactly 1.16:1 from the light canvas. Before, 1.12–1.18, so lilac jumped out and red tint sank.
2. Dark accent tiles all sit at 1.55:1 (were 1.36–1.63; the red tint looked muddy).
3. Text on tiles shares one ratio: 7.5:1 light (was 8.9 / 7.5 / 6.5, so sand labels looked faded), 8.5:1 dark.
4. Status colours share one ratio: green, red and amber at 6.0:1 light (amber was weaker at 5.76) and 10:1 dark.
5. Tiles gained a little chroma (OKLCH C ≈ 0.042) at the same contrast: more colourful, not louder.
6. Status words stay ≥ 5:1 on their own tints and ≥ 6.7:1 on cards.
7. A unit test (PaletteContrastTest) locks these ratios for both themes, so a future tweak cannot drift silently.
8. The assistant's chart fallback no longer uses a stray Tailwind slate (#64748B) and calls it "Sans catégorie", not "Autre".
9. Plans: Dettes, Paiements récurrents, Catégories and "Ce que je peux financer" get coloured icon tiles like Réglages.
10. A concept keeps its colour on every screen: Budgets sage, Objectifs/Dettes/Catégories lilac, Paiements récurrents sand.
11. Réglages has one icon column from top to bottom: Verrouiller (lock), Délai (timer), Assistant IA, Sauvegarder maintenant, Sauvegarde quotidienne, Prénom, Apparence, Rappels now have tiles too.
12. Switches can carry an icon tile (FinoraSwitch leadingIcon), so on/off rows line up with navigation rows.
13. "Apparence" puts its tile and title on one line and lets the three-way choice span the full width under it.
14. Tile colours alternate inside every group, so no two neighbours share a hue.
15. A disabled switch dims its tile along with its label (e.g. "Verrouiller l'application" without a phone lock).
16. Colours agree across screens: Capacité is lilac and the assistant sage everywhere (Accueil, Plans, Réglages), the lock row sand.
17. Dark sand keeps the 1.55 ratio at lower chroma (C 0.028): a warm sand, not the muddy brown that extra chroma gave it.
18. Dark segmented controls ("Dépense / Revenu", "Tout / Ce mois / 7 jours", Apparence): the selected pill sits 1.9:1 above its track (was 1.46, barely visible).
19. New palette token segmentThumb: white in light, its own Leonardo step in dark, so the floating nav colour is not reused for a different job.
20. Empty states take their section's colour: Objectifs, Dettes, Catégories, Capacité and Wave lilac; Paiements récurrents sand; Budgets sage.
21. Empty-state titles are titleMedium in full ink, the guidance stays muted: two clear levels instead of two greys.
22. FinoraEmptyState gained an accent parameter (0 sage, 1 lilac, 2 sand), reusing the same Leonardo tile pairs as icon tiles.
23. The hero's "Disponible aujourd'hui" panel is a solid colour at 1.3:1 from the hero in both themes. The old 10% overlay gave 1.37 in light and only 1.19 in dark, where the panel nearly vanished.
24. That panel keeps the hero's green hue instead of a greyish white wash.
25. The palette test also covers the hero: panel step 1.3, muted text ≥ 4.5 and figures ≥ 7 on the panel.
26. Assistant: the emergency-fund bar sits clear of the card above it instead of touching its edge like a broken border.
27. Color.kt documents the Leonardo ratio table (tiles, ink on tiles, status ink, hero inset, segment thumb) next to the tokens, and the stale "5.6:1" notes are corrected.
28. Dark secondary text steps down clearly from main text (8.0:1 vs 15:1; was 10.4, nearly the same grey), so subtitles read as subtitles.
29. Dark tertiary text (dates, counts) at 6.6:1: the same muted-to-tertiary step as light (1.22), and still ≥ 4.5 on the raised nav.
30. Dark dividers drop to 1.62:1 (were 1.95, heavier than in light): lists separate without striping.
31. Dark borders at 4.45:1 (were 5.28): fields are outlined, not boxed, and still ≥ 3:1 on every surface.
32. The palette test also pins the hierarchy: text ≥ 1.8× muted, the muted-to-tertiary step, tertiary on raised, and border on raised.
33. Radio and checkbox rows: the chosen row fills with the sage tile (fades in over 160 ms, instant with reduced motion), so the answer shows across the whole row, not only in a 12dp dot.
34. Goal deadline choices put the date on line one and the monthly effort under it ("Dans 6 mois" / "75 000 FCFA par mois"), which makes them easy to compare down the column.
35. Confirmation panels open with a check in a circle of the hero's inset colour: "done" reads before the words do.
36. Goal, budget and debt confirmations add one calm "what happens next" line under the panel (e.g. "Finora vous prévient quand vous approchez de la limite, avant de la dépasser.").
37. Budget limit step: "Reporter ce qui reste" sits 16dp below the amount, so it reads as an option and not as the field's hint.
38. Category tiles share one coloured component (CategoryTile): the same category has the same sage/lilac/sand tile in Opérations, Catégories and Paiements récurrents (two of them were grey).
39. The fallback category glyph takes its tile's ink colour instead of the default content colour.
40. Question pages follow One UI's reach zones: the top third is a reading area holding the large question (sitting at its bottom), and answers and fields start mid-screen, within the thumb's reach.
41. With the keyboard up or on small screens, the reading area collapses to its content: Retour, question, field and Continuer all stay visible above the keys.
42. "Vérifiez vos réponses" uses the same split: title in the reading area, summary rows from mid-screen.
43. A question's hint sits with the title in the reading area; the error stays with the answers it concerns.
44. "Retour" travels with the question as one block (One UI style) instead of sitting alone at the top edge above an empty band; the reading area shrinks to 28 % of the body.
45. Question flows get a coloured header panel in their section's Leonardo tile (Objectif and Dette lilac, Budget, Réglages and Bienvenue sage), filling the reading area instead of leaving bare canvas.
46. The panel carries a round 48dp back button on the card colour (no stranded "Retour" link), and a "2 sur 4" step pill.
47. The flow's name and icon ("Nouvel objectif", flag) sit above the question as an eyebrow, all in the tile's ink (7.5:1 / 8.5:1).
48. A large decorative icon sits one small step off the tile (about 1.3:1): present but never competing, and hidden when the keyboard makes the panel compact.
49. The reading panel takes 38 % of a tall body, so short lists of choices land in the middle of the screen, close to the thumb.
50. The check page ("Vérifiez vos réponses") shares the panel, so a flow looks like one piece from first question to last.
51. One pressed rule for filled controls: 10 % of the content colour composited over the fill (buttons, cards, send button). The secondary button no longer goes see-through on press.
52. One pressed rule for rows: solid surfacePressed (switch rows used half of it and looked like a missed tap).
53. One disabled opacity (0.5) for buttons, text buttons, icon buttons, switch tracks, fields and icon tiles; it was 0.4, 0.45, 0.5 and 0.6.
54. FinoraAlpha holds both values, with the rule written next to them.
55. The Assistant send button's focus ring follows its circle (the ring was a 32dp-radius rounded square on a 56dp circle).
56. FCFA units take a solid quieter token (heroMuted on the hero) instead of 72 % of the figure's colour.
57. The empty-state guidance uses solid muted ink (was 80 % alpha), so its measured 6:1 holds.
58. Destructive actions and over-budget figures use the "negative" role everywhere (delete goal/debt/budget/category/recurring, Restaurer); "error" is kept for form validation only.
59. New spacing token sm = 12dp replaces four spellings of 12 (literal, s + xs, m − xs, gutter − 12).
60. Radius tokens for the checkbox (7dp), dialogs and 56dp pills (28dp); no literal radii remain in shared components.
61. Card focus rings use the radius tokens of the card they wrap (hero 32, card 24).
62. Icon tiles: 24dp glyph in every 44dp tile (IconBubble was 22, category tiles 24).
63. Inline status icons are 20dp everywhere (field errors were 18, list and lock-screen errors 24).
64. One back glyph (rounded arrow) in the top bar, the Retour link and the flow header (the link used a chevron).
65. Panels on the card shape (error summary, summary list, inset text, warning, details, Wave count) use the card's 20dp inner padding, like every other card (were 16).
66. Accueil's "Aujourd'hui" rows show the same coloured category tile as Opérations.
67. One naming rule for operations on every screen: name, else first note line, else category, else Dépense/Revenu. An unnamed expense reads "Abonnements", not "Dépense" (or "Opération" in the list).
68. Row subtitles never repeat the title: the category shows under a named operation, only the time under one titled by its category.
69. Chips are capsules, matching the segmented control and buttons beside them in the add sheet (they were 12dp rounded rectangles).
70. Debt detail: "Paiements" is a grouped card like "Détails" above it (one heading style and one surface per screen), with dividers inset to the text.
71. An empty payment list explains itself inside the card: "Chaque remboursement noté apparaîtra ici."
72. Group titles (Réglages, Plans, details) are announced as headings by TalkBack, so people can jump between sections.
73. Facts read the same everywhere: muted bodyMedium label, titleSmall value (goal and debt details used bodyLarge keys; operation detail had a bodySmall label over a bodyLarge value).
74. A goal's percentage is a quiet labelMedium echo of its bar, as on budgets (it was a second headline).
75. Amounts in list rows use titleSmall on every screen (Opérations, Accueil and Bilan were bodyLarge, the rest titleSmall).
76. One shape for "a big glyph": a 64dp circle with a 32dp icon on the lock screen and in every empty state (the lock screen used a 72dp rounded square).
77. The floating navigation's shadow is tinted with the app's green-grey ink in light mode (black in dark) instead of neutral black, so it sits softly on the warm canvas.
78. The update download is a bottom sheet like every other update state (it was a centred dialog on the canvas colour), using the app's own progress bar.
79. The download sheet can't be swiped away mid-download, and says what happens next: "Finora s'installera ensuite, vos données restent en place."
80. Card icons (Plans' Budgets/Objectifs cards, the Wave notice) state their 24dp size and the card's ink instead of relying on defaults.
81. Remaining raw dp in shared components (4, 16, 48) now use their tokens (xs, m, minTouch).
82. A reached goal says so warmly under its bar ("Bravo, vous y êtes ! L'argent pour « Moto » est prêt.") and what comes next, rather than only an "Atteint" tag.
83. Plans counts reached goals: "1 atteint" (or "2 en cours · 1 atteint") instead of "Aucun" when every goal is reached.
84. Budget rows sit on one grouped card (rounded only at its ends), like the lists on Plans and Réglages, instead of floating on the canvas.
85. Each budget shows its category's coloured tile; "Toutes les dépenses" gets the Budgets chart in sage.
86. "Reste 193 000 FCFA" is in full-ink labelLarge: what's left is the figure people look for before spending, not a footnote.
87. Default categories have everyday French names: "Activité pro" (was Business), "Achats" (Shopping), "Eau et électricité" (Services), "Dons" (Charité).
88. The auto-categoriser follows the new names (Senelec, SDE, eau → Eau et électricité; internet → Factures; shopping → Achats).
89. Bilan: each category shows its coloured tile, and its bar is drawn in that tile's ink, so the colour links the row to the same category in Opérations.
90. Bilan's 30-day forecast has a soft sage area fading into the card under the line: the trend reads as a shape, not a wire.
91. The forecast marks its low point with a ringed dot, which is exactly what the "Plus bas, le 9 janvier" caption describes.
92. Bilan says "Aucune dette en cours, ni dans un sens ni dans l'autre." instead of a lilac card with two lines of 0 FCFA.
93. The operation detail shows its category's tile beside the "Dépense" eyebrow: the same picture as the row it was opened from.
94. "Répéter chaque mois" uses sand, the colour of Paiements récurrents everywhere, and "Dupliquer" lilac (both were chosen by hashing the label).
95. The emergency-fund bar sits inside its card, right under "Épargne de secours", which it echoes (it floated below the card).
96. A full emergency fund turns its bar green, the same "done" colour as a reached goal.
97. The health score says what the number means ("68 sur 100 · Correcte"; Bonne from 70, À renforcer under 40), and its bar takes the matching colour.
98. SummaryList gained a footer slot for content that belongs inside the card.
99. Empty states with a sentence-long title are split into a short title and a line of guidance ("Aucune dette pour l'instant" / "Notez ce que vous devez…"; "Objectif introuvable" / "Il a peut-être été supprimé.").
100. In a coloured flow the chosen answer fills with the flow's own colour (lilac for debts and goals) instead of always sage.
101. Repayment plans read as one phrase ("6 250 FCFA par semaine", not "6 250 FCFA · hebdomadaire"); the hint says what tells them apart ("12 versements · 27 156 FCFA par mois") instead of repeating "≈ 3 mois" on every option; "Pas de plan" explains itself.
102. Debts, like Budgets, now draw their rows as one card per section; a shared `Modifier.groupedItem(index, lastIndex)` keeps lazy lists grouped with corners rounded only at the ends.
103. Each debt shows the person's initial inside its ring on lilac, so a debt with nothing repaid is a face, not an empty grey circle.
104. A debt without a plan shows its deadline in the row ("À rendre avant le 10 mars 2027"); with nothing repaid, "0 % remboursé" is dropped as noise.
105. Debt row subtitles wrap to two lines instead of cutting off the date.
106. The debt hero's bottom line gives the deadline ("Avant le 10 mars 2027", "Échéance passée le …", "Sans date limite") instead of repeating "Je dois" under "Reste à rembourser".
107. The debt's Details card no longer repeats the deadline while the hero shows it (kept once the debt is settled).
108. In a coloured flow, the page caption joins the eyebrow ("Dette · Moussa") instead of floating above the panel.
109. Payments on a debt are dated "Aujourd'hui" / "Hier" like Opérations (new `formatRelativeDateFr`).
110. The duplicate warning says "existe déjà aujourd'hui" rather than "le 10 déc. 2026" for something entered minutes ago.
111. New shared `ProgressAvatar`: a progress ring around a tinted disc holding a letter or an icon; it turns into a green check once done (green on green tint: 5.2:1 light, 6.5:1 dark).
112. Goals show a lilac flag inside their ring, and a green check once reached.
113. Goal rows sit on one card per section, like Budgets and Debts.
114. A reached goal drops its "100 %": the "Atteint" tag and the check already say it.
115. The "Mes dettes" shortcut on Objectifs sits on a card like every other link row.
116. The 32 categories sit on one card, like the other lists.
117. Category rows end with a chevron: they open an editor, and now say so like every other tappable list row.
118. Recurring payments (active and paused) are grouped on cards too.
119. The add/edit operation sheet pins "Ajouter la dépense" under the scrolling fields, right above the keyboard: after typing the amount the thumb is already on it (it used to be hidden below Nom and Note).
120. A debt repayment is filed under "Remboursement" (found by name, falling back to "Sans catégorie"), so it reads right in Opérations and Bilan.
121. Home's "Aujourd'hui" entries and "Comprendre et décider" links sit on cards, matching every other list in the app.
122. Opérations groups each day's entries on one card; the day header and its net sit just above it.
123. `groupedItem` clips to the card's shape, so the swipe-to-delete red stays inside the rounded corners.
124. A swiped row is painted in the card colour (it used the canvas colour, which would have shown as a grey band on the card), and the red "Supprimer" fills the row edge to edge.
125. When the phone has no screen lock, "Verrouiller l'application" says what to do ("Ajoutez d'abord un code de verrouillage au téléphone") instead of a bare "Code du téléphone requis".
126. …and offers "Ouvrir les réglages du téléphone", lined up under the row's text, so the greyed-out switch is not a dead end.
127. The pay-day question shows the answer made concrete as you type ("Prochaine paie : vendredi 25 décembre"; "5" → "mardi 5 janvier"), clamped to short months.
128. Opening the Wave sheet no longer fires the Android notification prompt before anything is explained; the sheet explains first and offers "Activer les alertes" itself.
129. The budget history sits on one card per budget, with dividers inset to the card's padding (closes the BudgetHistory divider audit item).
130. History periods are named in words: "Décembre (en cours)", "Novembre", "Octobre 2025", "Semaine du 2 décembre", instead of "sept." / "oct." / "nov.".
131. Newest period first: the one that just ended is what people check.
132. A payday cycle (25 Nov → 24 Dec) is named after the month it mostly covers, so the current cycle reads "Décembre", not "Novembre".
133. Recurring payments: frequency is a wrap of chips (six full-width radio rows used to fill the sheet), with a standard field label like Type/Nom/Montant.
134. Frequencies read as people say them and come in the order they're picked: "Chaque mois", "Chaque semaine", "Toutes les 2 semaines", "Tous les 2 mois", "Chaque année", "Chaque jour".
135. "Ajouter le paiement" is pinned under the fields, right above the keyboard, as in the operation sheet.
136. For income, the date field asks "Prochain versement" with "Choisir une date" (it said "Échéance" / "Choisir").
137. The app runs in French whatever the phone's language: the Material date picker said "Select date", "Dec 10, 2026" with S M T W headers on an English phone; it now says "Sélectionner une date", "10 déc. 2026".
138. As a result, calendar weeks start on Monday (L M M J V S D), the French convention.
139. A recurring income no longer says "Échéance : aujourd'hui" in its row: "Le 10 de chaque mois · prochain : aujourd'hui", the same words as expenses.
140. Capacité: the loan ratio bar takes the verdict's colour (green while "Sain"), matching the dot above it.
141. Borrowing estimates are rounded down to the thousand ("118 000", "5 679 000" rather than "118 333", "5 679 984"): no false precision, and never a promise above what is possible.
142. Bilan rounds "Mensualité de crédit possible" the same way as Capacité (shared `floorThousand`): the two screens never disagree by a few francs.
143. Advice percentages use the French decimal comma whatever the phone's language ("92,9 %", not "92.9 %"); whole numbers drop the ",0". The same fix applies to the "Mrd" amounts in the AI context.
144. The advice link says "Voir les opérations", the app's own word, not "Voir transactions".
145. Advice about a debt ("Dette sans plan", "Créance en retard", "Bientôt soldée") opens Dettes with "Voir les dettes", instead of the list of operations.
146. Advice buttons are full phrases: "Voir les budgets", "Voir les paiements récurrents" (were "Voir budgets", "Gérer abonnements").
147. "Dépenses > revenus" is now worded "Plus de dépenses que de revenus": no maths symbol in a title.
148. A debt repayment no longer triggers "Dépense nocturne", "Week-end coûteux" or "Grosse dépense": paying back what you owe is not impulse spending.
149. The Assistant's advice sits on one card with inset dividers, like the summaries around it.
150. A reached goal titles its facts "Détails" with "Date prévue" (it said "Prévisions" / "Échéance" for something already done).
151. The goal amount question recalls the previous answer: "Le prix de « Ordinateur », à peu près".
152. Inside a coloured flow, the inset note ("Environ 100 000 FCFA à mettre de côté par mois") takes the flow's colour (lilac) instead of sage.
153. Goal and debt check pages give the deadline as a date too: "Dans 6 mois, en juin 2027".
154. When money not yet set aside already covers a new goal, its confirmation says so ("Vous avez déjà de quoi : 150 000 FCFA sont mis de côté pour cet objectif.") instead of "Mettez de côté à votre rythme".
155. Entries created by a recurring payment are titled by its name ("Loyer", not "Auto: Loyer"); the note says "Paiement récurrent".
156. A recurring payment without a category is filed by its name ("Loyer" → Logement, "Salaire" → Salaire, Senelec → Eau et électricité) instead of "Sans catégorie".
157. Date-only entries (recurring, imports) never show a fake "00:00": rows give just the category, and the detail says "aujourd'hui" rather than "aujourd'hui à 00:00".
158. A row with neither category nor time drops its empty second line instead of leaving a blank gap.
159. The detail of an entry booked by a recurring payment offers "Voir le paiement récurrent" instead of "Répéter chaque mois", which would have created a second rule.
160. Bug: the income date "Prochain versement" was stored as the rule's end date, so a salary was booked from today and stopped after that date. It now sets where the schedule starts (and its anchor day); editing an income clears the stray end date.
161. A new recurring payment with no category picked is filed by its name when saved ("Internet" → Factures), so its row shows the right tile.
162. Older recurring entries titled "Auto: Salaire" are shown as "Salaire".
163. The search empty state names what its button clears: "Effacer la recherche" (search only), "Voir toutes les opérations" (period only), "Effacer les filtres" (both).
164. In the category sheet, the category's own icon comes first in the grid (with its check), so the current choice is in view without scrolling.
165. The budget scope choices have hints: "Un plafond pour tout ce que vous dépensez" and "Par exemple : Restaurant, Transport, Loisirs".
166. The budget category step lists the categories with spending first, each with "100 000 FCFA dépensés sur 30 jours"; the rest follow alphabetically.
167. "Sans catégorie" is no longer offered as a budget category (it holds unsorted entries, not something to cap).
168. The budget period step puts "Chaque mois" before "Chaque semaine" (was "Hebdomadaire / Mensuel"), using the recurring payments' wording, also on the check page.
169. Each period shows the dates it covers now: "Du 1er au 31 décembre", "Du lundi 7 au dimanche 13 décembre".
170. The recurring list and the debt detail use the same words as the frequency chips: "chaque semaine", "toutes les 2 semaines", not "hebdomadaire", "bi-hebdomadaire".
171. The debt detail drops "Montant initial" (the line under the bar already says "25 000 FCFA sur 75 000 FCFA"); with no plan left to describe, the empty "Détails" heading goes too.
172. The debt payment page offers a "Tout le reste : 50 000 FCFA" chip that fills in what is left in one tap.
173. Adding money to a goal says what is missing ("Il manque 4 652 000 FCFA pour l'atteindre") and offers a "Ce qui manque : …" chip; withdrawing offers "Tout : …".
174. A goal with no deadline no longer says "Vous êtes dans les temps" (on time for what?). It gives the pace instead: "Au rythme actuel, avec 1 548 000 FCFA qui restent chaque mois, vous y serez en avril 2027."
175. A partly covered new goal says so in its confirmation: "348 000 FCFA sont déjà mis de côté pour cet objectif. Finora suit le reste…"
176. The goal add and withdraw pages name the goal in the eyebrow ("Objectif · Maison"), as the debt pages do.
177. When "Disponible aujourd'hui" is zero because today's spending used up the daily share, Home says so ("Vous avez dépensé 147 500 FCFA aujourd'hui, plus que la part du jour. Le montant repart demain.") instead of blaming upcoming bills; the bills message stays for when they are the cause.
178. The goals list shows goals still in progress first and reached ones after.
179. The forecast chart keeps an honest scale: the visible span is at least a fifth of the balance, so a 0.3 % dip draws as a near-flat line, not a cliff.
180. The Bilan's loans card lists only the sides that exist ("Je dois 50 000 FCFA"), not "On me doit 0 FCFA".
181. Salary rules already saved with the next pay date as their end date are repaired once: the end date is cleared, and a pay date still ahead becomes the next occurrence. The year forecast went from 44 709 to 5 444 709 FCFA (3 tests).
182. The Assistant calls today's figure "Disponible aujourd'hui" like Home (it said "Disponible par jour" for the same number).
183. Each piece of advice carries a status label before it is read: "Bonne nouvelle" (green), "À surveiller" (neutral) or "Urgent" (red), using the app's existing tag.
184. Good news is dismissed with "Masquer" rather than "Ignorer".
185. Rules saved without a category in older versions are filed once by their name (Salaire, Loyer), so every row in the recurring list shows its own tile.
186. "Ce que je peux financer" lists only the loan sides that exist, and drops the section when there are none.
187. A debt repayment's detail links to its debt ("Voir la dette", lilac handshake).
188. A repayment no longer offers "Répéter chaque mois", which would have created a payment the debt never counts (its repayment plan is set on the debt).
189. A repayment's detail says "Remboursement" (or "Remboursement reçu" for money paid back to you) instead of "Dépense"/"Revenu".
190. Notes the app wrote itself ("Remboursement · Moussa", "Paiement récurrent", "Auto: Salaire") are not repeated as a Note row under a header that already says it.
191. The detail screen uses the same title function as the lists, so a legacy recurring entry reads "Salaire" there too.
192. A budget row says how long the rest has to last: "Reste 48 000 FCFA pour 15 jours" ("pour aujourd'hui" on the last day).
193. Bug: the Budgets "Dépensé" total summed every budget, so a category budget next to "Toutes les dépenses" was counted twice. With a global budget its figure is now the total.
194. The Plans Budgets tile shows what is left ("Reste 48 000 FCFA") when one budget sums things up, instead of "1 en cours".
195. Plans counts never split a number from its word: "1 en cours ·" then "3 atteints", not "3" alone at the end of a line.
196. The Plans Dettes row gives the amounts ("Vous devez 50 000 FCFA · on vous doit …") instead of "1 en cours"; the count comes back when amounts are hidden.
197. The Plans recurring row says what comes next ("Prochain : Salaire, le 10 janvier", "aujourd'hui", "demain") instead of "3 actifs".
198. Home's "Bilan du mois" link gives a first answer: "Il vous reste 1 548 000 FCFA ce mois-ci" (or "Vous avez dépensé … de plus que gagné"); hidden with the amounts.
199. Home's "Assistant" link shows the health score: "Santé financière : 89 sur 100 · bonne".
200. Home's "Ce que je peux financer" link has the same supporting line as in Plans ("Crédit max, simulations"), so the three links line up.
