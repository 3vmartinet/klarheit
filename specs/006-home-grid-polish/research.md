# Research: Home Grid Polish, Zoom Launch and Folder Drag-Out

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-12-11

## R1. Why launches slide in although a scale-up is requested

**Evidence (2026-12-11, Pixel 10, Android 17 / SDK 37, animation scales 1.0)**: A 30 fps screen
recording of tapping *Settings* on the live launcher shows the system's default open transition.
The Settings splash window slides in from the right edge over about 10 frames, then the splash
icon fades out. No frame shows a window growing from the icon's bounds
(`[309,892][501,1084]`). The `ActivityOptions.makeScaleUpAnimation(...)` bundle that
`LauncherAppsAppLauncher` passes to `LauncherApps.startMainActivity` has no visible effect.

**Likely causes, ranked**:

1. The options travel through `LauncherApps.startMainActivity`. The system service starts the
   activity for the launcher, and on recent platforms the shell-transition handler only honours
   caller animation options of some types (or from some callers). Scale-up is dropped there.
2. The default open transition, with a splash screen, takes priority over the legacy scale-up
   type under shell transitions.

**Decision**: Do the launch through a ranked **strategy chain**, chosen once per process by an
on-device spike (first implementation task) and fixed in code:

| Rank | Strategy | Expected outcome |
|---|---|---|
| S1 | `Activity.startActivity(launchIntent, makeScaleUpAnimation(rootView, iconBounds))`, using the activity context directly instead of `LauncherApps` (work-profile apps still go through `LauncherApps`) | Window grows from the icon if the platform honours scale-up from the focused app |
| S2 | `makeClipRevealAnimation` through the same direct path | Reveal clipped from the icon bounds (accepted look: grows out of the icon) |
| S3 | `ActivityOptions.makeCustomAnimation(context, enterAnim, exitAnim)` with **pre-generated scale-up animation resources**: `scale 0.18→1`, with `pivotX/pivotY` set to percentages on a 9 × 20 pivot grid (180 small XML files from a script), plus a short alpha fade-in | Custom open animations are honoured by the default transition handler. The nearest pivot is at most half a grid step from the icon centre on each axis (60 px × 61 px on 1080 × 2424, ≤ 85 px diagonally), within half an icon (≈ 92 px) as contract L1 requires (amended 2026-12-11: a 9 × 16 grid allowed 97 px) |
| S4 | Keep the system animation (spec Edge Cases accept this) | Fallback only |

The spike runs S1–S3 against *Settings* and one third-party app, with 60 fps recordings, and keeps
the first strategy whose first frames are centred on the icon. S3 is the expected winner on
Android 17, because custom animations are the type the default handler is documented to load. The
chosen strategy is a constant in `LaunchAnimator`, with the others kept for older SDKs (S1 on
SDK ≤ 32 needs no spike).

**Rationale**: Remote animations (`makeRemoteAnimation` / remote transitions) give the real
iOS-style window zoom, but they need `CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS`, a
signature/privileged permission that a store-installed launcher cannot hold.

**Alternatives rejected**:

- A launcher-drawn "fake" zoom before starting the activity breaks feature 005's instant-launch
  rule (FR-010), and the system slide would still play afterwards.
- Dropping the splash screen is the launched app's choice, not the launcher's.

### Spike result (T016, 2026-12-11, Pixel 10, Android 17 / SDK 37, animation scales 1.0)

Recordings: `build/006/spike/{LEGACY,S1,S2,S3}_{brave,settings}.mp4` and their frame sheets
(`*.png`, 30 fps, 0.6 s from the tap). The strategy was switched over adb with the debug-only
`DEBUG_LAUNCH_STRATEGY` broadcast, with the pivot resources of T017 present for S3.

| Strategy | Settings | Third-party app | Result |
|---|---|---|---|
| LEGACY (005 path) | slide in from the right, splash | slide in from the right, splash | system default |
| S1 direct start + scale-up | same slide | same slide | ignored |
| S2 direct start + clip reveal | same slide | same slide | ignored |
| S3 direct start + custom pivot animation | same slide | same slide | ignored |

