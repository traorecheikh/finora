# DESIGN.md — Organic, expressive native mobile design

> **Status:** normative design contract for designers, developers and coding agents.
> **Platform:** Android, Kotlin, Jetpack Compose. **Scope:** all application screens, components, states and interactions. **Reference direction:** oversized typography, organic colors, generous rounded corners, tactile motion and floating navigation.

## 1. Intent and visual identity

Build a premium, calm, expressive mobile application. It should feel designed specifically for a touch screen, not like a website squeezed into a phone, a stock Material 3 demo, or an administrative dashboard. The visual reference is a warm ivory canvas, deep forest-green hero surface, muted sage and lilac secondary cards, bold editorial typography, and a floating white pill-shaped navigation bar. Use this as a design language, not a literal template for every screen.

Aim for the refinement of modern iOS consumer apps: clear hierarchy, generous breathing room, substantial touch targets, continuous-feeling curves, spring-driven feedback, deliberate transitions and restrained decoration. Do not copy Apple's proprietary assets, typography, status bar, or system chrome. Android behavior must remain native.

### Non-negotiable principles

- **Editorial hierarchy:** one dominant message or action per screen; large titles and meaningful numbers, not a grid of equally important cards.
- **Organic warmth:** tinted neutrals, mineral greens, soft accent colors, almost no pure black or sterile gray in light mode.
- **Substantial shapes:** large radii and generous padding, with circular or capsule controls where appropriate. Do not make every object a pill.
- **Tactility:** every actionable surface responds immediately; motion communicates state, origin and destination.
- **Restraint:** avoid gradients by default, excessive shadows, ubiquitous borders, decorative glass, neon, visual noise and gratuitous animation.
- **Native usability:** accessibility, system navigation, keyboard behavior and performance are requirements, not optional polish.

## 2. Implementation contract

Use Kotlin and Jetpack Compose Foundation, UI, Animation and Navigation. Prefer a project-owned theme and component API. Compose Unstyled is an optional behavioral foundation; Cupertino-inspired components, Haze or glass libraries are optional visual tools, never mandatory dependencies. Validate current versions, licenses, device support and compatibility before adopting any external library. Do not migrate an existing architecture merely to use these libraries.

Material libraries may be used internally for mature behavior when needed, but never expose default Material styling. Do not blindly replace a tested accessible control with an inaccessible custom drawing. Wrap third-party primitives behind the app's own design system. Use `CompositionLocal` for immutable semantic tokens, and expose public composables through a coherent design-system package. Never scatter raw colors, corner radii, typography or animation durations across feature screens.

Suggested packages:

```text
ui/designsystem/
  theme/          # colors, typography, spacing, shapes, elevation, motion
  primitives/     # surface, text, pressable, icon, focus, feedback
  components/     # buttons, cards, inputs, sheets, nav, lists, states
  patterns/       # screen scaffold, hero, section, search, detail, forms
  preview/        # light/dark, font scales, widths, state gallery
```

Prefer unidirectional data flow, state hoisting, stable keys in lazy lists, previewable stateless components and screen-level state holders. Components accept `Modifier`, semantic variants and content slots; do not expose arbitrary styling parameters that undermine consistency.

## 3. Color system

These are chosen starter tokens derived from the reference, not a requirement that every product use green. If the product has a brand palette, map it into these semantic roles and preserve the tonal relationships. Do not invent new colors per screen. Dark mode is intentionally authored rather than mechanically inverted.

| Semantic role | Light | Dark |
|---|---|---|
| Canvas | `#F3F1EB` | `#171C19` |
| Surface | `#FFFEFA` | `#232A25` |
| Surface subdued | `#EAE8E0` | `#2C342E` |
| Surface raised / navigation | `#FFFFFF` | `#303A32` |
| Text primary | `#232A23` | `#F2F2E9` |
| Text secondary | `#535E53` | `#C1CCBF` |
| Text tertiary | `#626B60` | `#A4B0A2` |
| Outline subtle | `#DEDFD5` | `#424D43` |
| Interactive outline | `#777F72` | `#859281` |
| Primary / hero | `#253B30` | `#C9DCA7` |
| On primary | `#FFFFFF` | `#203326` |
| Hero muted content | `#D0DDCE` | `#384E35` |
| Sage surface | `#E1E7CE` | `#34432D` |
| On sage | `#303F25` | `#DCEBC9` |
| Lilac surface | `#E8DBEF` | `#42374C` |
| On lilac | `#503B5C` | `#EEDDF7` |
| Sand surface | `#EFE1CC` | `#443A2D` |
| On sand | `#624926` | `#F4DFC0` |
| Success | `#306445` | `#9BD5A8` |
| Warning | `#805514` | `#F0C477` |
| Error | `#A33238` | `#FFB4AB` |
| Focus | `#426C46` | `#C9DCA7` |

