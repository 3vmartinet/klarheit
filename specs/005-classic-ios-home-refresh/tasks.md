---

description: "Task list for 005 Classic iOS Home Screen Refresh"
---

# Tasks: Classic iOS Home Screen Refresh

**Input**: Design documents from `/specs/005-classic-ios-home-refresh/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/home-refresh-contract.md, quickstart.md

**Tests**: Included. The spec's success criteria (SC-001–SC-008), the contract invariants (I1–I5) and the quickstart name the tests explicitly.

**Organization**: Tasks are grouped by user story so each story can be built and verified on its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: The user story the task belongs to (US1–US4)

## Path Conventions

- `MAIN` = `app/src/main/kotlin/dev/klarheit/launcher/`, `RES` = `app/src/main/res/`, `TEST` = `app/src/test/kotlin/dev/klarheit/launcher/`, `ATEST` = `app/src/androidTest/kotlin/dev/klarheit/launcher/`. Every task spells the full path out.
- Run Gradle with JDK 21 (`JAVA_HOME=~/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`) and wrap every run in `timeout` (unit tests: about 1–3 min, hard cap 600 s).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Baseline and assets that later phases depend on

- [X] T001 Record the baseline by running `timeout 600 ./gradlew :app:assembleDebug :app:testDebugUnitTest --console=plain` against `app/build.gradle.kts` with JDK 21. Note in `specs/005-classic-ios-home-refresh/quickstart.md` that the only expected pre-existing failure is the flaky `HomeViewModelLaunchTest › first launch initializes dock with preferred dock apps`
- [X] T002 [P] Create `scripts/prepare-wallpapers.sh` per research.md §R4. It downloads `iPad/9.7" @2x/iOS 6/Stills/100_iPad@2x~ipad.png` and `iPhone/3.5" @2x/iOS 4/Stills/100@2x~iphone.png` from SniperGER/iOS-Wallpapers into a fresh temp dir and prints their SHA-256. It keeps iOS 6 at 2048 × 2048, upscales iOS 4 3× to 1920 × 2880 with `sips`, and encodes both as JPEG q90 into `app/src/main/res/drawable-nodpi/wallpaper_ios6.jpg` and `app/src/main/res/drawable-nodpi/wallpaper_ios4.jpg`
- [X] T003 Run `scripts/prepare-wallpapers.sh`, check the dimensions of `app/src/main/res/drawable-nodpi/wallpaper_ios6.jpg` (2048²) and `app/src/main/res/drawable-nodpi/wallpaper_ios4.jpg` (1920 × 2880), and confirm their combined size is under 2 MB
- [X] T004 [P] Download `texgyreheros-bold.otf` from CTAN `fonts/tex-gyre/opentype/` and add it as `app/src/main/res/font/tex_gyre_heros_bold.otf`. Create `app/src/main/res/raw/third_party_notices.txt` (the `raw/` folder does not exist yet) containing the GUST Font License notice (research.md §R3)
- [X] T050 Create `scripts/device-data-guard.sh` with `backup` and `restore` subcommands, and use it around every device run. `backup` runs `adb exec-out run-as dev.klarheit.launcher tar c files > <scratch>/klarheit-data.tar` (the debug build is debuggable; only `files/`, since the app keeps all its data in DataStore and has no `shared_prefs/`). It records the current home role holder, the current `settings get global animator_duration_scale`, and `settings get system accelerometer_rotation` / `user_rotation`. It refuses to continue unless `tar tf` on the backup succeeds and lists `files/datastore/layout.preferences_pb`, which rejects a stream with error text mixed in. `restore` first loops: send `KEYCODE_HOME`, then read `dumpsys window | grep mCurrentFocus`. If focus is the launcher, continue. If it is the keyguard or `NotificationShade`, ask the user to unlock the phone and keep looping. Pressing Home first matters because a benchmark or aborted run may have left another app in front. It then reinstalls with `installDebug`, and runs `am force-stop dev.klarheit.launcher` immediately before and after clearing `files/datastore/` and untarring the backup through `run-as`. Clearing first also removes files created after the backup, such as this feature's new `settings` store (the running launcher would otherwise keep, and later re-save, the changed in-memory layout). It then presses Home, confirms with a screenshot that the restored layout is shown, re-checks the home role, and writes back the recorded `animator_duration_scale`, `accelerometer_rotation` and `user_rotation`. All connected Gradle runs in this feature also pass `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`, so AGP does not uninstall the launcher after the run (contract T6a)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The shared metrics and model that US2–US4 build on

**⚠️ CRITICAL**: Finish this phase before starting the US2–US4 UI tasks. US1 only depends on Phase 1.

- [X] T005 Rewrite the derived values in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt` to contract N1–N16. Cover `IosGridMetrics.iconEdge`, `IosGridMetrics.labelFontSize`, `IosGridMetrics.labelLineHeight`, `IosGridMetrics.columnGap`, `IosGridMetrics.rowGap`, `IosGridMetrics.firstRowTop`, `IosGridMetrics.rowPitch`, `IosGridMetrics.dockIconTop` and `IosGridMetrics.dotsBottom`, as defined in data-model.md §3. Keep `columnPitch = dockCellWidth = W/4`, `gridLeft = 0` and `labelWidth = 0.94·P`. Redefine `IosGridMetrics.labelClearance` for single-line labels (data-model.md §3). Make `dockSlotAt` cover the y-range in contract S8, including the dock label area
- [X] T006 Add shelf geometry to `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt`: `IosGridMetrics.shelf*` (`shelfBackY`, `shelfFrontY`, `shelfLipHeight`, `shelfBackInset`, `reflectionHeight`) from data-model.md §3, with formulas from contract S1, S2, S5 and S6
- [X] T007 Rewrite `app/src/test/kotlin/dev/klarheit/launcher/ui/IosGridMetricsTest.kt` to assert the reference values N2–N15 at 393 × 852 and invariants I1–I5 at the sizes and font scales listed in the contract, including the `equalCap` case at 800 × 1280, fontScale 2 (icon 121.79). Add an S8 check that a point in a dock slot's label area (`dockIconTop + iconEdge + labelGap + L/2`) resolves to that slot through `dockSlotAt`, in LTR and RTL. Replace the m16–m18 `labelClearance` expectations (lines 48–57, 116 and 126) with the single-line values, and turn the landscape `gridBottom ≤ dotsBottom − dotDiameter` check (line 118) into one with a 0.5 px tolerance. Use the 0.5 px tolerances in I2, and compare I5 against the 002 values computed from the 002 formulas (60.27 / 14.007). Keep the existing feature 003 alignment test and the hit-testing and RTL tests, with their expected values updated
- [X] T008 [P] Create `app/src/main/kotlin/dev/klarheit/launcher/model/HomeBackground.kt` with the enum `HomeBackground.value` (`BLACK`, `IOS6`, `IOS4`; data-model.md §1) and a `fromStored(String?)` function that maps unknown or `null` values to `BLACK`
- [X] T009 Update `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconLabel.kt` to the single-line classic style: font family `R.font.tex_gyre_heros_bold`, `maxLines = 1`, `softWrap = false`, `TextOverflow.Ellipsis`, and the shadow always on (contract N5/N6). Remove the `minLines` and `useShadow` parameters and their call sites in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt`, `app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt`

**Checkpoint**: The metrics test passes and the app compiles with the new label style.

---

## Phase 3: User Story 1 - Instant App Launch on Tap (Priority: P1) 🎯 MVP

**Goal**: Visible response at finger-down and lift, and the launch animation starting from the icon, with swipe protection intact.

**Independent Test**: The quickstart §4 Perfetto run over 100 taps shows the first launch-animation frame within 16 ms of finger lift in at least 95% of taps, and within 33 ms in all (SC-001). 20 swipes from icons launch nothing.

### Tests for User Story 1

- [X] T010 [P] [US1] Create `app/src/test/kotlin/dev/klarheit/launcher/ui/home/TapLaunchTest.kt` (Robolectric + Compose) with a recording fake `AppLauncher` behind a real `HomeViewModel`. It uses a fresh temp-file `layout` DataStore per test (T051). It calls `onRoleChecked(true)` first (launches are ignored without the home role), and finds icon positions from `viewModel.state` rather than assuming them. It covers:
  - a tap on a grid icon, a dock icon and an in-folder icon gives exactly one `launch` call, with non-empty `LaunchRequest.sourceBounds` (data-model.md §4) matching the icon tile's bounds;
  - two taps on the same app within 500 ms give one call (`LaunchRequest.tappedAtUptimeMs` guard);
  - a horizontal swipe, a long-press or a drag starting on an icon gives no call (contract T1);
  - an edit-mode tap gives no call (T7);
  - a tap while the pager is still settling after a fling gives no call (T8, spec edge case "Taps during page settle");
  - the pressed scrim is shown while the finger is down and removed on cancel (T2).
- [X] T011 [P] [US1] Extend `app/src/androidTest/kotlin/dev/klarheit/launcher/TapLaunchTest.kt` with an on-device proxy check for SC-001, using the file's existing `HomeSurface` plus `HomeActions` harness. **Do not build a `HomeViewModel` or `LayoutRepository` in androidTest**: they use the app's real `layout` DataStore, and reconciling against fake apps would overwrite the device's actual home layout. Inject 100 real taps through `InstrumentationRegistry.getInstrumentation().uiAutomation.injectInputEvent`, so event times are real `SystemClock` uptimes. Rotate across at least 4 icons, at least 600 ms apart. In the `onTapApp(app, bounds, uptime)` action (T017), record `SystemClock.uptimeMillis() − uptime`, where `uptime` is the injected up event's `eventTime`. Assert at least 95% are under 16 ms and all under 33 ms, and that every `bounds` is non-empty. `HomeViewModel.onAppTap` → `launch` is synchronous after this callback (T016), and T010 covers it on the JVM. The visible-frame measurement is T018

### Implementation for User Story 1

- [X] T012 [US1] In `app/src/main/kotlin/dev/klarheit/launcher/platform/AppLauncher.kt`, add `data class LaunchSource(val view: View, val boundsInView: android.graphics.Rect)` and change `AppLauncher.launch(app)` to `launch(app: InstalledApp, source: LaunchSource?)`. Implement it in `LauncherAppsAppLauncher` as described in contract T4, using `LaunchRequest.sourceBounds` (data-model.md §4): `makeScaleUpAnimation` with a `makeClipRevealAnimation` fallback, and the screen rect as the source bounds. If `source` is null, keep today's `Rect()` behavior. Wrap the call in a `Trace` section named `klarheit:startMainActivity` (contract T3/T4/T6). Update the existing call `appLauncher.launch(app)` at `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt:181` (pass `null` until T016) and the fake `launch` override in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelLaunchTest.kt`
- [X] T013 [US1] Add `onPress` and `onPressEnd` callbacks to `slotGestures` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/Gestures.kt`. `onPress` fires on down when the phase is `Pending`. `onPressEnd` fires on any exit from `Pending`. Change `onTap` to `onTap(upUptimeMs: Long)`, passing the up change's `uptimeMillis`, and wrap it in a `Trace` section named `klarheit:tapUp`. Update the other `slotGestures` caller, `app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt`, to ignore the argument. Do not change the 004 arbitration logic or timings (contract T1/T2/T6)
- [X] T014 [US1] In `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt`:
  - track the icon tile's window bounds with `onGloballyPositioned` and `positionInWindow` (contract T4);
  - draw the pressed scrim from `pressedScrimAlpha` (data-model.md §3), clipped to `IosSquircle`, driven by `onPress`/`onPressEnd`;
  - change `onClick` to `onClick: (android.graphics.Rect, Long) -> Unit`, passing the tile's window bounds and the up event's uptime;
  - make the semantics `onClick(label)` action (lines 88–91, the TalkBack path from 004 G9) pass the current tile bounds and `SystemClock.uptimeMillis()` (data-model.md §4, accessibility path).
  - Update `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DragGhost.kt` (its `AppIcon` call) to the new signature.
- [X] T015 [P] [US1] Apply the same pressed scrim to `app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt`. Folder taps stay unchanged and get no bounds
- [X] T016 [US1] In `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`, change `onAppTap(app, source: LaunchSource?, tappedAtUptimeMs)` to build a `LaunchRequest` (data-model.md §4: `LaunchRequest.app`, `LaunchRequest.sourceBounds`, `LaunchRequest.tappedAtUptimeMs`):
  - return early when `editMode` is true (contract T7);
  - drop a same-`AppKey` request within 500 ms of that app's last **successful** launch; ignored requests do not arm the guard (contract T5, data-model.md §4);
  - take the `LaunchSource?` built by the caller (T017), so the ViewModel holds no View reference, and call `appLauncher.launch(app, source)` synchronously, with no coroutine hop (T3). `HomeViewModelLaunchTest` passes `null`;
  - update the direct `viewModel.onAppTap(...)` calls in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelLaunchTest.kt` (lines 82–98), passing distinct uptimes more than 500 ms apart.