`logcat` for an S3 launch shows why: `ActivityTaskManager: START … bnds=[579,892][771,1084] … from
uid … (dev.klarheit.launcher)`, then `WindowManagerShell: start default transition animation`
with `loadAnimation: animAttr=0x8 type=OPEN`. The shell's `DefaultTransitionHandler` uses the
theme's default open animation, and no custom options reach it. The only handler that animates
from an icon is the system launcher's remote transition (`QuickstepLaunchHome`), which needs a
privileged permission.

**Decision (amended 2026-12-11)**: no strategy in S1–S3 works on Android 17, so the chain ends at
**S4**: keep the system animation. `LaunchAnimator.DEFAULT` is `LEGACY` on SDK ≥ 33 and `S1` on
SDK ≤ 32. The generated pivot resources (T017) were deleted again, since S3 has no effect. The
launcher-drawn return card (R2) is not affected, because it animates the launcher's own window.
On this platform SC-003 (launch grows from the icon centre) cannot be met by a third-party
launcher; the spec's Edge Cases already accept system-forced animations.

## R2. Shrinking back into the icon on return

**Finding**: A third-party launcher cannot animate another app's closing window. Recents and
home-gesture transitions belong to the system (Quickstep). The launcher can only animate its
own window once it becomes visible again.

**Decision**: A **launcher-drawn return card** (`ReturnZoomOverlay`). When the launcher's window
regains focus after a launch it made (see the `LaunchRecord` data model), it draws a rounded
card in its own window. The card starts at full-screen bounds, is filled with the app's icon
average colour and shows the icon centred. It shrinks into the recorded icon bounds over
300 ms (`FastOutSlowIn`), and its corner radius ends at the icon squircle radius. Then it
vanishes, revealing the real icon. When the target icon is gone or not visible (FR-011b), the
card fades from 1 → 0 over 200 ms at full size instead. The system's own go-home transition still
plays first; the card begins on the first launcher frame after `onWindowFocusChanged(true)` /
`onResume`, so the two read as one motion.

**Rationale**: This is the closest look reachable without system permissions. The spec already
accepts system-forced animations (Edge Cases, SC-003a "visibly shrinks").

**Alternatives rejected**:

- A snapshot of the app's last frame needs `READ_FRAME_BUFFER` or a `MediaProjection`
  consent, which is not acceptable for a launcher.
- No return animation contradicts clarification Q2.

**Validity rule** (FR-011a/b/c), a pure function `decideReturn(record, layout, currentPage,
openFolderId, openFolderPage, windowSizePx, nowElapsedMs)`, with the clock passed in for tests.
It returns Fade when `record.boundsStale` is set or `windowSizePx` differs from the size stored
in the record (so a rotation is caught whichever callback arrives first). Shrink only if
all of these hold (the layout revision is deliberately not compared, since every unrelated edit
or app install bumps it):

- the record is at most 30 minutes old;
- the launched app is still at the recorded `LaunchOrigin`;
- for a page origin, that page is the one shown now;
- for a folder origin, the folder is still open and the app is on the folder page shown now.
  The folder page lives in the `HomeViewModel` and `SavedStateHandle["open_folder_page"]`, not
  only in the overlay's pager state, so it survives the launch and process death.

Otherwise fade. No record (a home press while the launcher is already on top, or a return
from an app the launcher did not open) shows nothing.

## R3. Folders stay open across a launch

**Finding**: `FolderOverlay` closes itself on every tap (`onTapApp(...); onClose()`). This
contradicts clarification Q5 (FR-011c).

**Decision**: Remove the `onClose()` after a launch. `openFolderId` survives in the
`HomeViewModel`, which outlives the stopped activity, and is restored after process death through
`SavedStateHandle` (key `open_folder`), like the current page. The back gesture and taps outside
the panel still close it.

