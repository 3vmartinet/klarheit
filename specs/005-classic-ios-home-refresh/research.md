# Research: Classic iOS Home Screen Refresh

**Feature**: `005-classic-ios-home-refresh` | **Date**: 2026-12-10

Each section records a decision, why it was chosen, and the alternatives considered.
File references are relative to `app/src/main/kotlin/dev/klarheit/launcher/`.

---

## R1. Where the perceived tap-to-launch delay comes from

**Findings** (code read on 2026-12-10):

- `ui/components/Gestures.kt` `slotGestures` already fires `onTap` synchronously on the
  up event in phase `Pending`. There is no double-tap wait, no `delay`, and no hold timer on the
  tap path (the 300 ms hold is checked from event timestamps and only matters if the finger
  stays down).
- `ui/home/HomeViewModel.kt` `onAppTap` → `platform/AppLauncher.kt`
  `LauncherAppsAppLauncher.launch` calls `LauncherApps.startMainActivity(component, user, Rect(), null)`
  synchronously on the main thread.
- That call passes **an empty source `Rect` and no `ActivityOptions`**. The system therefore
  has no launch origin and plays its default task-open transition only once the target app is
  ready to draw. Nothing on screen reacts between finger lift and the app's first frame, so the
  app's own start-up time reads as "launcher delay".
- Icons show **no pressed state** on finger-down, so even the touch itself gives no
  feedback.

**Decision**:

1. Launch with the icon's on-screen bounds as the source `Rect` and
   `ActivityOptions.makeScaleUpAnimation(view, x, y, w, h)` (fallback:
   `makeClipRevealAnimation`). The window animation then starts from the icon in the same frame
   as the tap, before the app has drawn.
2. Add an iOS-style pressed state: on finger-down the icon tile gets a 35% black scrim. It is
   removed on cancel or up. This is purely visual and never launches anything.
3. Keep the launch call on the up event, in the same input dispatch, with no coroutine hop
   (`launch` stays synchronous; no `viewModelScope.launch` and no `withContext`).
4. Add a 500 ms same-app re-launch guard so a fast double tap triggers one launch (spec edge case).
5. Instrument the path with `android.os.Trace` sections `klarheit:tapUp` and
   `klarheit:startMainActivity`. This lets SC-001 be verified with a Perfetto trace on device,
   and with a fake-launcher timestamp test in instrumentation.

**Measured 2026-12-10 (T018)**: Lift → launch call has a median of 2.1 ms. Lift → first
open-animation frame has a median of 32.5 ms and a p95 of 53 ms. The difference is the
platform's shell transition waiting for the target app's splash window (`playTransition` at a
median of 24.8 ms), which no launcher can skip. See quickstart §4 for the table.

**Rationale**: The detector is already immediate. What is missing is visible
feedback at touch-down and at lift. A launch animation that starts from the icon is how every
production launcher makes launches feel instant.

**Alternatives considered**:

- *Launch on finger-down*: ruled out by FR-002 (it breaks the swipe protection from feature 004).
- *Shrinking touch slop or the hold timeout*: has no effect on the tap path and would make
  swipes launch apps again.
- *Custom in-launcher zoom animation before `startActivity`*: adds latency, which is the
  opposite of the goal.

---

## R2. Equal spacing geometry

**Decision**: Derive all vertical metrics from the column gap.

```text
P   = W / 4                                    (column pitch = dock cell width, feature 003)
e   = min(0.7125 · P, iconCap, equalCap*)      (iPhone OS 1: 57 pt icon in 80 pt column)
font= 0.178 · e ; L = 1.18 · font · fontScale  (single-line label height)
*equalCap is applied only when it is ≥ half the natural icon (see contract N3/N4)
tile= e + labelGap + L                         (labelGap = 4·density)
colGap = P − e
rowGap = topGap = min(colGap, (dotsTop − minGap − 4·tile) / 4)
```

At the reference sizes (computed 2026-12-10):

| Window (dp) | fontScale | icon e | font | colGap | rowGap = topGap | equal? | last label bottom | dots top |
|---|---|---|---|---|---|---|---|---|
| 393 × 852 | 1 | 70.00 | 12.46 | 28.25 | 28.25 | yes | 467.8 | 713.6 |
| 393 × 852 | 2 | 70.00 | 12.46 | 28.25 | 28.25 | yes | 526.6 | 698.9 |
| 411 × 923 (Pixel 10) | 1 | 73.21 | 13.03 | 29.54 | 29.54 | yes | 488.5 | 776.9 |
| 360 × 640 | 1 | 64.12 | 11.41 | 25.88 | 25.88 | yes | 429.9 | 519.9 |
| 360 × 640 | 2 | 64.12 | 11.41 | 25.88 | 25.88 | yes | 483.8 | 506.5 |
| 800 × 1280 | 1 | 142.50 | 25.36 | 57.50 | 57.50 | yes | 935.7 | 1025.2 |
| 800 × 1280 | 2 | 121.79 (equalCap) | 21.68 | 78.21 | 78.21 | yes | 1020.7 | 1024.7 |
| 852 × 393 (landscape) | 1 | 52.56 | 9.36 | 160.44 | 4.00 | **no** | 286.4 | 290.4 |