- [X] T017 [US1] Thread the tap callback carrying bounds and uptime, `onTapApp: (InstalledApp, android.graphics.Rect, Long) -> Unit`, through the files below. In `HomeScreen`, read `val view = LocalView.current` during composition. The tap lambda then builds `LaunchSource(view, bounds)` at tap time and calls `viewModel.onAppTap(app, source, uptime)`:
  - `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeActions.kt`
  - `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` (both `viewModel::onAppTap` sites, lines 49 and 97)
  - `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt`
  - `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` (grid and `DockRow`)
  - `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderOverlay.kt` (parameter at line 51, wrapper at line 119)
  - `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt`
- [X] T051 [US1] Make `LayoutRepository` in `app/src/main/kotlin/dev/klarheit/launcher/data/LayoutRepository.kt` take a `DataStore<Preferences>` constructor parameter. Keep a secondary `constructor(context: Context)` that uses the existing `layout` delegate, so `AppContainer` and `HomeViewModelLaunchTest` compile unchanged. JVM tests can then pass `PreferenceDataStoreFactory.create` on a per-test temp file. This is for T010; it also stops layouts leaking between Robolectric tests
- [X] T047 [US1] Update every existing test caller of the changed tap signatures under `app/src/test/` and `app/src/androidTest/` so the suites compile:
  - `app/src/test/kotlin/dev/klarheit/launcher/ui/IconSwipePagingTest.kt` (`onTapApp = { launched += it.key }`, 12 sites)
  - `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt` (`FolderOverlay(onTapApp = {})`, line 271)
  - `app/src/androidTest/kotlin/dev/klarheit/launcher/TapLaunchTest.kt` (lines 61 and 91)
  - `app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt` (line 212)
  - `app/src/androidTest/kotlin/dev/klarheit/launcher/HomePagingTest.kt` (lines 116, 212 and 255)
  Then compile both source sets with `timeout 600 ./gradlew :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin --console=plain`