## R4. Dragging an app out of a folder

**Findings**:

- `LayoutEngine.moveOutOfFolder` already exists and `move()` routes `InsideFolder → Page`
  (empty cell only). Nothing in the UI calls it: `FolderGrid` passes empty drag lambdas.
- With one app left, `moveOutOfFolder` and `removeApp` turn the folder back into that app. This
  contradicts FR-005 (a folder with ≥ 1 app stays).
- Drag gestures are owned by the dragged icon's `pointerInput`. If the folder overlay leaves
  composition mid-drag, the gesture is lost.

**Decisions**:

1. **The gesture survives the folder close**: While a drag whose source is `InsideFolder` is
   active, `HomeScreen` keeps `FolderOverlay` composed. Once the pointer leaves the panel bounds
   (inflated by 24 dp), the overlay's scrim and panel animate to alpha 0 (instant under reduced
   motion) and stop hit-testing. Only the dragged icon's gesture node stays alive; its source cell is
   drawn at α 0 while the `DragGhost` shows it. It is never removed from composition, since
   ending its `pointerInput` fires `dragEnd()`. The overlay's `BackHandler` is disabled while
   hidden; Back during a folder drag cancels the drag. At drag end the folder is marked closed only if the
   move succeeded (see item 5). While the pointer is still inside the panel
   (`leftFolder = false`), there is no drop target: releasing there cancels the drag.
2. **Shared hit-testing**: The pointer → (page, cell, dock slot) mapping now in `HomeSurface` moves
   into a `HomeDropResolver` held by `HomeScreen`. It is fed by the surface's metrics and origin,
   and both the home grid and the folder grid call it. Edge-dwell paging keys off `state.drag`; for folder drags it must also
   require `leftFolder`, because the inflated panel reaches within 4 dp of the screen edges and
   would otherwise page the home grid while the finger is still in the folder (amended
   2026-12-11). The `DragGhost` for a folder drag is drawn in `HomeScreen` above the overlay,
   using the metrics and origin hoisted with the resolver; home-grid drags keep their ghost in
   `HomeSurface`.
3. **Engine** (pure and unit-tested):
   - `SlotLocation.InsideFolder` gains `folderPage`. Both `itemAt` copies (`LayoutEngine`,
     `HomeViewModel`) read that page instead of page 0.
   - `move()` checks `InsideFolder` sources **before** the App→App and App→Folder branches,
     since `setItem(InsideFolder)` is a no-op and the current order would duplicate the app
     (I1 crash).
   - It gains `InsideFolder → empty DockSlot` (`moveFromFolderToDock`).
   - It gains `InsideFolder → Page or DockSlot` with an app there (`createFolder` with a folder
     source).
   - It gains `InsideFolder → Page or DockSlot` with another folder there (`moveBetweenFolders`).
   - Dropping on the source folder itself is a no-op.
   - `moveOutOfFolder` and `removeApp` keep a one-app folder. Only an empty folder is removed.
   - New `removeFromFolder(layout, folderId, app)` places the app in the first free cell, adding
     a page if needed (FR-006).
4. **Entering the drag**: Folder icons get the same `slotGestures` arbitration as grid icons.
   - Hold-and-release opens the app's context menu, which gains **Remove from Folder** for apps
     inside a folder.
   - Hold-and-move starts the drag without changing edit mode, exactly as on the home grid
     (FR-003). `onEditModeChanged(true)` clears an active drag, so it must not be called
     during a drag.
5. **Cancel**: A `null` target, or a move the engine refuses, leaves the layout unchanged, so the
   app stays in its folder (FR-004). The overlay is then shown again (alpha back to 1), since
   the folder is still the open one.

## R5. Five rows, wider margins, smaller labels

**Geometry** (reference Pixel 10 portrait, W = 411 dp, safe height ≈ 870 dp):

