# Research: Pre-Opened Liquid Glass Safe (010)

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-12-19

All unknowns from the Technical Context are resolved below. Each decision records the
alternatives that were rejected.

## R1. Pre-open state machine

**Decision**: Keep `safeOpen` and `safeUnlocking` in `HomeUiState` and add `safeRevealed`.
The visible surface is derived: `Closed` when `!safeOpen`, `Locked` when `safeOpen && !safeRevealed`,
`Revealed` when `safeOpen && safeRevealed`.

| Trigger | `safeOpen` | `safeRevealed` | `safeUnlocking` |
|---------|-----------|----------------|-----------------|
| Triple tap (`onSafeRequested`) | `true` | `false` | `true` |
| `Granted` / `NoLock` | stays `true` | `true` | `false` |
| `Denied` | `false` | `false` | `false` |
| Close (revealed only) | `false` | `false` | — |
| Launch from Safe / Reset while revealed | `false` | `false` | — |
| Reset while locked (amended 2026-12-19) | stays `true` | stays `false` | stays `true` |

`SafeUnlockDriver` keeps watching `safeUnlocking` exactly as in 008. The panel is composed as soon
as `publish()` runs for the triple tap, so it is already on screen while the platform prompt is
starting.

**Rationale**: One publish drives both the prompt and the panel. `safeRevealed` is the only new
field, and existing callers/tests that inspect `safeOpen` keep a meaningful value (the panel is
visible).

**Amended 2026-12-19**: Reset no longer closes a locked Safe. `onReset()` while `Locked` applies the
reset and leaves the Safe flags alone, so the running prompt's result resolves the request; clearing
`safeUnlocking` there would leave that prompt running and let it answer the next triple tap.

**Alternatives considered**:
- Replace the booleans with a sealed `SafeSurface` state. Cleaner in isolation, but it rewrites the
  driver, `HomeSurface` tap guard and every 008 test for no behavioural gain. The derived state
  helper gives the same readability.
- Keep `safeOpen` false during unlocking and add a separate `safePreview` flag. Two visibility flags
  can disagree; rejected.

## R2. Leaving the home screen while the prompt is showing

**Decision**: `onHomeHidden()` (activity `ON_STOP`) does nothing while `safeUnlocking` is true;
once revealed, it closes the Safe. `onCloseSafe()` also ignores calls while unlocking, so only the
authenticator result can resolve a locked surface.

**Rationale**: On API 29 the device-credential screen is a separate activity and stops the
launcher (008 research R2). Now that the panel is pre-opened during unlocking, a naive `ON_STOP`
would close it before the result and the reveal would either flicker or be lost. The prompt
callback always resolves to `Granted`, `NoLock` or `Denied`, so the locked state cannot outlive the
prompt except for a process death.

**Alternatives considered**:
- Close on `ON_STOP` and re-open on `Granted`. That reintroduces the entrance delay and flashes the
  home screen behind the credential UI; rejected.
- Keep a pending-reveal flag across `ON_STOP`. More state for the same result as ignoring the stop
  during an unlock; rejected.

## R3. What the locked panel shows

**Decision**: The locked body is a single centered frosted lock glyph with no text, no skeleton
grid and no other chrome. It never reads `state.layout.safe`, `state.apps` or `FolderGrid`, never
touches `IconLoader`, and has no icon tags, labels, counts or badges. The glass panel keeps a
fixed folder-like size so the reveal does not resize it. Semantics announce "Safe, locked". The
real grid is only composed when `safeRevealed` is true.

**Rationale**: The clarification asked for the minimal non-identifying placeholder. A single
centered glyph reveals nothing, adds no text or false content, and is testable by asserting the
absence of icon/label nodes. Blurring the real icons is not privacy-grade (a blurred icon is still
recognizable by shape/colour) and would load icon bitmaps before the device is unlocked.

**Alternatives considered**:
- 3 × 3 frosted skeleton plus "Unlock to view": rejected by clarification as too much surface for a
  placeholder.
- Blur real icons under the lock. Leaks content and depends on icon load timing; rejected.
- Empty box until unlocked. Layout would jump on reveal and the pre-opened panel would look broken;
  rejected.
- Show the app count. Still leaks information; rejected.

## R4. Frosted blurred backdrop on API 29+

**Decision**: A cached CPU-frosted crop of the current home background.