- [X] T018 [US1] After T047, run T010 and the existing `app/src/test/kotlin/dev/klarheit/launcher/ui/IconSwipePagingTest.kt` with a 600 s timeout, then install on the device. Run the quickstart §4 Perfetto capture of 100 taps (first visible frame: ≥ 95% under 16 ms, all under 33 ms; SC-001) and the scripted SC-002 run, between `scripts/device-data-guard.sh backup` and `restore` (T050). It makes 100 gestures starting on icons:
  - 40 swipes with `adb shell input swipe`, each starting at an icon center taken from `adb shell uiautomator dump` (icon nodes carry the app label as content description). Never use fixed coordinates: the gaps between icons are wide;
  - 30 long-presses as an 800 ms zero-distance `input swipe`, each followed by `KEYCODE_BACK` to close the icon context sheet;
  - 30 drags as `input motionevent DOWN`, a 500 ms wait, `MOVE` steps to a neighboring cell and back to the origin, then `UP`.
  After every gesture, check both that `dumpsys activity activities | grep mResumedActivity` shows the launcher and that `dumpsys window | grep mCurrentFocus` is the launcher's main activity window (a sheet, menu or dialog has its own window). **Abort immediately** if either check fails. Expect 0 launches. Then do and record the measured up→launch latencies in `specs/005-classic-ios-home-refresh/quickstart.md`