| Quantity | Before (005) | After (006) |
|---|---|---|
| Side inset added to grid and dock (`sideInset`) | 0 | `0.0194 W` (8.0 dp) |
| Column pitch = dock cell width | `W / 4` = 102.8 dp | `(W − 2·sideInset) / 4` = 98.8 dp |
| Icon edge | `0.7125 × pitch` = 73.2 dp | `0.7125 × pitch` = 70.4 dp (−3.9%) |
| Screen edge → nearest icon edge | `0.14375 × W/4` = 14.8 dp | `sideInset + 0.14375 × pitch` = 22.2 dp (**×1.5**) |
| Label font | `0.178 × icon` = 13.0 dp | `0.164 × icon` = 11.5 dp (−8% relative, −11.5% absolute) |
| Rows | 4 | 5 |

`sideInset` solves `sideInset + 0.14375·(W − 2·sideInset)/4 = 1.5 · 0.14375 · W/4`, which gives
`sideInset = 0.018 W / 0.928 = 0.0194 W`. The ×1.5 margin holds whenever `icon = 0.7125 ×
pitch`, which is every portrait phone. In landscape the icon is capped by height, the gap is
wider, and only the added inset carries over (FR-019, amended 2026-12-11).

**Fit check (portrait)**: top gap 28.4 + 5 tiles × 88.0 + 4 row gaps × 28.4 = 582 dp. Dots and
dock need ≈ 144 dp, so the total is ≈ 726 dp, under 870 dp. Equal gaps hold (FR-021), leaving
≈ 144 dp empty above the dots.

**Changes to the 005 caps**: `iconCap` and `equalCap` hard-code `5` (4 rows + dock). These
become `ROWS + 1` and `ROWS` terms, and `dockBottomPad`, `dotsGap` and the minimum gaps are
unchanged. Landscape keeps 005's rule: row gap = top gap, column gap wider, icons shrink.

**Dock and shelf**: Dock slot `i` sits at `sideInset + i·pitch`. The glass shelf keeps spanning
the full screen width (005 S1), so only the icons move inwards.

## R6. Keeping existing layouts (and surviving downgrade)

**Finding**: A cell index is `row·4 + column`, so all 4 × 4 indices 0–15 keep their row and
column in 5 × 4, and cells 16–19 (row 5) start empty (FR-018). A v1 build would treat a layout
holding cells 16–19 as **corrupt** and reset it.

**Decision**: Raise `LayoutSnapshot.CURRENT_VERSION` from 1 to 2. Decoding v1 is an identity
migration (`migrated = true`, re-saved as v2). An older build reading v2 takes the existing
`NewerVersion` path: read-only, layout kept. `LayoutEngine.initialise` (fresh installs) and
`appendNewApp` pack 20 per page automatically via `PAGE_CELLS`. Pages are **not** re-packed,
so no item moves.

## R7. Glass rim, drop shadow and press effect

**Decision**: One `IconChrome` modifier applied by `AppIcon` (including the `MissingAppIcon`
placeholder) and `FolderIcon`. The dock icons and the `DragGhost` render those composables, so
they get it too (the ghost only drops its own `shadowElevation`, amended 2026-12-11), so every tile looks the same (FR-012). It draws three layers.

**Shadow** (behind the tile, in `drawBehind`): a squircle path filled black and drawn with
`Paint.setShadowLayer`, which is hardware-accelerated for paths on API 28+ (minSdk 29). Before drawing, the canvas
is clipped with `clipPath(squircle, ClipOp.Difference)`, so only the shadow outside the tile is
painted. Without this, the black fill would show through tiles that are not fully opaque
(suspended apps at α 0.4, `MissingAppIcon` at α 0.7, folder tiles at α 0.92). Amended
2026-12-11.

**Structure**: a `@Composable rememberIconChrome(pressState, reducedMotion): IconChromeState`
holds the animated press progress (a `Modifier` cannot run `animateFloatAsState` or return a
value). `Modifier.iconChrome(iconEdgePx, state)` draws from it, and
`GlossyOverlay(alpha = state.glossAlpha)` reads the gloss alpha.

