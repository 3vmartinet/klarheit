---

description: "Task list for 006 Home Grid Polish, Zoom Launch and Folder Drag-Out"
---

# Tasks: Home Grid Polish, Zoom Launch and Folder Drag-Out

**Input**: Design documents from `/specs/006-home-grid-polish/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/home-polish-contract.md, quickstart.md

**Tests**: Included. The spec's success criteria (SC-001–SC-009), the contract rows and the quickstart name the tests explicitly.

**Organization**: Tasks are grouped by user story so each story can be built and verified on its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: The user story the task belongs to (US1–US5)

## Path Conventions

- Main code is in `app/src/main/kotlin/dev/klarheit/launcher/` and resources in
  `app/src/main/res/`. Unit tests are in `app/src/test/kotlin/dev/klarheit/launcher/` and
  instrumented tests in `app/src/androidTest/kotlin/dev/klarheit/launcher/`. Every task spells the
  full path out.
- Run Gradle with JDK 21 (`JAVA_HOME=~/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`)
  and wrap every run in `timeout`:
  - unit tests: about 4–6 min, hard cap 900 s;
  - connected tests: about 3–5 min, hard cap 720 s.
- Every new parameter added to an existing composable or ViewModel (`HomeSurface`, `FolderOverlay`, `FolderGrid`, `PageGrid`, `DockRow`, `AppIcon`, `HomeActions`, `HomeViewModel`) gets a no-op or neutral default. Then existing callers compile unchanged, including the direct `FolderOverlay` calls in `IconSwipePagingTest.kt:315–322, 485–492` and `HomeGridScreenshotTest.kt:274–279`. Every task that adds one keeps `IconSwipePagingTest` and `HomeGridScreenshotTest` green.
- The Pixel 10 is the user's daily launcher. Every device step:
  - runs between `scripts/device-data-guard.sh backup` and `restore`;
  - passes `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` to connected runs;
  - never runs `pm clear` or the full benchmark (research.md §R9).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Baseline before any change

- [X] T001 Record the baseline by running `timeout 900 ./gradlew :app:assembleDebug :app:testDebugUnitTest --console=plain` (configured by `app/build.gradle.kts`) with JDK 21. Note the result in `specs/006-home-grid-polish/quickstart.md` §1. The only expected pre-existing failure is the flaky `HomeViewModelLaunchTest › first launch initializes dock with preferred dock apps`
- [X] T002 [P] Check the data guard on the current build: run `scripts/device-data-guard.sh backup`, confirm `tar tf build/device-guard/klarheit-data.tar` lists `files/datastore/layout.preferences_pb`, then run `scripts/device-data-guard.sh restore` and confirm the home screen is unchanged with an `adb exec-out screencap` saved to `build/006/baseline_home.png`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Plumbing that more than one story needs

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [X] T003 Add `alpha: Float = 1f` to `GlossyOverlay` (applied to every drawn path) in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/GlossyOverlay.kt`. US3 dims it when pressed, and US1 and US2 tiles reuse it unchanged
- [X] T004 Expose the press state from `AppIcon` and `FolderIcon`. Feed the existing `slotGestures(onPress, onPressEnd)` callbacks into one `IconPressState` (Raised/Pressed, data-model.md `IconPressState`) held per tile. Files: `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt`. There is no visual change yet; the 005 scrim keeps reading the same state

**Checkpoint**: The build is green and nothing looks different. User stories can start.

---

## Phase 3: User Story 1 - Move an App Out of a Folder (Priority: P1) 🎯 MVP

**Goal**: Apps leave a folder by dragging past its edge, or through "Remove from Folder". Drops follow the home-grid rules, and a one-app folder stays.

**Independent Test**: Put three apps in a folder. Drag one to a home page, one to another page and one into the dock. Check each placement and that the folder updates, then restart and check again (spec US1).

### Tests for User Story 1

- [X] T005 [P] [US1] Write `app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEngineFolderOutTest.kt`, covering every row of the data-model.md "Engine operations" table:
  - folder → empty cell;
  - folder → dock (empty and taken);
  - folder → app (a new folder);
  - folder → other folder;
  - folder → own cell (no-op);
  - `removeFromFolder` with a free cell and with all pages full (adds a page);
  - the data-model.md `Folder` rule: 1 app left keeps the folder, 0 removes it, for drag-out, Remove from Folder and `removeApp`;
  - I1/I2 validity after each.

  The tests must fail first
- [X] T006 [P] [US1] Write `app/src/androidTest/kotlin/dev/klarheit/launcher/FolderDragOutTest.kt` with a fake `AppLauncher` and an in-memory `LayoutRepository` (never the real store). It covers:
  - hold-and-move inside an open folder starts a drag without changing edit mode, and hold-and-release opens the menu (contract F1);
  - no home paging while the finger is inside the panel, even near a screen edge (F3);
  - leaving the panel by more than 24 dp hides the overlay and stops it hit-testing (F2);
  - a drop on a free cell, edge-dwell to page 2, a drop on the dock, and a drop on an app (F3, F4);
  - a cancel returns the app to the folder with the overlay visible again (F5);
  - "Remove from Folder" (F6);
  - a 50-iteration loop that cycles drag-outs over cell, other page, dock, onto-app and onto-folder targets and then checks every app appears exactly once, including after reloading the in-memory store (SC-002).