**Checkpoint**: Taps give immediate feedback and start a launch animation from the icon. Swipes still never launch.

---

## Phase 4: User Story 2 - Evenly Spaced, Larger Grid with a Classic Font (Priority: P2)

**Goal**: Equal column, row and top gaps, 70 dp-class icons, and single-line Heros Bold labels.

**Independent Test**: The quickstart §2 screenshot shows equal gaps (about 78 px on the Pixel 10), single-line labels, and an empty band above the dots. `IosGridMetricsTest` passes.

### Tests for User Story 2

- [X] T019 [P] [US2] Update the grid tests in `app/src/test/kotlin/dev/klarheit/launcher/ui/` for single-line labels and re-record the goldens (a first pass; T049 re-records them again after the US3 dock changes):
  - in `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt`, rewrite `phone393LongNamesWrapToTwoLinesWithClearance` (line 133) to assert `lineCount == 1` and an ellipsis for long names (lines 192–200 currently expect 2);
  - re-record the goldens in that file and in `app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt` (the existing font-scale-2 and landscape cases at lines 66 and 128) with `recordRoborazziDebug`;
  - inspect each new golden before accepting it (contract I1/I2).

### Implementation for User Story 2

- [X] T020 [US2] Lay out grid cells in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` using the new `IosGridMetrics.firstRowTop` and `IosGridMetrics.rowPitch` (data-model.md §3), with single-line labels (`labelMaxLines = 1`). Keep the long-press band below the grid sized from `gridBottom` to `dockIconTop`
- [X] T021 [P] [US2] Update the in-folder icon label calls in `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt` and the folder tile label in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt` to the single-line classic style, so grid folders follow the larger icon size and spacing (spec Assumptions)
- [X] T022 [US2] Update `DropTargetHighlight` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` and the drag ghost in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DragGhost.kt` to the new icon size and row pitch
- [X] T023 [US2] Between `scripts/device-data-guard.sh backup` and `restore` (T050), install on the device and capture `home_black.png` as in quickstart §2. Measure the top, row and column gaps in pixels and confirm the difference is at most 1 px (SC-003). Check the label typeface against an iPhone OS 1 reference (SC-005). Record the measurements in `specs/005-classic-ios-home-refresh/quickstart.md`