1. Hoist wallpaper decoding: extract `rememberWallpaper(background, targetW, targetH)` from
   `HomeBackgroundLayer` and call it once in `HomeScreen`; pass the `HoistedWallpaper` pair (amended
   2026-12-19, see below) to `HomeSurface`/`HomeBackgroundLayer` and `SafeOverlay`. This avoids decoding the wallpaper twice
   and guarantees the panel and background use the same image. The effective background is
   `ChromeTuning.backgroundOverride ?: state.background`.
2. When the glass panel's bounds (window pixels) or the background change, off-main (`Dispatchers.IO`)
   crop the wallpaper region behind the panel (accounting for `ContentScale.Crop`),
   downscale it to at most ~160 px on the long edge, and run a three-pass box blur
   (separable sliding window, O(pixels) per pass) with a radius of ~6–10 px on the small image.
   Store the result in a small LRU/remember keyed by `(background, wallpaper bitmap identity,
   windowSize, panelBounds)` (amended 2026-12-19, see below).
3. Draw the result stretched to the panel with bilinear filtering. Until it is ready (one frame or
   two on first open), draw the translucent tint alone so the glass never flashes opaque.
4. `BLACK` background skips decoding/blur and draws the active theme's soft tint gradient instead.

**Amended 2026-12-19**: `rememberWallpaper` returns a `HoistedWallpaper(background, image)` pair, and the
backdrop cache key includes the bitmap identity. `produceState` keeps the old bitmap (or null) until a new
decode finishes, so keying on the background alone could blur the old image under the new key and never
recompute. `HomeSurface` takes the pair as one optional parameter: absent means "decode yourself" (old
callers), present with a null image means `BLACK` or decoding, which never starts a second decode.

The blur helper is pure Kotlin over an `IntArray` (plus a small Android crop/decode adapter), so
the math is unit-testable on the JVM. A 160 × 200 crop is ~32k pixels; three separable passes are
well under 5 ms on the IO thread.

**Rationale**: The home background is static (no live camera, no scrolling content), so a still
blurred crop is visually identical to a real-time blur for this surface. It works on API 29 and
30, where `RenderEffect`/`Modifier.blur` is unavailable, and behaves identically in Robolectric
screenshots across SDK levels.

**Alternatives considered**:
- `Modifier.blur` / `RenderEffect`: API 31+ only; would leave API 29–30 without blur, and behaves
  differently in Robolectric. Rejected as the primary path.
- `RenderScript` blur: deprecated and removed from modern toolchains; rejected.
- Third-party blur library: adds a dependency and bitmap-pipeline risk for one panel; rejected.
- Full-resolution blur per frame: too expensive and unnecessary for a static image; rejected.

## R5. Liquid Glass surface: refraction and brushed texture

**Decision**: One new `LiquidGlass.kt` drawing helper (modifier + `GlassSpec` constants), used by
the Safe panel:

- **Shadow**: soft drop shadow outside the rounded panel, using the same `Paint.setShadowLayer` +
  `clipOutPath` approach as `IconChrome.drawShadow`, so it never darkens the glass interior.
- **Clip**: rounded rectangle, 36 dp corner radius (matches the folder panel and the Safe's
  current silhouette).
- **Backdrop tint**: draw the blurred crop, then a theme-specific translucent tint and sheen so
  text stays readable. Dark mode uses a dark smoked tint (`Color.Black` ≈ 0.45, tunable 0.35–0.65)
  with a light top-to-bottom sheen (`Color.White` 0.14 → 0.04) and light text. Light mode uses a
  light frosted tint (`Paper`/white ≈ 0.60, tunable 0.50–0.75) with a soft white sheen and dark
  text. A faint bottom gradient adds depth in both modes.
- **Refraction rim**: a thin inner stroke (≈ 1.5 dp, scaled slightly with panel width) drawn with a
  sweep gradient in screen space: bright highlight α at the top-left (225°) and bottom-right (45°),
  fainter at the top-right and bottom-left, matching the icon rim light direction (never mirrored
  under RTL). The highlight/lowlight colors swap between light and dark palettes (white highlights
  on smoked glass; bright white highlights with darker lowlights on light glass). Inside it, a 1 dp
  inner line and a narrow edge ring where the backdrop is drawn again at 1.02× scale clipped to the
  outer ~8 dp — a cheap optical-edge distortion that reads as light bending at the glass edge.
