# Implementation Plan: Home Grid Polish, Zoom Launch and Folder Drag-Out

**Branch**: `006-home-grid-polish` | **Date**: 2026-12-11 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/006-home-grid-polish/spec.md`

## Summary

1. **Folder drag-out** (P1): The engine already has `moveOutOfFolder`, but the folder grid
   passes empty drag lambdas. The plan wires the folder icons into the same gesture arbitration
   and the same drop resolver as the home grid. The folder overlay stays composed (but
   invisible) once the finger leaves the panel, so the gesture survives. Drop paths to the dock
   and onto apps or folders are added, along with **Remove from Folder**. The engine is fixed so
   a one-app folder is kept ([R4](./research.md#r4-dragging-an-app-out-of-a-folder)).
2. **Zoom launch and return** (P2): A recording on the Pixel 10 (Android 17) shows the system
   ignoring the scale-up options sent through `LauncherApps`. The fix is a strategy chain
   (direct `startActivity` with scale-up → clip reveal → custom scale animation from a pivot grid
   of generated resources), settled by an on-device spike ([R1](./research.md#r1-why-launches-slide-in-although-a-scale-up-is-requested)).
   Android does not let a third-party launcher animate the closing app's window, so the return
   is a launcher-drawn card that shrinks into the icon, or fades out
   ([R2](./research.md#r2-shrinking-back-into-the-icon-on-return)). Folders now stay open across
   a launch ([R3](./research.md#r3-folders-stay-open-across-a-launch)).
3. **Icon chrome** (P3): One `iconChrome` modifier on every tile draws three layers: an
   `setShadowLayer` squircle drop shadow, a sweep-gradient liquid-glass rim, and the gloss at a
   variable alpha. Press animates all three down; the 005 scrim stays.
4. **5 × 4 grid, ×1.5 margins, smaller labels** (P4): `ROWS = 5` and `sideInset = 0.0194 W`.
   Icons shrink by 3.9%, labels are `0.164 × icon`. Layout snapshot v2 keeps existing cells and
   protects against downgrade ([R5](./research.md#r5-five-rows-wider-margins-smaller-labels),
   [R6](./research.md#r6-keeping-existing-layouts-and-surviving-downgrade)).
5. **Bead page dots** (P5): Dots are +25% in diameter with a −20% gap, drawn as raised beads in
   a `Canvas`.

## Technical Context

**Language/Version**: Kotlin 2.5.0 (JVM 17 target; tests need JDK 21 for Robolectric SDK 36)

**Primary Dependencies**: Jetpack Compose (BOM `2026.12.00`), Material 3,
`android.app.ActivityOptions`, `android.content.pm.LauncherApps`, AndroidX DataStore Preferences
1.3.0, an average colour of the cached icon bitmap (no new dependency) for the return card fill, Kotlinx Coroutines 1.11.0

**Storage**: DataStore `layout` with snapshot version 2 (identity migration from v1).
`SavedStateHandle` key `open_folder`. No new store.

**Testing**: JUnit 4.13.2, Truth 1.4.5, Robolectric 4.18.1 with Compose rule, Roborazzi 1.81.0
goldens (re-recorded once), AndroidX Compose UI Test (`androidTest`), and `screenrecord` with
`ffmpeg` frame checks on device.

**Target Platform**: Android (`minSdk 29`, `targetSdk 36`, `compileSdk 37.1`). Reference device:
Pixel 10, Android 17.

**Project Type**: Mobile app (`:app` launcher module plus `:benchmark`)

**Performance Goals**:

- Tap-up → launch call stays synchronous (005 T3).
- The chrome adds no dropped frames while paging. The shadow `Paint` is cached per icon size;
  there are no per-frame allocations.
- The return card runs at display rate.

**Constraints**:

- 004 gesture timings unchanged.
- 003/005 grid-to-dock alignment holds with `sideInset`.
- No privileged permissions.
- APK growth < 100 KB (180 tiny anim XMLs only if S3 wins).
- TalkBack, RTL, 200% font scale and reduced motion are kept.
- The device is the daily launcher: use the data guard.

**Scale/Scope**: About 16 source files touched, 4 new (`IconChrome.kt`, `LaunchAnimator.kt`,
`ReturnZoomOverlay.kt`, `HomeDropResolver.kt`), 1 generator script, and about 6 test files.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- `.specify/memory/constitution.md` is still an unfilled template, so no project gates are
  defined.
- Repository invariants checked:
  - No widget support (`:app:checkNoWidgetSupport`): untouched.
  - The 004 gesture timings are reused unchanged for folder icons.
  - The 003 column alignment is kept (contract G2, G7).
  - The 005 contract rows N1–N16 and T4 are explicitly superseded by
    [home-polish-contract.md](./contracts/home-polish-contract.md), so goldens are re-recorded
    on purpose.
  - The layout format is versioned (v2) with a non-destructive downgrade path.
- **Gate result**: PASS before research and after design. No complexity violations.

## Project Structure

### Documentation (this feature)

```text
specs/006-home-grid-polish/
├── plan.md                          # This file
├── research.md                      # Phase 0 (R1–R9)
├── data-model.md                    # Phase 1
├── quickstart.md                    # Phase 1
├── contracts/
│   └── home-polish-contract.md      # Phase 1: G1–G8, IC1–IC6, D1–D4, F1–F7, L1–L5, R1–R5
├── checklists/requirements.md
└── tasks.md                         # Phase 2 (/speckit-tasks; not created here)
```

### Source Code (repository root)

```text
scripts/
├── record-launches.sh                      # NEW: 30 launches + 30 returns, frame sheets and tally
└── generate-launch-pivots.sh               # NEW (only if spike picks S3): 9×20 res/anim/launch_zoom_cXX_rYY.xml