**Checkpoint**: The grid matches contract N1–N12 on the device.

---

## Phase 5: User Story 3 - Inclined Glass Dock Shelf (Priority: P3)

**Goal**: An iOS 5-style perspective glass shelf with reflections and dock labels, with dock behavior unchanged.

**Independent Test**: The dock screenshot shows the trapezoid shelf, front lip, reflections and names. All dock interaction tests pass unchanged.

### Tests for User Story 3

- [X] T024 [P] [US3] Add dock shelf goldens to `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt`: a full dock, a dock with one empty slot, a folder in the dock, and RTL (contract S1–S7, spec edge cases). Record them only in T049, after T026–T029, and inspect them there
- [X] T025 [P] [US3] After the shelf lands, and between `scripts/device-data-guard.sh backup` and `restore` (T050), run `app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt` and `app/src/androidTest/kotlin/dev/klarheit/launcher/AccessibleMoveTest.kt` with only the T047 signature updates. (Their harness renders fixed state, so `state.drag` stays null and drops can't be checked there. The S8 label-area hit test is in T007)

### Implementation for User Story 3

- [X] T026 [US3] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockShelf.kt`: one `Canvas` with no pointer input. It draws the trapezoid surface, back highlight and front lip from `IosGridMetrics.shelf*` (data-model.md §3), following contract S1–S5 and S7. The front edge sits below the dock label (S2)
- [X] T027 [US3] Add reflections to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockShelf.kt`. For each occupied slot, obtain the icon through observable state (`produceState` with `IconLoader.cached` as the initial value and `IconLoader.load`), not a bare `cached()` lookup. Until it loads, use the same placeholder tile `AppIcon` draws (`placeholderColor` plus the initial), and use the folder tile for folders. Draw it mirrored vertically under its icon. Use `IosGridMetrics.reflectionHeight` with an alpha fade from 35% to 0, clipped to the surface. Empty slots have none (contract S6)
- [X] T028 [US3] In `DockRow` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt`, show single-line labels under dock app and folder icons (`showLabel = true`, contract N14). Size each slot to `e + labelGap + L`, and give empty-slot long-press targets that full height
- [X] T029 [US3] Place `DockShelf` behind `DockRow` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt`, offset by `IosGridMetrics.dockIconTop`. Its Canvas uses the `shelf*` values as relative to that offset (data-model.md §3), so nothing is offset twice. Do this without changing the dock-to-pager `scrollable` bridge from feature 004
- [X] T049 [US3] After T026–T029, record T024's new dock goldens and re-record every existing full-screen golden in `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt` and `app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt` with `recordRoborazziDebug`, since they all show the dock. Inspect each one for the shelf, dock labels and reflections before accepting it. This keeps T045's `verifyRoborazziDebug` from failing on predictable dock changes
- [X] T030 [US3] Between `scripts/device-data-guard.sh backup` and `restore` (T050), install on the device and capture the dock on the Black background. Check the shelf, reflections and names, and that dock taps, drags and swipes behave as before (SC-006). Record the result in `specs/005-classic-ios-home-refresh/quickstart.md`

**Checkpoint**: The dock shelf is complete and dock interactions are unchanged.

---

## Phase 6: User Story 4 - Choosable Classic Backgrounds (Priority: P4)

**Goal**: Black, iOS 6 and iOS 4 backgrounds, chosen from the empty-area menu and persisted.

**Independent Test**: Quickstart §3. Switch backgrounds, restart, and the choice persists. Rotate, and the wallpaper is cropped, not stretched.

### Tests for User Story 4

- [X] T031 [P] [US4] Create `app/src/test/kotlin/dev/klarheit/launcher/data/SettingsRepositoryTest.kt` with a temp-file DataStore injected (T034), writing raw strings for the unknown-value case. It checks that a fresh store gives `BLACK`, that `IOS6` and `IOS4` round-trip, and that an unknown stored string gives `BLACK` (data-model.md §1 `HomeBackground.value`)
- [X] T032 [P] [US4] Create `app/src/test/kotlin/dev/klarheit/launcher/ui/home/EmptyAreaMenuTest.kt` (Robolectric + Compose) covering contract E1–E6:
  - a long-press on an empty cell, the band below the grid and an empty dock slot each open the menu;
  - "Edit Home Screen" enters edit mode;
  - "Background" opens the picker, and a thumbnail tap changes the background;
  - back closes the menu with no change;
  - in edit mode the menu does not open;
  - content descriptions are present.
- [X] T033 [P] [US4] Add background goldens (Black, iOS 6, iOS 4, portrait and landscape) to `app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt`, checking labels and shelf visibility on each (contract B1–B4, SC-006). For image backgrounds, `composeRule.waitUntil` the `home_background_ready` tag (T036) exists before capturing. After T035, T036 and T039 (the background only reaches `HomeSurface` once T039 lands), record these new goldens with `recordRoborazziDebug` and inspect each before accepting it, so T045's `verifyRoborazziDebug` has references

### Implementation for User Story 4

- [X] T034 [US4] Create `app/src/main/kotlin/dev/klarheit/launcher/data/SettingsRepository.kt` taking a `DataStore<Preferences>` constructor parameter (production: the `settings` file from a `preferencesDataStore` delegate; tests: `PreferenceDataStoreFactory.create` on a temp file), key `home_background`. It exposes `background: Flow<HomeBackground>` and `suspend fun setBackground(HomeBackground)`. IO errors map to `BLACK` and are logged to `AppDiagnostics` (data-model.md §1 `HomeBackground.value`, contract B7). The instance is created in `app/src/main/kotlin/dev/klarheit/launcher/di/AppContainer.kt` (T035 wires it)
- [X] T035 [US4] Make `HomeViewModel` the single owner of the background (research.md §R5, amended):
  - add an optional `settingsRepository: SettingsRepository? = null` parameter to the `HomeViewModel` constructor and to `HomeViewModel.factory` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`. When it is null, the background is `BLACK` and is not persisted, which keeps the direct constructor calls in `HomeViewModelLaunchTest.kt` (lines 71 and 120) compiling. Expose a `settingsRepository` instance from `app/src/main/kotlin/dev/klarheit/launcher/di/AppContainer.kt`, and pass it at the factory call in `app/src/main/kotlin/dev/klarheit/launcher/MainActivity.kt` (lines 28–33);
  - collect `background` into `HomeUiState.background` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeUiState.kt`;
  - add `onBackgroundChosen`, which sets the in-memory value first, then calls `setBackground` and keeps the in-memory value if the write fails (data-model.md §1 `HomeBackground.value`);
  - add `onBackgroundChosen: (HomeBackground) -> Unit = {}` to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeActions.kt`, and `background: HomeBackground = HomeBackground.BLACK` to `HomeUiState`. The defaults keep the 20+ test call sites that build these with named arguments compiling. The menu state itself is not ViewModel state (data-model.md §2, T039).
- [X] T036 [US4] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeBackgroundLayer.kt`. For `HomeBackground.value` (data-model.md §1) it draws solid black, or decodes the wallpaper off the main thread, downsampled to the window size, and draws it with `ContentScale.Crop` centered. It shows black until the decode finishes (contract B1–B5), and then sets the test tag `home_background_ready` on the image
- [X] T037 [US4] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/EmptyAreaMenu.kt`. It defines the `EmptyAreaMenuState(anchor: Offset?, pickerOpen: Boolean)` class (data-model.md §2) and its `Saver`, which stores the anchor as an x/y float list. It also contains a Material 3 `DropdownMenu` at `EmptyAreaMenuState.anchor` with **Edit Home Screen** and **Background** (contract E1, E2, E4, E6)
- [X] T038 [US4] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/BackgroundPicker.kt`: a `ModalBottomSheet` with three portrait thumbnails. The current choice is checked, tapping a thumbnail applies and persists it immediately, and back or swipe-down closes the sheet (contract E3, E4, E6; research.md §R6)
- [X] T039 [US4] Wire it up in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt`:
  - draw `HomeBackgroundLayer` behind everything, outside the safe-drawing padding, replacing `.background(HomeBlack)`;
  - change `onLongPressEmpty` to `(Offset) -> Unit`, carrying the root press position from `detectTapGestures(onLongPress = …)`;
  - route all three sources (grid cells and band in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt`, dock empty slots) to open the menu instead of entering edit mode (contract E1);
  - hold `EmptyAreaMenuState.anchor` and `EmptyAreaMenuState.pickerOpen` (data-model.md §2) with `rememberSaveable(stateSaver = EmptyAreaMenuState.Saver)` in `HomeSurface`, applying the transitions in its state machine;
  - host `EmptyAreaMenu` and `BackgroundPicker`. "Edit Home Screen" calls `actions.onEditModeChanged(true)`, and a thumbnail tap calls `actions.onBackgroundChosen`.
