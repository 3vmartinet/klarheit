# Implementation Plan: Pre-Opened Liquid Glass Safe

**Branch**: `010-safe-liquid-glass` | **Date**: 2026-12-19 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/010-safe-liquid-glass/spec.md`

## Summary

1. **Pre-open Safe state** (US1, P1). `HomeUiState` gains `safeRevealed`; the visible surface is
   `Closed` / `Locked` / `Revealed` (derived). A triple tap sets `safeOpen=true`,
   `safeRevealed=false`, `safeUnlocking=true` in one publish, so the Safe panel is composed
   before the platform prompt returns. `Granted`/`NoLock` flips `safeRevealed=true` and keeps the
   same panel; `Denied` closes it. `ON_STOP` and close requests are ignored while locked so the
   credential screen stopping the launcher (008 R2) cannot close the pre-opened surface
   ([R1](./research.md#r1-pre-open-state-machine), [R2](./research.md#r2-leaving-the-home-screen-while-the-prompt-is-showing)).
2. **Locked body** (US1, P1). While locked, the panel shows a single centered frosted lock glyph
   with no text and no skeleton grid; it never reads `layout.safe`/`apps`, never composes
   `FolderGrid` and never triggers `IconLoader`. The real content is only composed on reveal
   ([R3](./research.md#r3-what-the-locked-panel-shows)).
3. **Liquid Glass panel** (US2, P2). A new `LiquidGlass` drawing helper renders a translucent glass
   card: cached CPU-frosted crop of the current wallpaper (works on API 29+), a light or dark
   palette that follows the app's theme (read from `MaterialTheme.colorScheme`, like the labels) (smoked glass with light text in dark mode, frosted glass
   with dark text in light mode), a refraction rim with bright top-left/bottom-right highlights
   (screen fixed, same light direction as icon chrome), an inner lens ring, deterministic brushed
   hairlines and an outside-only drop shadow. A system theme switch redraws the palette without
   closing the Safe
   ([R4](./research.md#r4-frosted-blurred-backdrop-on-api-29), [R5](./research.md#r5-liquid-glass-surface-refraction-and-brushed-texture)).
   The wallpaper decode is hoisted out of `HomeBackgroundLayer` so the background and the glass
   crop share one decoded image.
4. **Title above the panel** (US2, P2). `SafeOverlay` places a centered "Safe" title in the active
   theme's text color with a contrasting shadow above the glass card (12 dp gap), over a
   theme-matched scrim (black veil in dark mode, light veil in light mode), visible in both
   locked and revealed states ([R6](./research.md#r6-title-above-the-panel)).
5. **Dedicated Safe overlay** (US3, P3). A new `SafeOverlay` replaces the Safe mode of
   `FolderOverlay`; the pager/dots/empty block is extracted into a shared `FolderPager` used by
   both overlays ([R7](./research.md#r7-overlay-structure-and-shared-folder-paging)). All 008 Safe
   lifecycle rules (launch closes, Reset/Undo, menu) are preserved
   ([R8](./research.md#r8-testing-strategy)).
6. **No persistence or dependency change**. Saved layout schema stays v3; no new permissions or
   libraries.

## Technical Context

**Language/Version**: Kotlin 2.5.0 (JVM 17 target; Robolectric SDK 36 needs JDK 21)

**Primary Dependencies**:
- Jetpack Compose (BOM `2026.12.00`), Material 3, `androidx.graphics.shapes`.
- Platform `android.hardware.biometrics.BiometricPrompt`, `KeyguardManager` (unchanged).
- No new library. Blur is a small pure-Kotlin box-blur kernel over a downscaled bitmap crop.

**Storage**: None. `HomeUiState` gains `safeRevealed`; `HomeViewModel` keeps
`safeOpen`/`safeRevealed`/`safeUnlocking` in memory (same lifetime as the existing Safe flags;
ViewModel survives configuration changes). Layout snapshot v3 unchanged.

**Testing**:
- JUnit 4.13.2, Truth 1.4.5, Robolectric 4.18.1, Roborazzi, AndroidX Compose UI Test.
- New JVM `GlassBlurTest`; updated `HomeViewModelSafeTest`; new Robolectric/Roborazzi
  `SafeOverlayScreenshotTest` (light and dark palettes); updated connected `SafeFlowTest` with a
  gated fake authenticator.
- Emulator (`emulator-5554`, `Medium_Phone_API_37.0`) check with a real PIN and screen recording.

**Target Platform**: Android (`minSdk 29`, `targetSdk 36`, `compileSdk 37.1`).

**Project Type**: single-module Android app (`:app`), Jetpack Compose only.

**Performance Goals**:
- `safe_panel` is composed while the authenticator is still suspended (no wait for auth to show
  the panel).
- Blur crop/box-blur runs off the main thread; ≤ 160 px long edge, cached by `GlassBackdropKey` (background, image identity, window
  size, panel bounds).
- Reveal in place ≤ 150 ms (instant under reduced motion); 60 fps while scrolling the Safe.

**Constraints**:
- Real-time window blur (`RenderEffect`/`Modifier.blur`) is API 31+ only; minSdk is 29, so the
  frosted backdrop is a cached CPU blur of the static wallpaper ([R4](./research.md#r4-frosted-blurred-backdrop-on-api-29)).
- No Safe app data may be composed, loaded or exposed while locked.
- The panel is drawn with ordinary Compose draw calls; no AGSL shader (API 33+) and no new
  dependency.
- Wallpaper is static, so a still blurred crop is visually equivalent to live blur.

**Scale/Scope**: one Safe surface, typically a handful of apps (≤ 150 apps total), up to many
9-app pages; one glass draw path with a single cached backdrop bitmap.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is still the unfilled template and sets no gates. The owner's
standing rules act as gates, as in 008:

| Gate | How this plan meets it |
|------|------------------------|
| Tests have hard timeouts, progress markers and a watchdog | JVM/connected runs capped and monitored (`SAFEFLOW step=` markers, `timeout`, logcat watch). New blur and view-model tests are fast JVM/Robolectric checks. |
| Verify with automation, not manual taps | View-model tests pin the state machine; Robolectric tests pin locked content absence and panel visibility before auth result; connected `SafeFlowTest` uses a gated fake authenticator; emulator check uses `locksettings` + `adb input`. |
| Device testing on the emulator | All connected/adb checks target `emulator-5554`. The Pixel is untouched until the final release install. |
| No regression of 008 Safe lifecycle | `ON_STOP` while locked stays locked ([R2](./research.md#r2-leaving-the-home-screen-while-the-prompt-is-showing)); existing `HomeViewModelSafeTest` rows are updated and the full `SafeFlowTest` flow stays green. |
| Privacy first | Locked body never touches Safe data or `IconLoader`; title + glass only ([R3](./research.md#r3-what-the-locked-panel-shows)). |

Post-design re-check: pass. No violations; Complexity Tracking stays empty.

## Project Structure

### Documentation (this feature)

```text
specs/010-safe-liquid-glass/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/
│   └── safe-liquid-glass-contract.md
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
app/src/main/kotlin/dev/klarheit/launcher/
├── ui/home/
│   ├── HomeUiState.kt              # + safeRevealed, derived safeLocked
│   ├── HomeViewModel.kt            # pre-open transitions; ignore close/ON_STOP while locked
│   ├── HomeScreen.kt               # SafeOverlay host; hoist decoded wallpaper; menuInSafe wiring
│   ├── HomeSurface.kt              # unchanged tap guard (safeOpen covers Locked); accepts wallpaper
│   └── HomeBackgroundLayer.kt      # extract rememberWallpaper(background, w, h)
├── ui/safe/
│   ├── SafeOverlay.kt              # NEW: scrim, title above panel, Locked vs Revealed body
│   ├── SafeLockedBody.kt           # NEW: single centered frosted lock glyph, no text, no app data
│   └── GlassBackdrop.kt            # NEW: wallpaper crop → downscale → box blur; cache + ImageBitmap
├── ui/components/
│   └── LiquidGlass.kt              # NEW: GlassSpec palettes + modifier drawing shadow, tint, rim, texture
├── ui/folder/
│   ├── FolderOverlay.kt            # drop Safe mode; use shared FolderPager; keep safeFolder()
│   └── FolderPager.kt              # NEW: extracted pager + dots + empty message
├── ui/theme/Color.kt / Theme.kt    # no API change; reuse LabelOnDark/LabelOnLight for glass text
└── ui/components/IosGridMetrics.kt # no change (Safe reuses folder cell geometry)