- **Brushed grain**: deterministic hairline streaks; the rounded rim/inner-edge/ring paths and the
  grain strokes are built once per panel size and palette in `drawWithCache` (≈ 3 dp spacing,
  widths 0.5–1.5 px, white/black α 0.015–0.035, seeded from the size and theme palette) and reused
  each frame. No per-frame random or allocation.
- **Reduced motion**: the glass is static; no shimmer animation exists, so reduced motion needs no
  branch. The reveal may use a ≤ 150 ms alpha crossfade (0 ms under reduced motion).

**Rationale**: Reuses the established Liquid Glass language from 006 (`IconChrome`) and extends it
from icon edges to a large surface. All layers are ordinary Compose draw calls, cheap enough for
60 fps and deterministic for goldens.

**Alternatives considered**:
- AGSL `RuntimeShader` for true refraction: API 33+ only and overkill for a static panel; rejected.
- Blur only, no rim/texture: does not read as glass and loses the requested refraction; rejected.
- Real backdrop capture (drawing the window into an offscreen buffer): complex with Compose and
  unnecessary for a static wallpaper; rejected.

## R6. Title above the panel

**Decision**: `SafeOverlay` lays out a centered `Column`: a `Text("Safe")` in
`MaterialTheme.typography.headlineMedium`, a 12 dp gap, then the glass panel. The title carries
`testTag("safe_title")` and is visible in both `Locked` and `Revealed` states. Its color follows
the active light/dark theme (`LabelOnDark` in dark mode, `LabelOnLight` in light mode) with a
contrasting shadow for separation from the scrim. The Safe no longer pushes its title inside the
glass card; the regular folder overlay keeps its inside title unchanged.

**Amended 2026-12-19**: the title sits on the Safe scrim, so the scrim follows the theme as well: the
a black veil in dark mode (α 0.60–0.75, stronger than the folder's 0.32 on `BLACK` so the title clears
4.5:1 over white home labels), a light `Paper` veil in light mode. The title's contrast is measured
against that scrim over the wallpaper, not against the glass.

**Rationale**: Literally "on top of" the panel, matches the iOS large-title feel, and avoids the
title being clipped by the glass's rounded top edge. Theme-matched text plus a contrasting shadow
stays legible over the scrim in both modes.

**Alternatives considered**:
- Title inside the glass card (current folder behavior): rejected by the request wording and it
  visually fights the refraction rim.
- Title inside a separate glass pill above the panel: heavier and redundant with the glass card;
  rejected.

## R7. Overlay structure and shared folder paging