app/src/main/kotlin/dev/klarheit/launcher/
├── MainActivity.kt                         # onWindowFocusChanged → onLauncherVisible(size); onConfigurationChanged
├── layout/
│   ├── CellIndex.kt                        # ROWS = 5 (PAGE_CELLS = 20)
│   ├── LayoutSnapshot.kt                   # CURRENT_VERSION = 2, v1 identity migration
│   └── LayoutEngine.kt                     # keep 1-app folders; folder→dock, folder→app, folder→folder; removeFromFolder
├── platform/
│   ├── AppLauncher.kt                      # delegates options to LaunchAnimator; direct startActivity path for own-profile apps
│   ├── LaunchAnimator.kt                   # NEW: strategy chain S1–S3 (Activity from the tile's view)
│   └── MotionSettings.kt                   # NEW: interface; system impl reads animator + transition scale fresh
└── ui/
    ├── components/
    │   ├── IosGridMetrics.kt               # sideInset, 5-row caps, 0.164 label ratio, bigger dots / smaller gap
    │   ├── IconChrome.kt                   # NEW: shadow + glass rim + press animation modifier
    │   ├── GlossyOverlay.kt                # alpha parameter
    │   ├── AppIcon.kt (incl. MissingAppIcon) / FolderIcon.kt   # apply iconChrome, report press state
    ├── home/
    │   ├── HomeDropResolver.kt             # NEW: pointer → page/cell/dock, shared by grid and folder
    │   ├── HomeSurface.kt                  # uses resolver; reports it via onDropResolverChanged
    │   ├── ReturnZoomOverlay.kt            # NEW: shrink/fade card
    │   ├── PageGrid.kt                     # dock icon x from sideInset; no clipping of shadows
    │   ├── PageDots.kt                     # Canvas beads
    │   ├── DragGhost.kt                    # drop shadowElevation; chrome comes from AppIcon/FolderIcon
    │   ├── IconContextMenu.kt              # "Remove from Folder" when in a folder
    │   ├── HomeScreen.kt                   # keep FolderOverlay composed during folder drags; wire menu; hosts ReturnZoomOverlay on top
    │   ├── HomeViewModel.kt / HomeUiState.kt / DragState.kt   # LaunchRecord, ReturnAnimation, open_folder, leftFolder
    └── folder/
        ├── FolderOverlay.kt                # no close on launch; fade out when drag leaves panel
        └── FolderGrid.kt                   # real slotGestures callbacks

app/src/test/kotlin/dev/klarheit/launcher/
├── layout/LayoutEngineFolderOutTest.kt     # NEW: data-model engine table, 1-app folder kept
├── layout/LayoutSnapshotTest.kt            # v1 → v2 identity, cells 16–19
├── ui/IosGridMetricsTest.kt                # G1–G7
├── ui/home/ReturnAnimationDecisionTest.kt  # NEW: shrink/fade validity rule
└── ui/HomeGridScreenshotTest.kt …          # goldens: 5 rows, chrome, pressed, beads

app/src/androidTest/kotlin/dev/klarheit/launcher/
├── FolderDragOutTest.kt                    # NEW
└── TapLaunchTest.kt                        # folder stays open; LaunchAnimator used
```

**Structure Decision**: Keep the single `:app` module. Pure logic (engine, drop resolution, return
decision, launch strategy choice) lives in plain classes for Robolectric-free unit tests.
Drawing lives in `ui/components`.

## Phase Outputs

- **Phase 0**: [research.md](./research.md). All unknowns are resolved, except the launch
  strategy, which is **decided by a first-task spike** with a fixed decision rule and fallback (R1).
- **Phase 1**: [data-model.md](./data-model.md),
  [contracts/home-polish-contract.md](./contracts/home-polish-contract.md) and
  [quickstart.md](./quickstart.md).
- **Post-design constitution re-check**: PASS.

## Risks

| Risk | Mitigation |
|---|---|
| None of S1–S3 is honoured on Android 17 | The spec accepts system animations (Edge Cases, SC-003). Report the recording to the user. The return card still gives the iOS feel on the way back. |
| The return card looks detached from the system's go-home animation | Start it on the first focused frame, and tune the duration on device. The fade path covers the uncertain cases. |
| The folder overlay hidden but composed still intercepts touches | Contract F2: once hidden, the scrim and panel stop hit-testing (only the dragged icon's gesture node stays alive). Covered by `FolderDragOutTest`. |
| Shadows clipped by pager or page bounds in the outer columns | Contract IC6 plus golden at 360 dp width |
| Downgrade wipes a 5-row layout | Snapshot v2 makes an older build read-only (R6) |
| Device tests touch the real layout | `device-data-guard.sh` around every run, leave the APK installed |

## Complexity Tracking

No constitution violations to justify.