- [X] T040 [US4] After T035, add an `imageBackground: Boolean = false` parameter to `FolderOverlay` in `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderOverlay.kt` and raise the scrim (line 64, now 0.32) to at least 0.60 when it is true (contract B6). Pass it from `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` using `HomeUiState.background`, (the default keeps the test callers at `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt:266` and `IconSwipePagingTest.kt:315`/`485` compiling unchanged)
- [X] T041 [US4] In `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`, pass `HomeUiState.background` and the `onBackgroundChosen` action from the ViewModel into `HomeSurface`. The UI does not collect `SettingsRepository` directly (research.md §R5, amended)
- [X] T048 [US4] Update `longPressingTheEmptyBandEntersEditModeEvenWhenEveryCellIsFull` in `app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt` (line 145): the long-press now opens the empty-area menu, and choosing **Edit Home Screen** enters edit mode (contract E1/E2). Rename it to `longPressingTheEmptyBandOpensMenuThenEditMode`
- [X] T042 [US4] Between `scripts/device-data-guard.sh backup` and `restore` (T050), run quickstart §3 on the device: menu, all three backgrounds, force-stop and relaunch with the choice persisting, a reboot (`adb reboot`, `adb wait-for-device`, poll `getprop sys.boot_completed`, then **ask the user to unlock the phone**, because DataStore files sit in credential-encrypted storage that stays locked until unlock. Poll until `dumpsys window | grep mCurrentFocus` shows the launcher) with the choice still persisting (FR-014, SC-007), and landscape crop. Capture `home_ios6.png` and `home_ios4.png`, and check that labels are legible on iOS 4 and the switch takes under 1 s (SC-007). Record the results in `specs/005-classic-ios-home-refresh/quickstart.md`