**Scope**:
- App tiles get the shadow, the rim and the gloss dimming.
- Folder tiles have no gloss, so pressing dims only their shadow and rim.
- The 3 × 3 preview mini-tiles inside a folder tile get no chrome.
- `MissingAppIcon` has no gestures and always uses `Raised`.

| State | Offset Y | Blur radius | Alpha |
|---|---|---|---|
| Raised | `0.06 × icon` | `0.10 × icon` | 0.60 |
| Pressed | `0.02 × icon` | `0.04 × icon` | 0.35 |

**Rim** (over the tile and gloss, in `drawWithContent`): a squircle stroke `max(1 dp, 0.014 ×
icon)` wide, inset by half its width. Its brush is a `Brush.sweepGradient` around the centre:

- white α 0.85 at the top-left (225°) and bottom-right (45°);
- white α 0.20 at the top-right (315°) and bottom-left (135°);
- smooth interpolation between them.

Pressed: the rim alpha is multiplied by 0.45. The brush positions are fixed in screen space and
never mirrored under RTL (spec Edge Cases).

**Gloss**: `GlossyOverlay` takes an `alpha` argument: 1.0 when raised, 0.5 when pressed.

**Press timing**: Pressing animates over 60 ms, and release springs back over 160 ms
(`FastOutSlowIn`). Under reduced motion both are instant. This is driven by the existing
`slotGestures` `onPress`/`onPressEnd`. The 005 pressed scrim (α 0.35) stays (Q1).

**Clipping**: The shadow extends at most `0.16 × icon` beyond the tile. The column gap
(≥ 0.2875 × pitch) and the 22 dp side margin hold it, so no parent may clip to the tile. Cells
and the dock row must not use `clipToBounds`; the pager clips only at page bounds, which are
wider than the margin.

**Rationale**: `Modifier.shadow(elevation)` gives Material ambient and spot shadows, which are
mostly invisible on black and cannot reach the deep iOS 1–6 drop shadow. `setShadowLayer` gives
exact offset, blur and alpha control.

**Amended 2026-12-11 (owner review)**: six variants were compared on the device
(`build/006/elevation/`). The owner first chose V1 (α 0.45, blur 0.14) with a 6 dp label gap; after trying it on the
device, the owner switched to **V2**: raised shadow α 0.40, offset 0.06, blur 0.18; label shadow
α 0.80, offset 0.04, blur 0.06 (shares of the icon edge); label gap 6 dp. The label shadow is a blurred copy of the text (API 31+),
because a text `Shadow` is clipped to the bounds of an ellipsised label and showed as a box.
The values live in `ChromeTuning`, which debug builds can change live (`DEBUG_CHROME`).

## R8. Page dots with depth

**Decision**:

- Diameter `0.018 W` → `0.0225 W` (+25%).
- Edge-to-edge gap `0.035 W` → `0.028 W` (−20%).
- `dotSpacingFor()` compaction is kept.

Each dot is drawn in a `Canvas` as a raised bead:

1. a soft shadow: a circle offset by `+0.12 d` in y, blur `0.15 d`, black α 0.5;
2. the body: a radial gradient centred at (0.35 d, 0.30 d);
3. a small specular highlight: an ellipse at the top, white α 0.6.

The body gradient differs by state:

- **Current page**: white → `#D9D9D9`.
- **Other pages**: white α 0.45 → white α 0.25, with a white α 0.35 rim of 0.5 dp.

## R9. Testing on the daily-driver device

**Decision**: All on-device checks wrap runs in `scripts/device-data-guard.sh` (backup → run →
restore). They pass `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`, save and
restore animator scales, and never run `pm clear` or a full benchmark (memory:
test-device-is-daily-launcher). Launch and return recordings use
`adb shell screenrecord` and frame extraction with `ffmpeg`, as in R1.