**Amended 2026-12-10 (analysis round 1)**: Two changes. First, the 0.18 label ratio landed exactly on
SC-004's 10% boundary (12.6006 against 12.6), so it is now 0.178, giving −11%. Second, without
`equalCap`, 800 × 1280 at fontScale 2 broke equal spacing (row gap 40.6 against column gap 57.5),
so the icon now shrinks there to keep the gaps equal.

**Rationale**: Every portrait size holds the equal gap with room to spare. In landscape, four
rows at the column gap would need about 850 dp of height, but the window only has 393 dp, so no
icon size can satisfy it. Shrinking the icon makes the column gap *larger*. The spec was updated
(Edge Cases, SC-003): landscape keeps row gap = top gap, and only the column gap differs.

Compared with today at 393 × 852, the icon grows from 60.27 to 70.0 (+16%) and the label font
shrinks from 14.01 to 12.46 (−11%). Both meet SC-004, which is why FR-007 was tightened from
"about 19%" to "about 18%" (0.178).

**Alternatives considered**: Narrowing the columns in landscape would break the feature 003
grid-to-dock alignment. Reducing to fewer rows in landscape was excluded by the clarification
(keep 4 × 4).

---

## R3. Classic label typeface

**Decision**: Bundle **TeX Gyre Heros Bold** (`texgyreheros-bold.otf`, from CTAN
`fonts/tex-gyre/opentype/`), licensed under the GUST Font License, which allows
redistribution and embedding. Ship it as `res/font/tex_gyre_heros_bold.otf`.

Labels use white text with a dark shadow (black at 55%, offset 1 dp down, blur 2 dp) on all
backgrounds, as iPhone OS did.

**Rationale**: iPhone OS 1 home labels were set in Helvetica Bold. TeX Gyre Heros is a
Helvetica clone, derived from URW Nimbus Sans, and keeps Helvetica's letterforms (straight-legged
R, horizontal terminals). Helvetica itself is not redistributable.

**Alternatives considered**:

- *Arimo Bold* (Apache 2.0): its shapes follow Arial, which is visibly less like Helvetica.
- *Liberation Sans*: also Arial-shaped.
- *Nimbus Sans* (URW base35): AGPL licensing is awkward for bundling.
- *System Roboto*: does not meet FR-008.

---

## R4. Wallpaper assets

**Findings**: The SniperGER/iOS-Wallpapers repository (listed with `gh api …/git/trees`) contains:

| Release | File | Size |
|---|---|---|
| iOS 6 | `iPad/9.7" @2x/iOS 6/Stills/100_iPad@2x~ipad.png` | **2048 × 2048** (same ripple artwork, confirmed visually) |
| iOS 6 | `iPhone/4.0"/iOS 6/Stills/100-568h@2x~iphone.png` | 640 × 1136 |
| iOS 6 | `iPhone/3.5" @2x/iOS 6/Stills/100@2x~iphone.png` (user-linked) | 640 × 960 |
| iOS 4 | `iPhone/3.5" @2x/iOS 4/Stills/100@2x~iphone.png` (user-linked) | 640 × 960 (largest available) |

**Decision**:

- **iOS 6**: Use the 2048 × 2048 iPad @2x copy, the highest resolution of the same artwork. A
  center crop covers a 1080 × 2424 phone with about 1.18× scaling and no visible softness.
- **iOS 4**: Upscale the 640 × 960 original 3× to 1920 × 2880 with macOS `sips`
  (high-quality resampling) in `scripts/prepare-wallpapers.sh`. The water-droplet artwork is
  soft-focus, so this hides upscaling well.
- Both are stored as JPEG at quality 90 in `res/drawable-nodpi/` (`wallpaper_ios6.jpg`,
  `wallpaper_ios4.jpg`), so APK growth stays under about 2 MB.
- At runtime the image is decoded off the main thread, downsampled to the screen size
  (`inSampleSize` plus scaling to the target), and drawn with `ContentScale.Crop`, aligned
  to center.
- The script records the source URLs and the SHA-256 of each downloaded original, so the asset
  can be reproduced.

**Rationale**: This follows the user's clarification: use the highest resolution of the same
image, otherwise upscale. JPEG keeps the APK small, and the artwork has no transparency.

**Alternatives considered**:

- *640 × 1136 for iOS 6*: needs a 2.1× upscale, worse than the iPad copy.
- *WebP*: `sips` cannot encode it, and the size gain over JPEG at q90 is marginal for two images.
- *AI upscaler for iOS 4*: none is installed. Its value for blurred droplets is low.

---

## R5. Background choice persistence

**Decision**: Add a new Preferences DataStore named `settings` holding the key
`home_background`, a string enum: `BLACK`, `IOS6` or `IOS4`. Unknown or missing values map
to `BLACK`. It is exposed through a new `data/SettingsRepository.kt` as a
`Flow<HomeBackground>` and a `suspend fun setBackground`.

**Amended 2026-12-10**: `HomeViewModel` is the single owner of the background state. It receives
`SettingsRepository` through `HomeViewModel.factory` and `AppContainer`, and collects the flow into
`HomeUiState.background`. On a picker tap it sets the in-memory value first, then calls
`setBackground`. If the write fails, the in-memory value stays for the session. The UI never
collects the repository directly.

**Rationale**: The project already uses DataStore Preferences 1.3.0 (`LayoutRepository`). A
separate file keeps settings independent of the layout schema and its migrations.

**Alternatives considered**: Adding the setting to the `layout` store would couple it to layout
migrations. `SharedPreferences` would mean a second persistence style.

---

## R6. Empty-area menu and background picker

**Decision**:

- Long-press on empty space opens a Material 3 `DropdownMenu` anchored at the press point, with
  the entries **Edit Home Screen** and **Background**. This applies to the three existing
  `onLongPressEmpty` sources: empty grid cell, the band below the grid, and an empty dock slot.
  It does not apply in edit mode.
- **Background** opens a `ModalBottomSheet` with three portrait thumbnails (Black, iOS 6,
  iOS 4). The current choice is checked. **Tapping a thumbnail applies and persists the choice
  immediately**, with no separate confirm step, and the sheet stays open so the user can compare.
  Back or swiping down closes the sheet.

**Rationale**: A dropdown at the finger is the closest Android analogue to the long-press menus
the launcher already uses (`IconContextMenu`). Applying on tap resolves the remaining
low-impact item from clarification (picker confirm behavior).

**Alternatives considered**: A full-screen picker is too heavy for three options. A
confirm-button flow adds a step with no benefit, since changes are instantly reversible.

---

## R7. Inclined glass dock shelf

**Decision**: Draw the shelf in a single `Canvas` behind `DockRow`, with no pointer input. It
uses a trapezoid in screen space rather than a 3D camera transform:

- **Back edge** at `dockIconTop + 0.50·e`, inset `0.05·W` on each side.
- **Front edge** just below the dock label, at `dockIconTop + e + labelGap + L + 0.04·e`, spanning
  the full width. Below it is a front lip band `0.06·e` tall. *(Amended 2026-12-10: it was
  `+1.10·e`, which clipped all but about 7 dp of the reflection and left the label hanging below
  the lip.)*
- **Top surface**: vertical gradient from white at 30% (back) to white at 12% (front), with a
  1 dp white highlight line at 60% along the back edge.
- **Front lip**: gradient from white at 55% to white at 20%, with a 1 dp dark line at 35%
  beneath it.
- **Reflections**: each app or folder tile is drawn mirrored vertically directly under its icon,
  `0.40·e` tall, behind the dock label. Its alpha fades from 35% to 0, and it is clipped to the shelf surface. It reuses
  the cached icon bitmap (`IconLoader.cached`). Empty slots have no reflection.
- **Labels**: single line, same style as the grid, drawn under the icon over the lip.

**Rationale**: A trapezoid reproduces the iOS 4/5 perspective shelf at zero cost to
hit-testing. A real `graphicsLayer` rotation would distort the icons and complicate touch
mapping.

**Alternatives considered**: A bitmap shelf asset would not scale cleanly across widths. A
`rotationX` camera transform would distort the icons and complicate touch mapping.

---

## R8. Dock placement with labels

**Decision**:

```text
dockBottomPad = 0.02·H
dockIconTop   = H − dockBottomPad − L − labelGap − e
dotsBottom    = dockIconTop − 0.03·H
```

`dockSlotAt` hit-testing covers `dockIconTop … dockIconTop + e + labelGap + L`. At
393 × 852 this gives `dockIconTop = 746.25` and dock label bottom `835.0`, inside the safe area,
so labels are never clipped by the navigation area. The safe-drawing insets are already applied.

---

## R9. Background rendering scope

**Decision**: Draw the background once in `HomeSurface` **outside** the safe-drawing padding,
so it covers the area behind the status and navigation bars and stays fixed behind the pager.
Pages stay transparent. Folder overlays keep their own scrim, which is raised to at least 60%
black when an image background is active, so content stays readable. Black remains the default.

This supersedes contract `002` M14 ("pure black, no wallpaper"), which now applies only to the
Black option.