**Decision**: Add a dedicated `SafeOverlay` instead of overloading `FolderOverlay` with more Safe
branches. Extract the pager + dots + empty-state block from `FolderOverlay` into a shared
`FolderPager` composable that both `FolderOverlay` and `SafeOverlay` use. `FolderOverlay` drops its
`isSafe` branches (no drag, `InSafe` origin, empty text become SafeOverlay's concern);
`safeFolder()` remains the display-only folder builder.

`SafeOverlay` owns:

- the full-screen theme-matched scrim (`safe_panel`); Back closes when revealed and is consumed by a
  no-op handler when locked (amended 2026-12-19);
- the title + glass card layout;
- the `Locked` placeholder (`safe_locked`) vs `Revealed` `FolderPager` (`safe_content`);
- the same `LaunchOrigin.InSafe`, no-drag and long-press menu callbacks as today.

`HomeScreen` swaps its `FolderOverlay(isSafe = true)` block for `SafeOverlay`, passing the same
`menuInSafe` handling.

**Rationale**: The Safe has different chrome, lifecycle and locked content from folders; keeping it
in `FolderOverlay` would grow flags and risk folder regressions. Sharing the pager keeps grid
layout, 9-app pages, dots and the empty message identical. Existing folder tests stay focused on
folders.

**Alternatives considered**:
- Extend `FolderOverlay` with `glass`, `locked`, `titleAbove`. Many flags, drag code still present
  in a non-draggable surface; rejected.
- Duplicate the whole pager in `SafeOverlay`. Works but drifts from folder paging; the small shared
  composable is preferable.

**Amended 2026-12-19 (T026/T027, implementation)**: the shared `FolderPager` now keeps its neighbour page
composed (`beyondViewportPageCount = 1`), as the home pager already does. Without it, the pager disposed the
off-screen page, so every swipe back rebuilt up to 9 icons: 5–6 janky frames per swipe on the emulator, and
9–12% janky paging a two-page Safe on the debug build.
- Folders get the same behaviour. Opening one composes one page ahead: at most 9 more `AppIcon`s, whose
  bitmaps come from the size-bounded `IconCache` (no new memory class).
- Folder behaviour is unchanged: the full JVM suite (317, folder goldens verified) and the connected suite
  (33, including the folder drag-out and paging tests) pass with it.
- The glass and its shadow also draw in their own layer behind the contents, and the grain is one path.

Measured on the emulator with the release build (non-debuggable; `build/010/device-check.md`):
- Safe paging is 2.7–3.8% janky, against 7.2–8.6% for plain home paging.
- The reveal renders about 3 frames per open, 2 of them over 16 ms.
- Removing the grain, the shadow, or the whole glass leaves those frames unchanged (GPU about 17–20 ms,
  about 45 ms total with no glass). Their cost is the overlay's first composition and its icon and text
  uploads, not the glass.
- A janky-frame percentage over a reveal that renders about 3 frames cannot reach 5%; see T026.

## R8. Testing strategy

**Decision**:

| Layer | Test | What it pins |
|-------|------|--------------|
| Blur math (JVM) | `GlassBlurTest` | crop bounds, downscale target, three-pass blur conserves alpha/opaque, uniform image stays uniform, small inputs do not crash |
| View model (JVM) | update `HomeViewModelSafeTest` | triple tap pre-opens (`safeOpen=true`, `safeRevealed=false`, `safeUnlocking=true`); Granted/NoLock reveal in place; Denied closes and clears revealed; second request ignored; close during unlocking ignored; `ON_STOP` while locked keeps the pre-open; `ON_STOP` after reveal closes; launch and Reset while revealed clear both; Reset while locked keeps `Locked` (S15) |
| Compose goldens (Robolectric) | new `SafeOverlayScreenshotTest` | locked and revealed on `BLACK`, `IOS4`, `IOS6` in both light and dark themes at 393×852; title bounds above glass bounds; locked tree has no `icon_*`/`safe_content` and only the lock glyph; glass pixels show theme tint, blurred backdrop and rim highlight, not flat `surfaceVariant`; theme switch updates tint/text without closing; reduced motion has no transition |
| Connected (emulator) | update `SafeFlowTest` | with a gated fake authenticator: panel + title appear while the auth call is suspended, no content/icon tags, then grant reveals in the same `safe_panel`; denied closes; existing put/launch/reset/undo flow stays green |
| Emulator check | `build/010/device-check.md` | real PIN prompt shows over the pre-opened panel; Reveal has no panel entrance; recording of the triple tap; screenshots over both wallpapers in light and dark mode; theme toggle while open; 60 fps check |

All JVM/connected runs keep the owner's watchdog/timeout/marker rules (`SAFEFLOW step=` markers,
`timeout` caps, `adb logcat` monitoring).

**Rationale**: Locks the security property (no content before unlock) with semantics queries, the
timing property with a suspended authenticator, and the visual property with pixel goldens.

**Alternatives considered**: only golden screenshots (cannot prove no content is composed/loaded)
or only view-model tests (cannot prove the panel is visible before the result); both layers are
needed.

## R9. Readability and tuning

**Decision**: Centralize glass values in `GlassSpec`, with separate dark and light palettes
(backdrop tint, sheen, rim colors, streak colors) plus shared blur radius, rim widths, streak
spacing, panel corner and title gap. The palette is chosen from `MaterialTheme.colorScheme` (background
luminance below 0.5 means dark), the same source as the app labels, so it follows the system theme through
`KlarheitTheme` and the test `darkTheme` parameter alike (amended 2026-12-19; it previously also named
`isSystemInDarkTheme()`, which tests cannot switch), and the overlay redraws with the new palette on a theme change without touching Safe state.
Check contrast on the three backgrounds in both modes in the new goldens; tune the tint within
the translucent ranges (dark 0.35–0.65 black, light 0.50–0.75 Paper/white) until text meets the
4.5:1 threshold rather than making the panel opaque. No new debug broadcast; values are constants
until a visual review asks for live tuning.

**Rationale**: Centralizing both palettes keeps the glass transparent while protecting readable
theme-appropriate text in either mode. Tuning in one object avoids scattered literals.

**Alternatives considered**: debug broadcast like `ChromeTuning`; useful later but unnecessary for
one panel, and adds code to delete. Rejected for now.