**Checkpoint**: All four stories work independently.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T043 [P] Add notes to `specs/002-spacious-dark-grid/contracts/home-grid-contract.md` that M3, M4, M6–M10, M12's dot position, M14 and M16–M18 are superseded, to `specs/001-ios-style-launcher/contracts/home-ui-contract.md` that the label rules and the "Long-press empty area" row are superseded, and to `specs/003-glossy-aligned-app-icons/spec.md` that FR-001's "existing app icon tile size" and FR-010's "two-line labels" are superseded, both by `specs/005-classic-ios-home-refresh/contracts/home-refresh-contract.md`
- [X] T044 [P] Regenerate the baseline profile entries for the new composables in `app/src/main/baseline-prof.txt`. Wrap the run in `scripts/device-data-guard.sh backup`/`restore` (T050), and use only the baseline-profile rule: `timeout 900 ./gradlew :benchmark:connectedBenchmarkAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.klarheit.launcher.benchmark.BaselineProfileBenchmark -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=BaselineProfile -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --console=plain`. Copy the newest `*-baseline-prof.txt` from `benchmark/build/outputs/connected_android_test_additional_output/` over `app/src/main/baseline-prof.txt`, and review the diff. Never run the full benchmark suite on the user's device: `HomeBenchmark.folderOpen` runs `pm clear` (`benchmark/src/main/kotlin/dev/klarheit/launcher/HomeBenchmark.kt:144`)
- [X] T045 Run the full gate with JDK 21 and a 600 s timeout per command: `./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug :app:checkNoWidgetSupport --console=plain` and, between `scripts/device-data-guard.sh backup` and `restore` (T050), `./gradlew :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --console=plain` on the device, against `app/build.gradle.kts`. Triage any failure other than the known flaky test
- [X] T046 Between `scripts/device-data-guard.sh backup` and `restore` (T050), run quickstart §5 regressions on the device: column-to-dock drag alignment (feature 003, dragging back to the origin afterwards), glossy full-bleed icons in all locations, and reduced motion (save the current `animator_duration_scale`, set it to 0, and write the saved value back). Update `specs/005-classic-ios-home-refresh/quickstart.md` with the results

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies. T003 depends on T002. T050 must exist before any task that runs on the device (T018, T023, T025, T030, T042, T044, T045, T046).
- **Foundational (Phase 2)**: Depends on T004 (the font for T009). T005 → T006 → T007.
- **US1 (Phase 3)**: Depends on Phase 1 and on T009, which edits the same `AppIcon.kt`, `FolderIcon.kt` and `PageGrid.kt`. It can run in parallel with T005–T008. T047 follows T012–T017, and T018 follows T047.
- **US2 (Phase 4)**: Depends on Phase 2.
- **US3 (Phase 5)**: Depends on Phase 2 (T006 shelf geometry). It shares `PageGrid.kt` with US2, so run T028 after T020.
- **US4 (Phase 6)**: Depends on T003 (assets) and T008 (model). Its `HomeSurface.kt` edits (T039) come after T029. T040 and T041 follow T035, and T048 follows T039.
- **Polish (Phase 7)**: Depends on all stories.