### Implementation for User Story 1

- [X] T007 [US1] Change `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt` per research.md §R4.3 and the data-model.md `Folder` rule:
  - add `folderPage` to `SlotLocation.InsideFolder` (data-model.md `DragState.source`) and make `itemAt` read that page, here and in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`;
  - `moveOutOfFolder` and `removeApp` keep a folder with 1 app and remove it only at 0;
  - add `moveFromFolderToDock`, `moveBetweenFolders` and `removeFromFolder` (via `placeInFirstFreeCell`);
  - extend `createFolder` to accept an `InsideFolder` source, with the target on a page or in the dock;
  - in `move()`, check every `InsideFolder` source **before** the App→App and App→Folder branches (`setItem(InsideFolder)` is a no-op, so the current order duplicates the app and fails I1); a drop on the source folder itself is a no-op.

  T005 must pass
- [X] T008 [P] [US1] Extract the pointer → (page, cell, dock slot) mapping and `resolveDropTarget` from `HomeSurface` into `HomeDropResolver`, in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeDropResolver.kt`. It is a plain class built from `IosGridMetrics`, the grid origin, the RTL flag and the current page, and is hoisted in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`: `HomeSurface` builds it from its metrics and origin and reports it through a new `onDropResolverChanged: (HomeDropResolver) -> Unit = {}` parameter. T011's folder-drag ghost uses the same resolver for its metrics and origin. Update `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` to use it, with no behaviour change. `IconSwipePagingTest` and `DragInteractionTest` stay green
- [X] T009 [US1] Add `leftFolder: Boolean` (data-model.md `DragState.leftFolder`) to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DragState.kt`. Allow `DragState.source` to be `SlotLocation.InsideFolder` (data-model.md `DragState.source`). Add `onFolderDragExit()` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`; when a folder drag ends, it clears `openFolderId` only after a successful move. Also add `onRemoveFromFolder(folderId, app)` calling `LayoutEngine.removeFromFolder`
- [X] T010 [US1] Replace the empty drag lambdas with real `slotGestures` callbacks in `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt`. Use `onLongPress` → the app's menu, `onDragStart` → `onDragStart(ItemRef.App, SlotLocation.InsideFolder(folderId, folderPage, cell), pointer)` without touching edit mode (`onEditModeChanged(true)` clears an active drag), and `onDrag`/`onDragEnd` → `HomeDropResolver`, with no drop target while `DragState.leftFolder` is false (contract F1, F3). Draw the source cell at α 0 during its drag; never remove it from composition, since that ends its gesture. Thread the callbacks through `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderOverlay.kt`
- [X] T011 [US1] In `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderOverlay.kt`, track the panel bounds. When the pointer leaves the bounds inflated by 24 dp, call `onFolderDragExit`, animate the scrim and panel to α 0 over 150 ms (0 ms under reduced motion) and disable their hit-testing (contract F2). Show them again when a cancel or refusal leaves the folder open (F5). In `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`, keep `FolderOverlay` composed while `state.drag?.source is SlotLocation.InsideFolder`, even after `openFolderId` clears. Draw the `DragGhost` for folder-source drags in `HomeScreen.kt` above the overlay, using the metrics and origin hoisted with `HomeDropResolver` (T008); in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` keep the ghost for other drags, and gate edge-dwell paging on `drag.source !is SlotLocation.InsideFolder || drag.leftFolder`. Disable the overlay's `BackHandler` while hidden; Back during a folder drag calls `onDragCancel`. `DragInteractionTest` must stay green
- [X] T012 [US1] Make the menu state in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` carry `(app, folderId?)`. Add a `Remove from Folder` entry to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/IconContextMenu.kt`, shown only when `folderId` is set (contract F6), wired to `viewModel.onRemoveFromFolder`, with a TalkBack label that names the folder. Make `locationOf()` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt` also return `SlotLocation.InsideFolder`, so "Move icon" from a folder moves the app out to the chosen cell through `onMove` (today it silently does nothing). Test that case in the JVM `app/src/test/kotlin/dev/klarheit/launcher/ui/home/TapLaunchTest.kt`, which already builds `HomeViewModel` with folder `f-tap` (`AccessibleMoveTest` renders only `MoveIconDialog`): `locationOf` an app in the folder returns `InsideFolder`, and `onMove` places it on the chosen cell
- [X] T041 [P] [US1] Update the existing tests that expect a one-app folder to turn back into its app: `app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEngineMoveTest.kt` (around line 157) and `app/src/test/kotlin/dev/klarheit/launcher/layout/ReconciliationTest.kt` (around line 54), to the data-model.md `Folder` rule (kept at 1, removed at 0)
- [X] T013 [US1] Run T005 and T006 (connected run inside the data guard, see Path Conventions) plus `LayoutEngineMoveTest` and `ReconciliationTest` (as updated by T041), `DragInteractionTest` and `AccessibleMoveTest`. Time one drag-out from opening the folder to the drop: under 5 s (SC-001). Confirm the 50-iteration drag-out loop of T006 ends with no app lost or duplicated (SC-002). Fix failures in the files above until all are green, and confirm persistence across a launcher restart (`am force-stop` + Home) on device (FR-007)

**Checkpoint**: US1 is fully functional and testable on its own (the MVP).

---

## Phase 4: User Story 2 - Zoom Launch from the Icon (Priority: P2)

**Goal**: Apps open by growing out of the icon centre, and on return shrink back into it (or fade out). Folders stay open across a launch.

**Independent Test**: Record launches and returns at high frame rate from the grid, the dock and a folder, including near-edge icons and a moved icon (spec US2).

### Tests for User Story 2

- [X] T014 [P] [US2] Write `app/src/test/kotlin/dev/klarheit/launcher/ui/home/ReturnAnimationDecisionTest.kt` for the research.md §R2 validity rule. Use `LaunchRecord` from data-model.md (`LaunchRecord.origin`, `LaunchRecord.launchedAtElapsedMs` stale at 30 min, passing `nowElapsedMs` explicitly) against the pure `decideReturn` function of research.md §R2, and assert `ReturnAnimation` results (data-model.md `ReturnAnimation`):
  - same page → Shrink;
  - other page → Fade;
  - app moved or removed → Fade;
  - folder origin with the folder open → Shrink;
  - folder closed or deleted → Fade;
  - stale → Fade;
  - no record (incl. apps the launcher did not open) → None;
  - an unrelated layout change (another app installed) still → Shrink;
  - `boundsStale` set, or a different `windowSizePx` → Fade (data-model.md `LaunchRecord.boundsStale`, `LaunchRecord.windowSizePx`).

  Add to `app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelLaunchTest.kt`: the record is consumed exactly once by `onLauncherVisible()`, and `onConfigurationChanged()` before it yields Fade.
- [X] T015 [P] [US2] Extend the tap tests in `app/src/androidTest/kotlin/dev/klarheit/launcher/TapLaunchTest.kt` and `app/src/test/kotlin/dev/klarheit/launcher/ui/home/TapLaunchTest.kt`:
  - in `app/src/androidTest/kotlin/dev/klarheit/launcher/TapLaunchTest.kt` (renders `HomeSurface` only): the launch callback still fires synchronously on tap-up with the tile bounds (contract L3);
  - in the JVM `app/src/test/kotlin/dev/klarheit/launcher/ui/home/TapLaunchTest.kt` (already builds `HomeScreen` + `HomeViewModel`): `LaunchAnimator.options(source, strategy, fakeMotion)` called directly on a `LaunchSource` captured from the `RecordingLauncher`, with a fake `MotionSettings` reporting scale 0, returns null (L4; the fake launcher bypasses `LaunchAnimator`, so this is not asserted through the ViewModel); a launch from a folder leaves the folder open (L5, FR-011c).

### Implementation for User Story 2

- [X] T016 [US2] **Spike, decides research.md §R1.** Create `app/src/main/kotlin/dev/klarheit/launcher/platform/LaunchAnimator.kt` with strategies S1 (direct `Activity.startActivity` + `makeScaleUpAnimation`), S2 (`makeClipRevealAnimation`) and S3 (`makeCustomAnimation` with pivot resources), plus a debug-only strategy override: an extra on a debug-only broadcast receiver (`adb shell am broadcast -a dev.klarheit.launcher.DEBUG_LAUNCH_STRATEGY --es s S1`), registered only when `BuildConfig.DEBUG` with `ContextCompat.registerReceiver(context, receiver, IntentFilter(...), ContextCompat.RECEIVER_EXPORTED)` (exported so the shell can reach it; targetSdk 36 requires the flag) (no hidden `SystemProperties` API). Build and install the debug APK inside the data guard. Record a launch of *Settings* and of one third-party app for each strategy (`screenrecord` + `ffmpeg` at 60 fps, as in research.md §R1). Write the frame evidence and the winning strategy into a new "Spike result" section of `specs/006-home-grid-polish/research.md` §R1. S3 needs T017 first if S1 and S2 fail
- [X] T017 [P] [US2] Create `scripts/generate-launch-pivots.sh`. It writes 180 files `app/src/main/res/anim/launch_zoom_cXX_rYY.xml` (a 9 × 20 pivot grid with `scale` 0.18 → 1 at `pivotX/pivotY` set to the cell-centre percentages, plus `alpha` 0 → 1 over the first 40%, 300 ms, `fast_out_slow_in`) and one `launch_zoom_exit_hold.xml`. Run the script, check the APK grows by less than 100 KB, and delete the generated resources again if T016 picks S1 or S2
- [X] T018 [US2] Make the chosen strategy the default in `app/src/main/kotlin/dev/klarheit/launcher/platform/LaunchAnimator.kt`, and route `app/src/main/kotlin/dev/klarheit/launcher/platform/AppLauncher.kt` through it:
  - own-profile apps use the direct activity start from the `Activity` unwrapped from `source.view.context` (`ContextWrapper` chain), with a `MAIN`/`LAUNCHER` intent and `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_RESET_TASK_IF_NEEDED`; when `source` is null or no `Activity` is found, fall back to `LauncherApps.startMainActivity`;
  - work-profile apps keep `LauncherApps.startMainActivity` with the same options;
  - add `app/src/main/kotlin/dev/klarheit/launcher/platform/MotionSettings.kt`, an interface (`animationsOff(): Boolean`) whose system implementation reads `Settings.Global.ANIMATOR_DURATION_SCALE` and `TRANSITION_ANIMATION_SCALE` each time it is asked (not cached). Add `val motionSettings` to `app/src/main/kotlin/dev/klarheit/launcher/di/AppContainer.kt` and pass it to `LauncherAppsAppLauncher` / `LaunchAnimator`. Add a `motionSettings: MotionSettings = MotionSettings { false }` parameter ("animations on"; the ViewModel has no `Context` to build the system one) to the `HomeViewModel` constructor and to `HomeViewModel.factory`, with `AppContainer` passing the real `SystemMotionSettings(contentResolver)` through the factory (`app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`), passed from `app/src/main/kotlin/dev/klarheit/launcher/MainActivity.kt`. Existing named-argument constructions in tests keep compiling, and tests use a fake instead of flipping the phone's global settings;
  - keep option building in a side-effect-free, Robolectric-testable `LaunchAnimator.options(source, strategy, motion): ActivityOptions?` (S1/S2 need `source.view`), returning null when `animationsOff()` (contract L1, L2, L4);
  - pick the nearest pivot from the icon centre when on S3.
- [X] T019 [US2] In `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderOverlay.kt`, remove the `onClose()` that follows a launch (research.md §R3). In `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`, save `openFolderId` to `SavedStateHandle["open_folder"]` and the shown folder page to `SavedStateHandle["open_folder_page"]`, and restore both (data-model.md `HomeUiState.openFolderId`, `HomeUiState.openFolderPage`). In `publish()`, skip the unknown-folder prune and the `currentPage` coercion until `layoutKnown` is true; today they run against the empty initial layout and wipe the restored values after process death. Add a `HomeViewModelLaunchTest` case for restoring an open folder from `SavedStateHandle`; `FolderOverlay`'s pager starts at and reports to that page. Update the FolderOverlay KDoc that claims folders close on launch
- [X] T020 [US2] Add the `LaunchOrigin`, `LaunchRecord` and `ReturnAnimation` types in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeUiState.kt`:
  - `LaunchOrigin` per data-model.md `LaunchOrigin` (Page/Dock/InFolder);
  - `LaunchRecord` with fields per data-model.md `LaunchRecord.app`, `LaunchRecord.origin`, `LaunchRecord.iconBoundsInWindow`, `LaunchRecord.iconColor` and `LaunchRecord.launchedAtElapsedMs`;
  - `decideReturn(...)` as a pure top-level function (research.md §R2);
  - `ReturnAnimation` per data-model.md `ReturnAnimation`, added to `HomeUiState` (data-model.md `HomeUiState.returnAnimation`).

  In `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`:
  - `onAppTap(app, source, uptime, origin: LaunchOrigin? = null, iconColor: Int? = null)` stores the record on `LaunchResult.Success` (defaults keep old callers compiling; no record without an origin);
  - `onLauncherVisible(windowSizePx)` consumes the record once through `decideReturn`;
  - `onConfigurationChanged()` downgrades the record to Fade.

  Wire origin and colour end to end. Each new parameter has a default, so existing tests compile unchanged.
  - **AppIcon**: in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt`, add `onClickWithColor: ((Rect, Long, Int?) -> Unit)? = null`. When it is set, both the gesture tap path and the TalkBack semantics `onClick` action (today both call `onClick` directly) sample the average colour of the tile's already-loaded `ImageBitmap` (data-model.md `LaunchRecord.iconColor`) and calls it instead of `onClick`. `onClick`'s type stays `(Rect, Long) -> Unit`, so `DragGhost.kt:68` is untouched.
  - **HomeActions**: keep `HomeActions.onTapApp`'s 3-argument type, so the roughly 20 test lambdas (`IconSwipePagingTest`, `HomeGridScreenshotTest`, `TapLaunchTest`, `DragInteractionTest`, `HomePagingTest`) still compile. Add `onTapAppFrom: (InstalledApp, Rect, Long, LaunchOrigin, Int?) -> Unit` to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeActions.kt`, defaulting to forward to `onTapApp`.
  - **Production wiring** in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`: `{ app, bounds, uptime, origin, color -> viewModel.onAppTap(app, LaunchSource(rootView, bounds), uptime, origin, color) }`.
  - **Layers**: `PageGrid` and `DockRow` (`app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt`), `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderOverlay.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt` each gain an `onTapAppFrom` parameter that defaults to forwarding to its existing `onTapApp`. That keeps `HomeGridScreenshotTest.kt:274–279` and `IconSwipePagingTest.kt:315–320, 485–490` compiling. Each layer passes it down explicitly:
    - `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` passes `actions.onTapAppFrom` to `PageGrid` and `DockRow` (lines 195 and 267);
    - `HomeScreen.kt` passes the production lambda to `FolderOverlay`;
    - `FolderOverlay` passes it to `FolderGrid`;
    - `PageGrid`, `DockRow` and `FolderGrid` build the `LaunchOrigin` for each tile and use `AppIcon.onClickWithColor`.

    Without this, every tap takes the default path and no launch record is created.
  - **Record**: store `windowSizePx` in the record from `source.view.width/height` at tap time (data-model.md `LaunchRecord.windowSizePx`). `onLauncherVisible(windowSizePx: IntSize)` receives the current size, and `onConfigurationChanged()` sets `boundsStale` (data-model.md `LaunchRecord.boundsStale`). Expose `@VisibleForTesting internal val pendingLaunch: LaunchRecord?` on `HomeViewModel`, and add a JVM check to `app/src/test/kotlin/dev/klarheit/launcher/ui/home/TapLaunchTest.kt` that a tap on a grid, dock and folder icon produces a `pendingLaunch` with the matching origin. T014 must pass
- [X] T021 [US2] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/ReturnZoomOverlay.kt`, a draw-only overlay that never blocks touches (contract R1–R5):
  - **Shrink**: a full-window rounded card in `iconColor` with the icon centred, animating bounds to `iconBoundsInWindow` and the corner radius 0 → squircle radius over 300 ms, `FastOutSlowIn`;
  - **Fade**: α 1 → 0 at full size over 200 ms;
  - nothing when `MotionSettings` (T018) reports animator or transition scale 0, read in `onLauncherVisible` (contract R4).

  Host it at the top of `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`, above `FolderOverlay`. Call `viewModel.onLauncherVisible(IntSize(window.decorView.width, window.decorView.height))` from `onWindowFocusChanged(true)` and `viewModel.onConfigurationChanged()` from `onConfigurationChanged` in `app/src/main/kotlin/dev/klarheit/launcher/MainActivity.kt`