app/src/test/kotlin/dev/klarheit/launcher/
├── ui/safe/
│   ├── GlassBlurTest.kt            # NEW: crop/blur math on IntArray
│   └── SafeOverlayScreenshotTest.kt# NEW: locked/revealed goldens + semantics/bounds checks
└── ui/home/
    └── HomeViewModelSafeTest.kt    # updated pre-open assertions and new transition rows

app/src/androidTest/kotlin/dev/klarheit/launcher/
└── SafeFlowTest.kt                 # gated fake auth; panel-before-result assertions; rest unchanged
```

**Structure Decision**: keep the single `:app` module. A new `ui/safe` package holds the Safe's
unique surface and glass code; `ui/components/LiquidGlass.kt` is reusable drawing infrastructure
like `IconChrome.kt`. The blur kernel and crop math are pure Kotlin (with a thin Android bitmap
adapter) so they are testable on the JVM. `FolderOverlay` loses its Safe branches and shares
`FolderPager` with `SafeOverlay`, avoiding a second copy of grid paging.

## Phase 0: Research (resolved)

See [research.md](./research.md) for the full decision records:

- R1 pre-open state machine (`safeOpen`, `safeRevealed`, `safeUnlocking`)
- R2 `ON_STOP`/close during unlocking vs revealed
- R3 locked placeholder with no Safe data
- R4 CPU-frosted backdrop for API 29+ and shared wallpaper decode
- R5 Liquid Glass refraction rim, lens edge, brushed grain and shadow
- R6 title above the panel
- R7 dedicated `SafeOverlay` + shared `FolderPager`
- R8 test matrix (blur math, view-model, goldens, connected gated auth, emulator)
- R9 contrast/tuning constants

All research decisions are resolved in [research.md](./research.md); no open clarifications remain.

## Phase 1: Design & Contracts

- [data-model.md](./data-model.md): Safe surface states and transitions, locked placeholder,
  glass panel parameters, cache key and test tags.
- [contracts/safe-liquid-glass-contract.md](./contracts/safe-liquid-glass-contract.md): S1–S15
  state, V1–V11 visuals, T1–T5 title/layout, A1–A4 accessibility, P1–P4 performance.
- [quickstart.md](./quickstart.md): JVM/Roborazzi, connected and emulator validation steps.

## Complexity Tracking

No violations.

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| — | — | — |
