# Contract: Classic iOS Home Screen Refresh

> **Superseded in part (2026-12-11)**: rows N1–N16 (grid shape, pitch, icon, label, gaps, dock
> geometry) and T4 (launch animation origin) are superseded by
> `specs/006-home-grid-polish/contracts/home-polish-contract.md` (G1–G9, D1–D4, L1–L5). The rest
> of this contract still applies.

**Feature**: `005-classic-ios-home-refresh` | **Type**: UI, visual and interaction contract
**Supersedes for the changed values**: `002-spacious-dark-grid/contracts/home-grid-contract.md`
(M3, M4, M6–M10, the dot position in M12, M14, M16–M18), the label part and the "Long-press empty
area → Enter Edit Home Screen" row of `001-ios-style-launcher/contracts/home-ui-contract.md`, and `003-glossy-aligned-app-icons/spec.md`
FR-001 ("preserving the existing app icon tile size") and FR-010 ("two-line labels").
**Preserves**: `003` grid-to-dock column alignment and full-bleed glossy icons, and the `004`
gesture arbitration contract.
**Consumers**: implementation, `IosGridMetricsTest`, Compose UI tests, Roborazzi goldens,
quickstart pixel checks.

This contract is normative. Every value comes from one `IosGridMetrics` object, and no
composable may hold a literal grid value. `W × H` is the safe drawing area. The reference size is
**393 × 852 dp** (`density = 1`, `fontScale = 1`).

---

## 1. Grid and dock metrics

| # | Quantity | Rule | Reference |
|---|---|---|---|
| N1 | Columns × rows | 4 × 4, fixed | 16 cells |
| N2 | Column pitch `P` | `W / 4` (= dock cell width, feature 003) | 98.25 |
| N3 | Icon edge `e` | `min(0.7125·P, iconCap, equalCap)`. `equalCap` applies only when `equalCap ≥ 0.5 · 0.7125·P`; otherwise (short landscape) it is ignored | **70.00** (was 60.27) |
| N4 | Icon caps | `iconCap = (H − 0.02H − 0.03H − dotD − 5·minGap − 5·labelGap) / (5·(1 + k·fontScale))` keeps everything on screen. `equalCap = (0.95H − dotD − 5·labelGap − minGap − 4P) / (1 + 5·k·fontScale)` is the largest icon for which row gap = column gap still fits. `k = 1.18 · 0.178` | iconCap 126.00, equalCap 187.95 |
| N5 | Label font | `0.178·e`, **TeX Gyre Heros Bold**, white, shadow black 55% (offset 1 dp, blur 2 dp) | **12.46** (was 14.01) |
| N6 | Label line `L` | `1.18·font·fontScale`. **One line**, `maxLines = 1`, `softWrap = false`, `TextOverflow.Ellipsis`, centered, width `0.94·P` | 14.70 |
| N7 | Label gap | `4·density` under the icon | 4.0 |
| N8 | Column gap | `P − e` | 28.25 |
| N9 | Row gap = top gap | `min(N8, (dotsTop − minGap − 4·(e + N7 + L)) / 4)` | 28.25 |
| N10 | First row top | `N9` | 28.25 |
| N11 | Row pitch | `e + N7 + L + N9` | 116.95 |
| N12 | Last label bottom | `N10 + 4·(e + N7 + L) + 3·N9`. The space below it, down to the dots, stays empty | 467.81 |
| N13 | Dock icon top | `H − 0.02H − L − N7 − e` | 746.25 |
| N14 | Dock label | same style as N5/N6, under each dock icon (apps and folders). Empty slots have none | bottom 835.0 |
| N15 | Page dots | diameter `0.018W`, bottom at `N13 − 0.03H`, other rules as 002 M12/M13 | bottom 720.69 |
| N16 | `minGap` | `4·density` | 4.0 |

**Invariants** (tested):

- **I1**: In portrait at `fontScale ∈ {1, 1.3, 2}` and sizes 360 × 640, 393 × 852, 411 × 923 and
  800 × 1280: `|N8 − N9| < 1 px`, and N10 equals N9. At 800 × 1280 with fontScale 2, `equalCap`
  shrinks the icon to 121.79 to keep this.
- **I2**: In landscape 852 × 393 at `fontScale ∈ {1, 2}`: N9 equals N10, `N9 ≥ minGap − 0.5 px`,
  N12 is at most `dotsTop − minGap + 0.5 px` (the two are equal by construction), and nothing
  overlaps.
- **I3**: Grid column centers equal dock slot centers within 1 px, in LTR and RTL (feature 003).
- **I4**: The dock label bottom is at most `H` (never clipped by the navigation area).
- **I5**: At the reference size, the icon is at least 1.10× the feature 002 value computed from the
  002 formulas (60.27) and the font is at most 0.90× the computed 002 value (14.007). Actual values:
  1.161× and 0.890×.

Landscape reference (852 × 393, fs 1): e = 52.56, font = 9.36, column gap 160.44, row gap 4.00.

## 2. Dock glass shelf