- [X] T022 [US2] Run T014 and T015, then record on device inside the data guard (`specs/006-home-grid-polish/quickstart.md` §3). Check:
  - launches from grid corners, the dock and a folder;
  - returns that shrink into the same icon, and the folder still open;
  - a fade when the stored bounds are stale: rotate while the app is in front (`adb shell settings put system accelerometer_rotation 0` then `adb shell settings put system user_rotation 1`, with rotation restored by the data guard), which goes through T020's `onConfigurationChanged()` downgrade; log the order of `onConfigurationChanged` and `onWindowFocusChanged(true)`; either order must yield Fade, through `boundsStale` or the `windowSizePx` comparison in `decideReturn`. The moved-icon fade is covered by T014;
  - no edge slide when S1–S3 is active (SC-003, SC-003a).

  Create `scripts/record-launches.sh` for the counted runs: it loops 30 launches and 30 returns over a list of icon centres from `uiautomator dump` (grid corners, dock, folder, plus 5 with a rotation while the app is in front), records each with `screenrecord`, extracts the first 8 transition frames with `ffmpeg`, and writes one tally line per run (`launch|return, origin, centred?, slide?, shrink|fade`) to `build/006/launch_tally.txt`. Save the frame sheets to `build/006/launch_*.png` and fix issues in T018–T021 files