### Within Each User Story

- Write the tests first, except in US1. T010 and T011 use the new tap and launch signatures, which would stop both test source sets compiling and block T007 and T019. Write them right after T047, in the same change.
- Edits to the same file run in sequence:
  - `PageGrid.kt`: T009 → T017 → T020 → T028 → T039
  - `HomeSurface.kt`: T017 → T022 → T029 → T039
  - `AppIcon.kt`: T009 → T014
  - `FolderIcon.kt`: T009 → T013 → T015 → T021
  - `FolderOverlay.kt`: T017 → T040
  - `HomeScreen.kt`: T017 → T040 → T041
  - `HomeGridScreenshotTest.kt`: T047 → T019 → T024 → T049
  - `DragInteractionTest.kt`: T047 → T025 → T048
  - `DragGhost.kt`: T014 → T022
  - `FolderGrid.kt`: T017 → T021
  - `HomeViewModel.kt`: T012 → T016 → T035
  - `HomeActions.kt`: T017 → T035
  - androidTest `TapLaunchTest.kt`: T047 → T011

### Parallel Opportunities

- Phase 1: T002 ∥ T004.
- Phase 2: T008 ∥ T005–T007.
- US1: T010 ∥ T011 (both after T047; T010 also after T051), and T015 ∥ T014.
- US2: T019 ∥ T021.
- US3: T024 ∥ T025.
- US4: T031 ∥ T032 ∥ T033 (T033's recording needs T035, T036 and T039), and T036 ∥ T037 ∥ T038.
- Polish: T043 ∥ T044.

## Parallel Example: User Story 4

```text
Task: "T031 SettingsRepositoryTest in app/src/test/kotlin/dev/klarheit/launcher/data/SettingsRepositoryTest.kt"
Task: "T032 EmptyAreaMenuTest in app/src/test/kotlin/dev/klarheit/launcher/ui/home/EmptyAreaMenuTest.kt"
Task: "T033 Background goldens in app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt"
Task: "T036 Background layer in app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeBackgroundLayer.kt"
```

## Implementation Strategy

### MVP First (User Story 1 only)

1. T001, T004 (font) and T009 (label style; shares `AppIcon.kt`, `FolderIcon.kt` and `PageGrid.kt` with US1), then US1 (T012–T017, T047, T010–T011, T018).
2. **Stop and validate**: Perfetto latency and swipe protection on the Pixel 10.

### Incremental Delivery

1. US1: instant launch feel.
2. Phase 2 plus US2: the new grid geometry and font (the biggest visual change; goldens re-recorded in T019, then once more in T049 after the dock changes).
3. US3: glass shelf and dock labels.
4. US4: backgrounds and the empty-area menu.
5. Polish: full gate and regressions.

## Coverage

| Requirement | Tasks |
|---|---|
| FR-001 | T012, T013, T014, T016, T017, T047, T010, T011, T018 |
| FR-002 | T013, T010, T018 |
| FR-003 | T005, T020, T007, T023 |
| FR-004 | T005, T020, T007, T023 |
| FR-005 | T005, T020, T007 |
| FR-006 | T005, T007, T022 |
| FR-007 | T005, T009, T007 |
| FR-008 | T004, T009, T021, T023 |
| FR-009 | T006, T026, T029, T024, T049, T030 |
| FR-010 | T027, T028, T024 |
| FR-011 | T005, T026, T029, T025 |
| FR-012 | T035, T037, T038, T039, T032, T048 |
| FR-013 | T002, T003, T036 |
| FR-014 | T034, T036, T039, T041, T031, T042 |
| FR-015 | T007, T025, T047, T048, T050, T051, T045, T046 |
| SC-001 | T011, T018 |
| SC-002 | T010, T018 (100 scripted gestures) |
| SC-003 | T007, T023 |
| SC-004 | T007 |
| SC-005 | T023 |
| SC-006 | T024, T030, T033 |
| SC-007 | T031, T042 (restart and reboot) |
| SC-008 | T045, T046 |