Drawn behind the dock row. It has no pointer input and does not affect `dockSlotAt` (FR-011).

| # | Element | Rule |
|---|---|---|
| S1 | Back edge | y = `N13 + 0.50·e`, x from `0.05W` to `0.95W` |
| S2 | Front edge | y = `N13 + e + N7 + L + 0.04·e` (just below the dock label), x from `0` to `W` |
| S3 | Surface fill | trapezoid S1→S2, vertical gradient white 30% → 12% |
| S4 | Back highlight | 1 dp line along S1, white 60% |
| S5 | Front lip | band of height `0.06·e` below S2, gradient white 55% → 20%, with a 1 dp black 35% line beneath |
| S6 | Reflection | mirrored icon tile directly under each occupied slot, starting at `N13 + e`, height `0.40·e`, alpha 35% → 0, clipped to S3. It is drawn behind the dock label, and the label shadow keeps the name legible over it |
| S7 | Symmetry | the shelf is symmetrical, so it is identical in RTL. Reflections follow their slots' mirrored positions |
| S8 | Hit-testing | `dockSlotAt` y-range = `N13 … N13 + e + N7 + L`, x-range unchanged |

## 3. Backgrounds

| # | Option | Rendering |
|---|---|---|
| B1 | Black (default) | `#000000` full screen |
| B2 | iOS 6 | `wallpaper_ios6.jpg`, `ContentScale.Crop`, centered, full screen including system bar areas |
| B3 | iOS 4 | `wallpaper_ios4.jpg`, same as B2 |
| B4 | Fixed | the background never moves with page swipes, drags or folder opening |
| B5 | Decode | off the main thread, downsampled to screen size. Black is shown until the decode finishes (never a blank white frame) |
| B6 | Folder overlay | scrim at least 60% black over image backgrounds |
| B7 | Persist | written to DataStore `settings/home_background`, restored on start |

## 4. Empty-area menu and picker

| # | Rule |
|---|---|
| E1 | Long-press (the system long-press timeout used by the existing `detectTapGestures` on empty areas) on an empty grid cell, the band below the grid, or an empty dock slot, outside edit mode, opens a menu at the press point with **Edit Home Screen** and **Background**. `onLongPressEmpty` carries the press position. |
| E2 | **Edit Home Screen** enters edit mode (the previous direct behavior). |
| E3 | **Background** opens a bottom sheet with three thumbnails: Black, iOS 6 and iOS 4. The current one is checked. Tapping a thumbnail applies and persists it immediately. |
| E4 | Tapping outside the menu, or pressing back, closes the menu or sheet with no change. |
| E5 | In edit mode, a long-press on empty space does nothing new. |
| E6 | Accessibility: the menu items and thumbnails have content descriptions ("Black background", "iOS 6 background", "iOS 4 background") and 48 dp targets. |

## 5. Tap-to-launch

| # | Rule |
|---|---|
| T1 | The 004 arbitration is unchanged. Tap is recognized on up within touch slop. Slop exceeded, consumption or multi-touch cancels it. |
| T2 | On finger-down in phase `Pending`, the icon shows a pressed scrim (black 35%, clipped to the squircle). It is removed on cancel, up, or entering long-press. |
| T3 | On tap, `AppLauncher.launch(app, LaunchSource(view, boundsInView))` is called synchronously in the same input dispatch, with no coroutine hop and no delay. |
| T4 | Launch uses a `LaunchSource(view, boundsInView)`: `view` is the launcher's root `ComposeView` (`LocalView`), and `boundsInView` is the icon tile's `android.graphics.Rect` from `positionInWindow` (the root view fills the window). `LauncherAppsAppLauncher` builds `ActivityOptions.makeScaleUpAnimation(view, left, top, width, height)` (fallback `makeClipRevealAnimation`). It passes the screen rect (`boundsInView` offset by `view.getLocationOnScreen`) as `startMainActivity`'s source bounds. |
| T5 | A repeated launch of the same app within 500 ms is ignored. |
| T8 | A tap on an icon while a page swipe is still settling does not launch. The pager consumes the down event, so `slotGestures` cancels it (unchanged 004 behavior, now covered by a test). |
| T6a | The device under test is the user's own launcher. Instrumented tests never construct `HomeViewModel` or `LayoutRepository` with the app's real DataStores. Every connected run keeps the APK installed (`-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`) and is wrapped in `scripts/device-data-guard.sh backup`/`restore`. Only the baseline-profile rule of `:benchmark` is ever run, because `folderOpen` runs `pm clear`. |
| T6 | Trace sections `klarheit:tapUp` and `klarheit:startMainActivity` wrap the path. The tap callback carries the up event's `uptimeMillis`. Up-to-launch-call is the automated proxy for SC-001, and the Perfetto trace (quickstart §4) measures the first visible frame. |
| T7 | Edit mode: a tap never launches the app, as feature 001 `home-ui-contract.md` §2 requires ("Tap icon: not in edit mode"). The current code does not enforce this, so `HomeViewModel.onAppTap` adds an `editMode` check. |