**Checkpoint**: US1 and US2 both work on their own.

---

## Phase 5: User Story 3 - Floating Glass-Edged Icons with a Visible Press (Priority: P3)

**Goal**: Every tile has a liquid-glass rim and a deep drop shadow, and visibly sinks when pressed.

**Independent Test**: Screenshots of grid, dock, folder and in-folder tiles on all three backgrounds, idle and pressed (spec US3).

### Tests for User Story 3

- [X] T023 [P] [US3] Add Roborazzi cases to `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt`:
  - a raised tile and a pressed tile (pressed through `performTouchInput { down(center) }`, then captured before `up`; data-model.md `IconPressState`) on Black, iOS 6 and iOS 4;
  - an outer-column tile at 360 dp width proving the shadow is not clipped (contract IC6).

  Add a unit check that hit bounds are equal with and without the chrome.

### Implementation for User Story 3

- [X] T024 [US3] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconChrome.kt`, with `@Composable rememberIconChrome(pressState, reducedMotion): IconChromeState` and `Modifier.iconChrome(iconEdgePx, state)`. It draws:
  - the shadow in `drawBehind`: a squircle with `Paint.setShadowLayer`, a cached `Paint` per size, raised and pressed values per contract IC3/IC4, drawn after `clipPath(squircle, ClipOp.Difference)` so the black fill never shows through translucent tiles (research.md §R7);
  - the rim in `drawWithContent`: a sweep-gradient stroke per IC1/IC2, never mirrored under RTL.

  `rememberIconChrome` animates the press with `animateFloatAsState`, 60 ms in and 160 ms out (IC5), and exposes `state.glossAlpha` (1 → 0.5) for `GlossyOverlay` (T003)
- [X] T025 [US3] Apply `rememberIconChrome` + `iconChrome` (and, on app tiles only, `GlossyOverlay(alpha = state.glossAlpha)`) in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt`, `app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt` and the placeholder tile `MissingAppIcon` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt`. Put `iconChrome` **before** `.clip(IosSquircle)` in each modifier chain (after it, the shadow is clipped away), and set `compositingStrategy = CompositingStrategy.ModulateAlpha` in the existing `graphicsLayer`, so the suspended-app alpha 0.4 does not clip the shadow to the layer bounds. Folder tiles have no gloss, so pressing dims only their shadow and rim. Their 3 × 3 preview mini-tiles get no chrome, and `MissingAppIcon` always uses `Raised`. Add a golden for a suspended app and a placeholder, checking that the tile is not darkened. Keep the 005 pressed scrim at α 0.35 (contract IC4, clarification Q1)
- [X] T026 [US3] Remove `shadowElevation = 12.dp` from `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DragGhost.kt`. The ghost renders `AppIcon` and `FolderIcon`, which draw the raised chrome themselves after T025, so adding `iconChrome` here would draw it twice
- [X] T027 [US3] Remove any clipping that would cut the shadows: check cell boxes and the dock row in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt`, the shelf reflections in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockShelf.kt` (the reflection source must stay the bare icon, not the shadow), and `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt` (contract IC6)
- [X] T028 [US3] Re-record **all** goldens in `app/src/test/screenshots/` once, on purpose: the chrome changes every tile, so the T023 cases and every existing `HomeGridScreenshotTest` and `ResponsiveLayoutScreenshotTest` image change. Review the diffs on all three backgrounds, then run `verifyRoborazziDebug`. Take pressed and idle screenshots on device inside the data guard (`input motionevent DOWN/UP`, quickstart.md §4) to `build/006/press_*.png` (SC-006, SC-007)

**Checkpoint**: US1–US3 work on their own.

---

## Phase 6: User Story 4 - Five-Row Grid with Wider Margins (Priority: P4)

**Goal**: 5 × 4 pages, side margins of 1.5×, slightly smaller icons and labels, with existing layouts unchanged.

**Independent Test**: Before/after screenshots with the same layout. Measure margins, icon edges, gaps and label size, and check that positions are kept (spec US4).

### Tests for User Story 4

- [X] T029 [P] [US4] Rewrite `app/src/test/kotlin/dev/klarheit/launcher/ui/IosGridMetricsTest.kt` for contract G1–G7:
  - `ROWS == 5` and `PAGE_CELLS == 20` (replacing the 4/16 asserts at lines 29–30), and hit-testing for cells 0–19;
  - 411 × 870 dp: margin = 1.5 × 0.14375 × W/4 ± 1 px, icon −3.9 ± 0.5%, label 0.164 × icon, equal portrait gaps, 5 rows plus dots plus dock fit;
  - 360 × 740 dp and 915 × 393 dp landscape (row gap = top gap ≤ column gap);
  - font scale 2.0 with no overlap;
  - grid-to-dock column alignment with the inset;
  - `dockSlotAt` and `cellAt` at slot boundaries and within `sideInset` of each edge (contract G9);
  - in landscape, the margin equals the old margin plus `sideInset` (FR-019).
- [X] T030 [P] [US4] Extend `app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutSnapshotTest.kt`:
  - a v1 document decodes with every (page, cell) unchanged and `migrated = true` (data-model.md `LayoutSnapshot.version`);
  - cells 16–19 are accepted (data-model.md `HomePage.cells`, `HomePage.pinnedGaps`);
  - a v3 document yields `NewerVersion`;
  - `initialise` and `appendNewApp` fill 20 per page.

### Implementation for User Story 4

- [X] T031 [US4] Set `ROWS = 5` in `app/src/main/kotlin/dev/klarheit/launcher/layout/CellIndex.kt` (data-model.md `HomePage.cells`, `HomePage.pinnedGaps` range now `0 until 20`). Raise `CURRENT_VERSION` to 2 in `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutSnapshot.kt` (data-model.md `LayoutSnapshot.version`), with v1 decoded unchanged and re-saved as v2 (research.md §R6, contract G8)
- [X] T032 [US4] Update `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt` per research.md §R5 and contract G2–G7:
  - `sideInset = 0.0194 × W`;
  - `columnPitch = dockCellWidth = (W − 2·sideInset) / 4`;
  - `gridLeft = sideInset`;
  - `dockCellLeft(slot) = sideInset + physical × pitch`;
  - `iconCap` and `equalCap` per contract G3: every hard-coded `5` becomes `ROWS + 1`, and `4f * columnPitch` becomes `ROWS * columnPitch`;
  - `cellAt` and `dockSlotAt` subtract `sideInset` first (contract G9);
  - `LABEL_FONT_RATIO = 0.164`.

  Update the KDoc reference to the 006 contract
- [X] T033 [US4] Check the consumers for 4-row assumptions and fix them: `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` (dock icon x from `dockIconLeft`), `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockShelf.kt` (the shelf stays full width; reflections follow the new icon x) and `app/src/main/kotlin/dev/klarheit/launcher/ui/home/MoveIconDialog.kt` (5 rows of radio cells fit on a 360 dp screen)
- [X] T042 [P] [US4] Update the existing tests that hard-code 16 cells or the 0.178 ratio: `app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEnginePackTest.kt` (`initialise` docks the first 4 apps: lines 19–31 use 24 apps filling cells `0 until PAGE_CELLS`; lines 35–43 use 25 apps to start page two; lines 47–56 use 34 apps for pages of 20 + 10; lines 72–74 use 26 apps for 20 + 2), `app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEngineMoveTest.kt:229–239` (the rejected out-of-range move becomes `moveWithinPage(moved, 0, 19, 20)`), `app/src/test/kotlin/dev/klarheit/launcher/layout/ReconciliationTest.kt:130–136` (use `apps(24)` plus `app(24)` so the new app still starts page two), `app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutSnapshotTest.kt:58–78` (the newer-version and migration tests replace `"version":1`, which no longer appears once T031 writes version 2; replace `"version":${LayoutSnapshot.CURRENT_VERSION}` instead), `:86–87` (96 grid apps now make 5 pages of 20, 20, 20, 20, 16) and `:92–114` (cell 16 is now valid; use 20 as the out-of-range cell), `app/src/androidTest/kotlin/dev/klarheit/launcher/HomePagingTest.kt:97–106` (with 4 apps docked, 24 apps fit one page with no dots and 25 apps start page 2 with 20 + 1 cells; rename the test values accordingly), and `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt:211` (`0.164` × the new pitch)
- [X] T034 [US4] Run T029, T030 and T042. Re-record the grid goldens in `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt` and `app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt` once, on purpose. Install on device inside the data guard and compare `build/006/baseline_home.png` (T002) with a new `build/006/home_5rows.png`: every icon keeps its row and column, row 5 is empty, and the margins measure 1.5× (SC-004, SC-005)

**Checkpoint**: US1–US4 work on their own.

---

## Phase 7: User Story 5 - Larger Page Dots with Depth (Priority: P5)

**Goal**: Bigger, closer, raised-bead page dots.

**Independent Test**: Screenshots with 2, 5 and the maximum number of pages on each background (spec US5).

- [X] T035 [P] [US5] In `app/src/test/kotlin/dev/klarheit/launcher/ui/IosGridMetricsTest.kt`, replace the existing `m12 dots…` test (its 7.07 / 13.76 values and 31-page compaction) with: the diameter is `0.0225 × W` and the gap `0.028 × W` (contract D1, D2), and compaction still fits 20 pages at 360 dp (FR-025). Add a Roborazzi case for 2 and 9 pages on Black and iOS 6 to `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt`
- [X] T036 [US5] Set `dotDiameter = 0.0225f × gridWidth` and `dotSpacing = 0.028f × gridWidth` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt`. Redraw the dots as raised beads in a `Canvas` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageDots.kt` per contract D3/D4 and research.md §R8, keeping the semantics (`Page x of n`)
- [X] T037 [US5] Record the T035 goldens and re-record **all** goldens in `app/src/test/screenshots/` once, on purpose. `dotDiameter` also feeds `iconCap`, `equalCap` and the row gap, so landscape images without dots change too. Review them, run `verifyRoborazziDebug`, take a device screenshot inside the data guard to `build/006/dots.png` and measure the size and gap within 5 percentage points. Show the dot crops next to the 005 dots to the user and record whether they read as three-dimensional (SC-008)

**Checkpoint**: All stories are complete.

---

## Phase 8: Polish & Cross-Cutting Concerns

- [X] T038 [P] Mark rows N1–N16 and T4 as superseded by `specs/006-home-grid-polish/contracts/home-polish-contract.md` in `specs/005-classic-ios-home-refresh/contracts/home-refresh-contract.md` (a header note only)
- [X] T039 [P] Run a TalkBack and RTL pass on device inside the data guard (`settings put secure enabled_accessibility_services` saved and restored by hand around the run, not covered by the guard). Check that Remove from Folder is announced, that RTL mirrors margins and drag-out but keeps the lighting, and that 200% font scale gives no overlap. Note the results in `specs/006-home-grid-polish/quickstart.md` §4
- [X] T040 Run the full quickstart (`specs/006-home-grid-polish/quickstart.md` §1–§4), including `:app:checkNoWidgetSupport` and `verifyRoborazziDebug`. Confirm zero regressions apart from the intentional goldens (SC-009), then run `scripts/device-data-guard.sh restore` a final time and confirm the user's layout and home role

---

## Requirements Coverage

| Requirement | Tasks |
|---|---|
| FR-001 | T006, T010, T011 |
| FR-002 | T005, T006, T007, T008, T010 |
| FR-003 | T006, T010 |
| FR-004 | T005, T006, T007, T011 |
| FR-005 | T005, T007, T041 |
| FR-006 | T005, T006, T007, T009, T012 |
| FR-007 | T013 |
| FR-008 | T016, T017, T018, T022 |
| FR-009 | T016, T018, T022 |
| FR-010 | T015, T018 |
| FR-011 | T015, T018, T021 |
| FR-011a | T014, T020, T021, T022 |
| FR-011b | T014, T020, T021, T022 |
| FR-011c | T014, T015, T019, T020, T021 |
| FR-012 | T023, T024, T025, T026 |
| FR-013 | T023, T024, T025, T027 |
| FR-014 | T004, T023, T024, T025 |
| FR-015 | T024, T025 |
| FR-016 | T023, T027 |
| FR-017 | T029, T031, T042 |
| FR-018 | T030, T031, T034 |
| FR-019 | T029, T032, T033 |
| FR-020 | T029, T032, T033 (G9 boundaries) |
| FR-021 | T029, T032 |
| FR-022 | T029, T032 |
| FR-023 | T035, T036 |
| FR-024 | T035, T036 |
| FR-025 | T035, T036 |
| FR-026 | T001, T013, T040, T041, T042 |
| SC-001 | T013 |
| SC-002 | T005, T006, T013 |
| SC-003 | T016, T022 |
| SC-003a | T022 |
| SC-004 | T030, T034 |
| SC-005 | T029, T034 |
| SC-006 | T028 |
| SC-007 | T028 |
| SC-008 | T037 |
| SC-009 | T040 |

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none.
- **Foundational (Phase 2)**: after Setup; blocks all stories.
- **US1 (P1)**: after Phase 2. It is independent of the other stories.
- **US2 (P2)**: after Phase 2. T019–T021 edit files US1 also changes (`FolderGrid.kt`, `FolderOverlay.kt`, `HomeScreen.kt`, `HomeViewModel.kt`), and T020 edits `AppIcon.kt` like T004 and T025. Do US1 first or merge the edits carefully.
- **US3 (P3)**: after Phase 2 (needs T003 and T004).
- **US4 (P4)**: after Phase 2.
  - T032 and T036 both edit `IosGridMetrics.kt`, so run US4 before US5.
  - Each story re-records the goldens it changes, on purpose: T028 (chrome, all images), T034 (5 rows), T037 (dots and dot-dependent metrics, all images). Every story therefore ends with `verifyRoborazziDebug` green.
- **US5 (P5)**: after US4 (shared metrics file).
- **Polish**: after all the stories you want.

### Within Each User Story

- Tests are written first and must fail (T005, T006, T014, T015, T023, T029, T030, T035).
- Engine and model work comes before the UI (T007 → T009 → T010/T011; T020 → T021).
- Existing-test updates go with the change that breaks them (T041 with T007; T042 with T031/T032).
- T016 (spike) comes before T018. T017 only runs if needed by T016.

### Parallel Opportunities

- T001 ∥ T002.
- US1: T005 ∥ T006 ∥ T008 ∥ T041.
- US2: T014 ∥ T015 ∥ T017.
- US3: T023 ∥ T024; T026 after T025.
- US4: T029 ∥ T030 ∥ T042.
- Polish: T038 ∥ T039.
- Device steps are never parallel: there is one phone.

## Parallel Example: User Story 1

```bash
Task: "T005 LayoutEngineFolderOutTest in app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEngineFolderOutTest.kt"
Task: "T006 FolderDragOutTest in app/src/androidTest/kotlin/dev/klarheit/launcher/FolderDragOutTest.kt"
Task: "T008 Extract HomeDropResolver in app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeDropResolver.kt"
```

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phase 1, then Phase 2.
2. Phase 3 (US1): apps can leave folders.
3. **Stop and validate** with T013 on device, then demo.

### Incremental Delivery

1. US1 → folders fixed (MVP).
2. US2 → zoom launch and return. The spike result (T016) is reported to the user before T018 is built out.
3. US3 → icon chrome.
4. US4 → 5 rows and margins.
5. US5 → dots.
6. Polish.

## Notes

- [P] tasks touch different files and have no unfinished dependencies.
- Commit after each task or logical group.
- Never leave the device with test data: end every device session with `scripts/device-data-guard.sh restore`.