Use primary text for all important data. Accent cards communicate hierarchy or category, not mandatory semantic status. Never communicate status by color alone; pair with text or icon. Target WCAG AA contrast (4.5:1 normal text, 3:1 large text and meaningful non-text controls); verify actual pairings including alpha, images, disabled treatments and dark mode. These token suggestions are not a substitute for contrast testing. Avoid pure white backgrounds except elevated surfaces. Keep primary actions consistently recognizable.

## 4. Typography

Use a licensed, bundled contemporary sans serif (e.g. Manrope, Inter, or the project's existing brand font). Prefer one family with variable weights; use system sans fallback and script-appropriate fallback for multilingual content. Do not use SF Pro assets unless licensing permits it. Text sizes are `sp`; respect system font scaling. Numbers that update or align in tables use tabular numerals where supported.

| Role | Size / line height (sp) | Weight | Tracking (sp) |
|---|---:|---:|---:|
| Display / hero number | 48 / 54 | 650–750 | -1.5 |
| Screen title | 36 / 42 | 700 | -1.0 |
| Large section title | 26 / 32 | 650–700 | -0.5 |
| Card title | 20 / 26 | 600–700 | -0.2 |
| Body large | 17 / 25 | 400–500 | 0 |
| Body | 15 / 22 | 400–500 | 0 |
| Button | 16 / 22 | 600 | 0 |
| Label / metadata | 13 / 18 | 500 | 0 |
| Caption | 12 / 17 | 400–500 | 0.1 |

Use sentence case, short human wording and clear labels. Avoid all-caps labels, tiny gray text, overly tight tracking at small sizes and fixed-height containers that clip enlarged text. Allow titles to wrap. Do not reduce text size just to fit long translations. For large font settings, stack layouts and let content scroll.

## 5. Spatial system and shapes

All dimensions below are dp unless specified. Use a 4 dp rhythm with tokens `4, 8, 12, 16, 20, 24, 28, 32, 40, 48, 64`. Default horizontal screen gutter: 20 (16 on very narrow screens, 24–32 on larger widths). Screen top header spacing: 20–28 after safe inset. Section gaps: 28–36. Card internal padding: 20–24. Between related elements: 8–12. Between sibling cards: 12–16.

| Shape role | Radius |
|---|---:|
| Small tag / thumbnail | 10–14 |
| Input / compact control | 16–20 |
| Standard card | 24 |
| Hero / large card | 30–32 |
| Sheet top corners | 32 |
| Floating bar | 32 or capsule |
| Primary pill / circular control | 50% of height |

Use Compose `RoundedCornerShape` by default; a tested continuous-corner implementation is optional. Clip only where necessary; avoid nested clipping and expensive effects. Match the radius of inner shapes to outer padding. Prefer surface contrast and space over outlines. A subtle 1 dp border can separate similar surfaces; avoid outlining every card. Floating surfaces may use a soft low-opacity shadow (2–8 dp elevation equivalent); do not stack multiple heavy shadows.

## 6. Reference composition

Canonical home screen (illustrative; content must reflect real product data):

```text
System status bar — native Android, edge-to-edge

Wednesday, December 9                  (avatar)
Good morning.

╭──────────────────────────────────────────╮
│ Your activity                            │
│ 84%                           ▂ ▃ ▂ ▅ ▆ │
│ You're doing great this week.            │
╰──────────────────────────────────────────╯
       Deep forest green, one dominant hero

╭──────────────────╮ ╭─────────────────────╮
│ Completed        │ │ In progress         │
│ 24               │ │ 08                  │
╰──────────────────╯ ╰─────────────────────╯
        Sage                Muted lilac

   ╭────────────────────────────────────╮
   │ [ Home ]    Activity  Search  You │
   ╰────────────────────────────────────╯
          Floating surface + active pill

Native system gesture/navigation inset
```

On a compact 360 dp phone: 20 dp gutters; hero full available width, minimum height around 148–180 dp with content-driven sizing; supporting cards share width if content fits, otherwise stack; navigation has 12–24 dp side margin and sits above the system bottom inset. Do not hard-code these coordinates. Never insert fake statistics or charts in production; use this composition only where meaningful. Other screens may use a full-bleed image, an editorial list, a map, or a form instead of a dashboard.

## 7. Component specifications

| Component | Appearance and sizing | Interaction and states |
|---|---|---|
| Primary button | 56–64 min height, capsule, solid primary, 20–24 horizontal padding | Default, pressed, focused, loading, disabled; preserve width and label context during loading |
| Secondary button | 52–56 min height, tinted surface or clear border, rounded | Same states; never compete visually with primary |
| Text button | Quiet text, optional icon, 48 min touch target | Press/focus feedback; meaningful accessible label |
| Icon button | 48–56 circular target, 20–24 icon | Selected, pressed, disabled, focus; content description unless redundant |
| Hero card | 30–32 radius, 24 padding, strong surface, one main metric or message | Static by default; press only when actionable |
| Supporting card | 24 radius, tinted surface, 16–20 padding | Optional whole-card action; avoid nested competing tap targets |
| List row | 56–76 min height, leading icon/avatar optional, title and optional supporting text | Clear destination or toggle; grouped rows may have subtle separators |
| Text field | 56–64 min height, 18 radius, visible persistent label, subdued fill or outline | Empty, filled, focused, error, disabled, read-only; inline error and correct IME action |
| Search field | 52–56 min height, capsule, leading search icon, clear action | Loading, no results, recent searches only if useful; keyboard-aware |
| Segmented control | 44–52 min visual height, rounded track, animated selected capsule | 48 min touch targets; selected semantics, stable labels |
| Chip / filter | 32–40 visual height, rounded, modest padding | 48 min target, selected state indicated by text/icon as well as color |
| Switch | Rounded track and thumb; distinct on/off states | Drag/tap if supported; accessible toggle role and state; subtle haptic on intentional change |
| Checkbox / radio | 20–24 visual size, 48 min target | Checked, unchecked, indeterminate where relevant, focus, error and disabled |
| Avatar | 40–56 diameter, larger on profile screens | Initials or meaningful image fallback; decorative semantics when name is adjacent |
| Progress | Rounded bar or ring with clear labels | Determinate when progress is known, indeterminate otherwise; avoid fake percentages |
| Snackbar / toast | Floating rounded surface above nav, concise message, optional action | Announce meaningful changes; timeouts respect accessibility; persistent errors need persistent UI |
| Sheet | 32 top radius, 4×32 handle if draggable, 20–24 gutters | Drag, back, outside dismiss where safe; explicit close; focus and keyboard handling |
| Dialog | 28–32 radius, compact width, clear title and actions | Modal semantics, focus restoration, back behavior; reserve for decisions or confirmation |

All components support appropriate content scale, RTL, dark theme, loading/empty/error states and accessibility. Touch targets may extend beyond the visual shape but must not overlap. A noninteractive surface never animates as if clickable. Destructive operations use explicit wording, error semantic color and confirmation when consequences warrant it.

## 8. Navigation and screen patterns

Use a floating navigation pill for 3–5 primary destinations, not for every screen. Height roughly 64–72, with 6–8 internal padding, active capsule, stable 48+ targets and icons with visible labels for clarity. On narrow devices use compact labels or adaptive layout rather than clipping. Selected item may expand only if other destinations remain stable and usable. Preserve tab scroll positions and back stacks. Never imitate an iOS home indicator or status bar. Respect Android back, predictive back when supported, and gesture or three-button navigation insets.

- **Home:** contextual eyebrow, large title, one dominant action/hero, meaningful supporting sections. Avoid unnecessary cards.
- **List/feed:** clear title, optional search and filters, generous rows, sticky headers only when helpful. Use whitespace over card-per-row decoration.
- **Detail:** clear back action, title, meaningful hero or media, grouped information, bottom action only when useful.
- **Forms:** persistent labels, logical groups, inline validation, one primary submit action; scroll to errors; handle autofill, IME and keyboard.
- **Onboarding:** concise value proposition, one task per step, obvious skip/back where appropriate, progress only if meaningful.
- **Settings/profile:** grouped sections, explanatory text, calm surfaces; familiar Android behavior beneath custom styling.
- **Authentication:** accessible inputs, password visibility, clear validation, explicit recovery and passkey/autofill support where available.
- **Full-screen flows:** hide floating nav during focused tasks, media, authentication or keyboard-heavy steps when it would obstruct content.

Use a shared scaffold for safe areas, top bar, scroll behavior and bottom overlays. On edge-to-edge screens apply `WindowInsets` deliberately and avoid double padding; content must be scrollable above floating navigation and the IME. Larger widths: constrain reading lines and use adaptive columns or navigation rail when appropriate instead of stretching phone cards. Support landscape, split-screen and foldables where feasible.

## 9. Motion and tactile feedback

Motion is part of the interaction design, not decoration. Prefer Compose Animation, `Animatable`, `animate*AsState`, `AnimatedVisibility`, `AnimatedContent` and supported shared transitions. Animate scale, alpha and translation via graphics layers where possible; animate layout only when it communicates structure. Do not block interaction until a transition finishes.

| Event | Target behavior |
|---|---|
| Press down | scale 0.98 (large surfaces), 0.96–0.98 (small controls), 80–120 ms, subtle tonal response |
| Release | spring, damping ratio ~0.80, stiffness ~450; no exaggerated bounce |
| Toggle / selection | 180–260 ms or spring; selected capsule/thumb moves with continuity |
| Expand / collapse | 240–360 ms, coordinated size and alpha; preserve content focus |
| Screen navigation | 220–320 ms; subtle directional translation and fade, compatible with back gesture |
| Sheet open / close | spring (~0.85 damping, ~350 stiffness); drag follows finger, settles naturally |
| Success | brief 200–400 ms icon/state transition; optional haptic, no mandatory confetti |
| Loading | gentle skeleton or progress indicator; no endless decorative motion |

These values are starting tokens, not performance guarantees; spring settling time varies. One primary movement per interaction. Avoid overshoot on text, financial amounts or critical confirmation. No large parallax, infinite background animation, or animation on every scroll item. Respect system animation settings and provide a reduced-motion path: eliminate scale/parallax and nonessential movement, use immediate state changes or minimal fades. Provide haptics through Compose/platform APIs for meaningful selection, commitment or error where appropriate, respecting user settings and hardware capability. Do not vibrate on every tap or play sounds by default.

## 10. Iconography, imagery and effects

Choose a consistent rounded outline icon family (e.g. Lucide where licensed and compatible). Default 24 dp, compact 20, hero 32–40; consistent optical weight and alignment. Use filled icons sparingly to indicate selection. Icons complement labels rather than substitute for ambiguous actions. Use real, product-relevant photography or illustrations; consistent crops and color treatment, no generic stock images solely to fill space. Prefer content-based placeholders to decorative gradients.

Glass is optional: default floating bar is opaque or near-opaque with a subtle shadow. If blur is used, limit it to transient navigation or overlays, preserve contrast on all backgrounds, and supply a solid-color fallback. No full-screen blur, constant refraction or expensive layered effects on low-end devices. Never require glass for a control to remain understandable.

## 11. Content states and resilience

- **Initial loading:** layout-matched skeletons or calm progress indicator; keep navigation accessible. Do not display invented data.
- **Refresh:** keep existing content visible, show a small indicator; avoid resetting scroll or flashing the whole screen.
- **Empty:** explain why content is absent, give a relevant next action, optional restrained illustration.
- **Error:** human-readable message, recovery action, preserve user input. No raw stack traces.
- **Offline:** show cached content if available, explain freshness and connectivity, retry safely. Do not claim a transaction succeeded before confirmation.
- **Partial failure:** keep successful sections usable; localize error to affected section.
- **Disabled:** explain unmet prerequisites where needed; distinct from loading.
- **Success:** acknowledge the result in context; avoid unnecessary blocking modals.
- **Permissions:** explain why at the point of need; gracefully handle denial and provide a route to settings when appropriate.

## 12. Accessibility and localization

Minimum 48×48 dp actionable target; 56+ for primary actions. Use semantic roles, state descriptions, meaningful content descriptions, headings, focus order, and traversal grouping where needed. Do not announce decorative icons or duplicate row text. Test TalkBack, keyboard/D-pad/Switch Access where relevant, high font scales (including 200%), display size, light/dark contrast, reduced motion, and system navigation modes. Maintain readable contrast even when blur or images are present. Charts need a textual summary and accessible values; do not rely on color or movement alone. Ensure focus remains visible and returns to the triggering control after dismissal. Use localized strings, plural rules, date/number formats, start/end alignment, and RTL-aware navigation icons; do not concatenate translated sentences. Avoid truncating critical text.

## 13. Performance and engineering quality

Target smooth 60 fps on representative mid-range Android devices, and support higher refresh rates when available; measure rather than promise. Use lazy layouts, stable item keys, appropriately sized images, cancellation of offscreen work, and lifecycle-aware state collection. Avoid allocating objects or decoding images per animation frame. Avoid excessive recomposition, overdraw, nested blur, large shadow layers and continuously running animations. Profile release builds with Macrobenchmark or platform tooling; evaluate startup, scrolling, transition jank, memory and battery. Use baseline profiles where appropriate. Ensure graceful fallbacks for unsupported effects and older supported Android versions.

## 14. Explicit anti-patterns

Do not generate default Material top app bars, purple dynamic-color themes, FABs, default Material bottom navigation, stock ripples or default Material cards as visible UI unless explicitly approved for a specific use. Do not reproduce web shadcn tables, dense dashboard grids, tiny buttons, thin rectangular cards, ubiquitous outline boxes, or desktop sidebars on phone screens. Do not add a gradient, glass effect, emoji, illustration, or chart merely to make a screen appear designed. Do not make all screens identical, use all accent colors at once, place a hero card on every screen, or put multiple primary buttons side by side. Do not sacrifice readability for style. Do not fake data, functionality, network success or disabled controls. Do not alter product flows or backend behavior merely to match the reference composition.

## 15. Agent workflow and definition of done

When implementing or modifying UI, read this file and inspect the existing app architecture and tokens first. Identify the screen's primary user goal; choose a matching pattern. Reuse existing design-system components, extending them centrally if necessary. Preserve functionality, navigation, state, business rules and localization unless the task explicitly changes them. Implement loading, error and empty states alongside the happy path. Render previews or screenshots if tooling permits and compare the hierarchy, proportions and contrast with this contract. Run the project's build and relevant tests; report anything that could not be verified. Do not claim a screenshot was reviewed or a build passed unless it actually was.

Acceptance checklist for every changed screen:

- [ ] The screen has a single obvious visual priority, editorial typography and adequate whitespace.
- [ ] Color, typography, spacing, shapes and motion come from semantic tokens.
- [ ] The design feels organic, premium and touch-first, not stock Material or generic web UI.
- [ ] Navigation, scrolling, insets, back and keyboard interactions behave correctly.
- [ ] All relevant states and actions are real, understandable and recoverable.
- [ ] Light/dark, narrow/wide widths, long translations and large text do not break the layout.
- [ ] Touch targets, contrast, semantics, focus and reduced-motion behavior are verified.
- [ ] Animations are purposeful and performant, with no unnecessary effects.
- [ ] No hard-coded mock data, duplicated design primitives or unapproved dependency changes.
- [ ] Build/tests and visual verification are reported accurately, including limitations.

**Decision rule:** when an unspecified detail arises, choose the simplest accessible implementation that preserves the reference's warm canvas, bold hierarchy, generous curves, tactile motion and calm visual rhythm. Document meaningful deviations instead of silently inventing a competing design system.
