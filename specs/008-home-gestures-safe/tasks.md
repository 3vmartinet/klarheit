---

description: "Task list for 008 Home Gestures, Safe and Ordering Fixes"
---

# Tasks: Home Gestures, Safe and Ordering Fixes

**Input**: Design documents from `/specs/008-home-gestures-safe/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md,
contracts/home-008-contract.md, quickstart.md

**Tests**: Included. The plan, contract and quickstart name the tests that prove each contract
row. Write each test before its implementation and see it fail first. All JVM tests compile
as one unit, so a test task also adds the minimal compile stubs its test needs (new
signatures with no-op or throwing bodies, new parameters with defaults). Then the other
"must pass" checkpoints still compile, and the new test fails for the right reason.

**Organization**: Tasks are grouped by user story, so each story can be built and tested on its
own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an open task)
- **[Story]**: US1 Safe, US2 return animation, US3 double tap, US4 name order and camera dock,
  US5 folder preview, US6 dock to the bottom edge

## Path Conventions

- `M/` = `app/src/main/kotlin/dev/klarheit/launcher/`
- `T/` = `app/src/test/kotlin/dev/klarheit/launcher/`
- `A/` = `app/src/androidTest/kotlin/dev/klarheit/launcher/`
- Environment for every run:
  - `JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`
  - `ANDROID_SERIAL=emulator-5554` (AVD `Medium_Phone_API_37.0`, booted with
    `emulator -avd Medium_Phone_API_37.0 -no-boot-anim` when it is not attached)
- Every Gradle run has a hard timeout (JVM 9 min; connected 10 min for one class, 20 min for
  the full suite) and a watchdog.
- The Pixel (`57021FDCR0068L`) is touched only in T040.

---

## Phase 1: Setup

- [X] T001 Record the JVM baseline with `./gradlew :app:testDebugUnitTest` (9 min timeout) in
  `build/008/baseline.txt`. Note the test count; it must not drop later. Before any code
  change, also run `./gradlew :app:assembleDebug` and copy the APK to
  `build/008/pre008-debug.apk`. T040 needs a debuggable build that still writes v2.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: the name-aware order (used by US1's Remove from Safe and by US4) and the tap
classifier (used by US1's triple tap and by US3's double tap).

**⚠️ CRITICAL**: US1 and US3 need T002–T007; US4 needs T002–T003.

- [X] T002 [P] Write `T/layout/AppOrderNameTest.kt` for contract rows O1–O4 against
  `data-model.md` `AppOrder` (ranks 1–5):
  - vendor apps stay first, ordered by package name;
  - "Brave" `com.brave.browser` sorts before "Zoom" `us.zoom.videomeetings`;
  - in `Locale.FRENCH`, "éclair", "Eclipse" and "eclipse" ignore case and keep accent order;
    equal labels fall back to package name;
  - a `null` label uses the package name;
  - the result is the same under `Locale.setDefault(Locale("tr"))` for vendor ranks.
- [X] T003 Implement `AppOrder.comparator(labelOf, locale)` in `M/layout/AppOrder.kt`, per
  research.md R6 and `data-model.md` `AppOrder`:
  - rename the 007 comparator to `AppOrder.byPackage`, and keep it as the default parameter in
    `M/layout/LayoutEngine.kt` (`reset`, `insertSorted`, `reconcile`);
  - update its callers: `M/ui/home/HomeViewModel.kt`, `T/layout/AppOrderTest.kt`,
    `T/layout/LayoutEngineResetTest.kt`, `T/layout/ReconciliationTest.kt`,
    `T/ui/home/HomeViewModelResetTest.kt` and `A/ResetFlowTest.kt`.

  T002 and the existing 007 tests must pass.
- [X] T004 [P] Write `T/ui/home/TapSequenceTest.kt` for contract rows T1–T5. Use a fake clock
  and a test coroutine scheduler (`StandardTestDispatcher`):
  - double → `Double` exactly once, at most 300 ms after the second tap;
  - triple → `Triple` once and no `Double`;
  - taps 400 ms apart → nothing;
  - taps more than the slop apart → nothing;
  - `reset()` restarts the sequence.
- [X] T005 Implement `M/ui/home/TapSequence.kt` per research.md R5. It is pure: no Android
  types, the timeout and slop are constructor parameters, and a `CoroutineScope` is used for
  the pending `Double`. T004 must pass.
- [X] T006 Forward empty-space taps in `M/ui/home/PageGrid.kt`:
  - add `onTap` to the existing `detectTapGestures` on empty cells, on the band and on empty
    dock slots in `DockRow`, calling a new `onTapEmpty(rootPosition, uptimeMillis)` parameter;
  - keep `onLongPress` unchanged;
  - taps on app icons, folders and dock icons are not forwarded.
- [X] T007 Wire one `TapSequence` (timeout from `LocalViewConfiguration.doubleTapTimeoutMillis`,
  slop 100 dp) in `M/ui/home/HomeSurface.kt`:
  - feed it from `onTapEmpty`;
  - call `reset()` whenever edit mode, a drag, an open folder, the Safe, the empty-area menu or
    the Reset dialog becomes active (FR-003; read them through `rememberUpdatedState`, as in
    007 M6). App and folder menus, Move icon and rename are modal sheets or dialogs in
    `HomeScreen` that already block touches to the grid;
  - log each result with `AppDiagnostics.log("taps: Double|Triple dt=…")`, so device checks can
    grep it. `dt` is the time in ms from the last tap's `uptimeMillis` to the emit;
  - expose `onDoubleTapEmpty` and `onTripleTapEmpty` hooks, with no behaviour yet (US1 and
    US3 fill them).

**Checkpoint**: `./gradlew :app:testDebugUnitTest --tests '*AppOrder*' --tests '*TapSequence*'
--tests '*Reset*' --tests '*Reconciliation*'` is green.

---

## Phase 3: User Story 1 - Hide apps in the Safe (Priority: P1) 🎯 MVP

**Goal**:
- Put to Safe and Uninstall in the app menu.
- A hidden Safe that opens after a triple tap and the device unlock.
- Remove from Safe.
- Reset empties the Safe, and Undo Reset restores it.

**Independent Test**: quickstart.md §2 `SafeFlowTest`, and §3 step 4 with a real PIN.

### Tests for User Story 1

- [X] T008 [P] [US1] Write `T/layout/LayoutEngineSafeTest.kt` for contract rows S1, S2, S11
  (engine part), S12 (engine part) and S13, and `data-model.md` `HomeLayout.safe` (rule I8):
  - `putToSafe` from a grid cell follows the `removeApp` close-up rule;
  - from the dock it leaves a `null` slot;
  - from a folder it follows the folder rule (keep with ≥ 1 app, remove at 0);
  - Safe order is the order apps were put in;
  - putting the same app twice is a no-op;
  - `removeFromSafe` inserts with the given comparator;
  - `removeApp` drops a Safe app;
  - `reconcile` keeps Safe apps out of the grid and drops uninstalled ones;
  - `reset` returns `safe = []` with every app laid out;
  - `validate()` rejects an app both in `safe` and on the grid.
- [X] T009 [P] [US1] Write `T/layout/LayoutSnapshotSafeTest.kt` for contract row S14 and
  `data-model.md` `LayoutSnapshot.version` and `LayoutSnapshot.safe`:
  - v2 JSON decodes with an empty Safe and `migrated = true`;
  - v3 round-trips `safe` in order;
  - version 4 is `NewerVersion` (the same path a 007 build takes for a v3 document).
- [X] T010 [P] [US1] Write `T/ui/home/HomeViewModelSafeTest.kt` (Robolectric, SDK 36, results
  delivered with `onSafeAuthResult`, a 30 s JUnit `Timeout` rule, as in
  `HomeViewModelResetTest`) for contract rows S4–S8, S11 and S12 (view-model part), and FR-019:
  - `onSafeRequested` → `safeUnlocking` true; a second request meanwhile is ignored;
  - `Granted` / `NoLock` → `safeOpen`;
  - `Denied` → closed, layout unchanged;
  - `onHomeHidden()` while unlocking keeps unlocking (research.md R2), and a later `Granted`
    still opens; a result when not unlocking is ignored;
  - launching from the Safe closes it and records `LaunchOrigin.InSafe`;
  - `onHomeHidden()` closes it;
  - put to / remove from the Safe save as user-initiated and end `canUndoReset`;
  - Reset empties the Safe, and Undo Reset restores it exactly (compare `pages`, `dock`,
    `folders`, `safe`; `revision` differs);
  - the request is ignored while a folder is open, during a drag or in edit mode.
- [X] T011 [P] [US1] Extend `T/ui/home/EmptyAreaMenuTest.kt`, or add
  `T/ui/home/IconContextMenuTest.kt` (Robolectric Compose), for contract rows M1–M4 and S10:
  - item set and order for grid, folder and Safe apps;
  - `menu_uninstall` is absent when `canUninstall` is false;
  - no "Edit Home Screen" in the app menu, but `menu_edit_home` still in the empty-area menu;
  - each item calls its callback.
- [X] T012 [US1] Write `A/SafeFlowTest.kt` (in-memory store set up as in `A/ResetFlowTest.kt`,
  plus a `SafeUnlockDriver` from T022 with a `FakeSafeAuthenticator` attached to the test
  activity; log markers `SAFEFLOW step=N`) for contract rows S1, S3, S5, S6, S7, S9, S10 and
  S12:
  - long-press an app, choose Put to Safe, and check its icon tag is gone;
  - three taps on `cell_0_19` with the authenticator set to Denied → no `safe_panel`;
  - set it to Granted, triple tap → `safe_panel` lists the app;
  - an empty Safe shows `safe_empty`;
  - long-press inside the Safe shows only `menu_remove_from_safe` and `menu_uninstall`, and a
    hold-and-move starts no drag;
  - tapping the app records a launch and closes the panel;
  - Reset → the app is back on the grid; Undo Reset → hidden again.

### Implementation for User Story 1

- [X] T013 [US1] Add `safe` to `M/layout/HomeLayout.kt` (`data-model.md` `HomeLayout.safe`,
  rule I8 in `validate()`).
- [X] T014 [US1] Update `M/layout/LayoutSnapshot.kt` and `M/layout/LayoutMigration.kt` per
  `data-model.md` `LayoutSnapshot.version` (3) and `LayoutSnapshot.safe`: encode/decode `safe`,
  and migrate v1/v2. Three existing tests fake a newer document by writing `"version":3`:
  `T/layout/LayoutSnapshotTest.kt:88`, `T/ui/home/HomeViewModelResetTest.kt:359` and
  `T/data/LayoutRepositoryPreResetTest.kt:207`. Change them to `CURRENT_VERSION + 1`, and fix
  any expectation that hard-codes version 2. T009 must pass.
- [X] T015 [US1] Update `M/layout/LayoutEngine.kt` per `data-model.md` "Layout transitions":
  - add `putToSafe` and `removeFromSafe`;
  - `removeApp`, `allApps`, `reset`/`initialise` and `reconcile` cover `safe`.

  T008 must pass.
- [X] T016 [P] [US1] Add `canUninstall` to `M/model/InstalledApp.kt` (`data-model.md`
  `InstalledApp.canUninstall`) and fill it in `M/data/source/LauncherAppsSource.kt` from
  `LauncherActivityInfo.applicationInfo.flags` (research.md R3).
- [X] T017 [P] [US1] Create `M/platform/SafeAuthenticator.kt` per research.md R2:
  - an interface with `suspend fun authenticate(): SafeAuth` (`Granted`, `Denied`, `NoLock`);
  - `PlatformSafeAuthenticator(activity)`, created and used only by `MainActivity`, never held
    by the view model (research.md R2 Ownership), using `KeyguardManager.isDeviceSecure` and
    `android.hardware.biometrics.BiometricPrompt` (API 30+ allowed authenticators; API 29
    `setDeviceCredentialAllowed(true)`), with title "Open Safe".

  Add `<uses-permission android:name="android.permission.USE_BIOMETRIC"/>` and
  `<uses-permission android:name="android.permission.REQUEST_DELETE_PACKAGES"/>` to
  `app/src/main/AndroidManifest.xml`. Without the second one, `ACTION_DELETE` from
  `AppLauncher.requestUninstall` closes silently on API 28+ (FR-011).
- [X] T018 [US1] Extend `M/ui/home/HomeUiState.kt` and `M/ui/home/HomeActions.kt`:
  - `safeOpen` and `safeUnlocking` (`data-model.md` UI state);
  - `LaunchOrigin.InSafe`;
  - actions `onPutToSafe(app)`, `onRemoveFromSafe(app)`, `onSafeRequested()`, `onCloseSafe()`;
    view-model entries `onSafeAuthResult(result)` and `onHomeHidden()` for `MainActivity`;
  - add an `is LaunchOrigin.InSafe -> false` branch to the exhaustive `when` in `decideReturn`,
    so the build stays green until T025.
- [X] T019 [US1] Implement the Safe in `M/ui/home/HomeViewModel.kt` per the `data-model.md`
  state diagram:
  - no authenticator in the view model: `onSafeRequested` sets `safeUnlocking`, and
    `onSafeAuthResult` moves to Open or Closed;
  - `onSafeRequested` is gated by `resetBlocked()` plus edit mode, an open Safe and an unlock in
    progress;
  - put to / remove from the Safe use the name comparator from T003 and are user-initiated
    saves;
  - launch from the Safe sets `LaunchOrigin.InSafe` and closes it;
  - `onHomeHidden()` closes an Open Safe but leaves Unlocking alone;
  - for SC-005, record `safePutStartedAtNanos` on Put to Safe. `HomeSurface` logs
    `SAFE put elapsedMs=…` through `AppDiagnostics` on the first frame drawn without the app,
    then clears it. This is the same pattern as 007's `resetStartedAtNanos` and
    `onResetFrameLogged`;
  - Reset closes an open Safe first.

  T010 must pass.
- [X] T020 [US1] Rework `M/ui/home/IconContextMenu.kt` per contract rows M1, M2 and S10:
  - items App info, Remove from Folder (folder apps only), Move icon, Uninstall (if
    `app.canUninstall`), Put to Safe;
  - a Safe variant with `menu_remove_from_safe` and Uninstall;
  - tags `menu_uninstall`, `menu_put_to_safe`, `menu_remove_from_safe`;
  - remove `onEditHomeScreen` from this menu and its callers in `M/ui/home/HomeScreen.kt`;
  - in `M/ui/home/HomeScreen.kt`, wire `onPutToSafe` and `onRemoveFromSafe`, and add a
    `menuInSafe` flag (next to `menuApp` and `menuFolderId`) that picks the Safe variant. A
    Safe long press must never set `menuFolderId`.

  T011 must pass.
- [X] T021 [US1] Add a Safe mode to `M/ui/folder/FolderOverlay.kt` and
  `M/ui/folder/FolderGrid.kt`. The Safe is not in `layout.folders`, so build a display-only
  `Folder` with `pages = safe.chunked(9)` (index maps) `.ifEmpty { listOf(emptyMap()) }`, since
  `Folder` needs at least one page. Add a launch-origin override so `FolderGrid` reports
  `LaunchOrigin.InSafe` instead of the hard-coded `InFolder`, and pass no-op drag callbacks.
  - title "Safe", no rename, tag `safe_panel`;
  - `safe_empty` "No apps in Safe" when empty;
  - long press opens the Safe menu, and no drag starts;
  - a tap launches with `LaunchOrigin.InSafe`.
- [X] T022 [US1] Connect it in `M/ui/home/HomeSurface.kt`, `M/ui/home/HomeScreen.kt` and
  `M/MainActivity.kt`:
  - `onTripleTapEmpty` → `onSafeRequested`;
  - render the Safe panel when `safeOpen`;
  - create `M/ui/home/SafeUnlockDriver.kt`, `SafeUnlockDriver(owner: LifecycleOwner,
    viewModel, authenticator)`, which `MainActivity` and `A/SafeFlowTest.kt` both use:
    - it collects `viewModel.state` in `owner.lifecycleScope` without
      `repeatOnLifecycle(STARTED)` gating;
    - it starts the authenticator only on a false → true change of `safeUnlocking` and never
      cancels it on stop (the API 29 credential screen stops the launcher);
    - it reports with `viewModel.onSafeAuthResult(…)`, or `Denied` if the owner is destroyed
      first;
    - it calls `viewModel.onHomeHidden()` on `ON_STOP` (FR-014a);
  - `MainActivity` creates it with `PlatformSafeAuthenticator(this)`.

  T012 must pass on the emulator (10 min timeout, watchdog on `SAFEFLOW`).

**Checkpoint**: US1 is complete and testable on its own.

---

## Phase 4: User Story 2 - The return animation plays once (Priority: P1)

**Goal**: no full-screen return card; a short bounce of the launch icon (research.md R4).

**Independent Test**: quickstart.md §3 step 5 (recording, 20 returns).

### Tests for User Story 2

- [X] T023 [P] [US2] Rewrite `T/ui/home/ReturnAnimationDecisionTest.kt` for contract rows
  R1–R3 (`data-model.md` UI state `returnAnimation`):
  - page/dock origin still in place → `Bounce`;
  - folder origin with the folder still open on the same page → `Bounce` on the app's icon in
    the folder;
  - moved app, origin not on the shown page, stale record, other window size or `InSafe` →
    `None`.

  Update `T/ui/home/HomeViewModelLaunchTest.kt`:
  - R5: the record is consumed once and gives `Bounce`. Rewrite the `ReturnAnimation.Shrink`
    expectation at :202 to `Bounce`;
  - the configuration-change test at :210–222 now expects `None` instead of `Fade`;
  - animations off (`MotionSettings { true }`) → `None`. That rule stays in
    `onLauncherVisible`; `decideReturn` gets no motion parameter.
- [X] T024 [P] [US2] Write `T/ui/home/ReturnBounceTest.kt` (Robolectric Compose) for contract
  rows R1 and R4:
  - with `returnAnimation = Bounce(page origin)`, no node `return_zoom` exists;
  - the icon's `graphicsLayer` scale peaks at ≤ 1.15 (use the main clock);
  - `onReturnAnimationFinished` is called within 400 ms.

### Implementation for User Story 2

- [X] T025 [US2] In `M/ui/home/HomeUiState.kt` and `M/ui/home/HomeViewModel.kt`:
  - replace `ReturnAnimation.Shrink` and `Fade` with `Bounce(origin, app)`;
  - `decideReturn` keeps its stale, size and bounds checks but returns `Bounce` or `None`;
  - delete `M/ui/home/ReturnZoomOverlay.kt` and its use in `M/ui/home/HomeScreen.kt`.

  T023 must pass.
- [X] T026 [US2] Add the bounce to `M/ui/components/AppIcon.kt` (a `bounce: Boolean` that runs
  one 1.0 → 1.12 → 1.0 scale over 300 ms, then calls back; amended from 360 ms to end within 400 ms). Pass the target from
  `M/ui/home/PageGrid.kt` (grid cells and the dock icons in `DockRow`), `M/ui/folder/FolderGrid.kt`
  (an open folder) and `M/ui/home/HomeSurface.kt`. Add `HomeActions.onReturnAnimationFinished`
  (today it is wired only to `ReturnZoomOverlay` in `HomeScreen.kt`), and pass
  `returnAnimation` to `FolderOverlay` as well. T024 must pass.

**Checkpoint**: US2 works on its own (verify in T039 step 5).

---

## Phase 5: User Story 3 - Double tap returns to the first page (Priority: P2)

**Goal**: double tap on empty space → page 1.

**Independent Test**: `A/HomeTapsTest.kt`.

- [X] T027 [US3] Write `A/HomeTapsTest.kt` (in-memory store seeded with a 3-page layout whose
  pages 0 and 2 leave cells 12–19 empty; it installs only the placed apps, so no reconcile
  insertion fills them; a recording fake `AppLauncher`; log markers `TAPS step=N`) for contract
  rows T6–T9:
  - from page index 2, two clicks on an empty cell 120 ms apart → `currentPage` 0;
  - on page 0 → no change;
  - on page index 2, a double tap on an app icon → `currentPage` stays 2 (the fake launcher
    records the taps);
  - with a folder open → no change.
- [X] T028 [US3] Implement `onDoubleTapEmpty` in `M/ui/home/HomeSurface.kt`: when
  `pagerState.currentPage > 0`, call `animateScrollToPage(0, animationSpec = if (reducedMotion) snap() else tween(durationMillis = 150))` (the default spring takes 400–500 ms and would break SC-002) and `actions.onPageChanged(0)`
  (research.md R5). After the scroll returns, log
  `taps: page0 shownMs=<now − second tap's uptimeMillis>` for SC-002. T027 must pass on the emulator (10 min timeout).

---

## Phase 6: User Story 4 - Grid order by name and camera in the dock (Priority: P2)

**Goal**: non-vendor apps A–Z by name; dock slot 4 = the default camera.

**Independent Test**: quickstart.md §3 step 2.

- [X] T029 [P] [US4] Write `T/ui/home/HomeViewModelNameOrderTest.kt` (Robolectric; fake source
  with labels that disagree with package order) for contract rows O5 and O7:
  - Reset and a fresh layout order non-vendor apps by label;
  - a new install and Remove from Safe insert by label;
  - an existing layout is not re-sorted when the app starts.

  Also rewrite the 007 tests that assume package order: in
  `T/ui/home/HomeViewModelResetTest.kt`, `labels never change the reset layout or its dock`
  becomes "labels decide the non-vendor order, never the dock"; in `A/ResetFlowTest.kt`, the
  expected grid uses the name comparator with the test's labels.
- [X] T030 [P] [US4] Update `T/platform/DockAppResolverTest.kt` for contract row O6:
  - replace the music cases in both `resolves system defaults in order…` and `ignores android
    resolver disambiguation…` (the `CATEGORY_AUDIO` fallback) with camera cases:
    `INTENT_ACTION_STILL_IMAGE_CAMERA` default → slot 3;
  - with no default, fall back to an `ACTION_IMAGE_CAPTURE` handler;
  - a music app is never chosen.
- [X] T031 [US4] In `M/ui/home/HomeViewModel.kt`, build the order with
  `AppOrder.comparator({ appsByKey[it]?.label }, Locale.getDefault())` and pass it to
  `LayoutEngine.reset`, `reconcile` and `insertSorted` / `removeFromSafe`. The dock-resolver
  pre-sort keeps `AppOrder.byPackage` (007 O3: labels never pick the dock). T029 must pass.
- [X] T032 [US4] In `M/platform/DockAppResolver.kt`, replace `MUSIC_PLAYER` with `CAMERA`
  (`data-model.md` `DockCategory`, research.md R7). Delete `queryAudioCategoryPackages` and
  the `APP_MUSIC` `<queries>` entry. Add `<queries>` for
  `android.media.action.STILL_IMAGE_CAMERA` and `android.media.action.IMAGE_CAPTURE` in
  `app/src/main/AndroidManifest.xml`. T030 must pass.

---

## Phase 7: User Story 5 - Folder icon preview (Priority: P3)

**Goal**: 2 × 2 preview for 1–4 apps, 3 × 3 otherwise; added order.

- [X] T033 [P] [US5] Write `T/layout/FolderOrderTest.kt` for contract row F4 (`data-model.md`
  Folder rules F-A1–F-A4) and `T/ui/components/FolderIconPreviewTest.kt` (Robolectric
  Compose) for F1–F3:
  - tag `folder_preview_2x2` with 4 slots for 1–4 apps;
  - 3 × 3 for 5–9 apps;
  - the first 9 added for 12 apps.
- [X] T034 [US5] Implement the 2 × 2 / 3 × 3 switch in `M/ui/components/FolderIcon.kt`
  (`data-model.md` `Folder` preview grid; the 2 × 2 mini-icons scale up to fill the same
  inset; tag the 2 × 2 grid `folder_preview_2x2`). Re-record the affected goldens with
  `./gradlew :app:recordRoborazziDebug --tests '*Screenshot*'`, and check the folder tiles by
  eye. T033 must pass.

---

## Phase 8: User Story 6 - Dock reaches the bottom edge (Priority: P3)

**Goal**: the shelf's front face is drawn down to the screen's bottom edge.

- [X] T035 [P] [US6] Add a case to `T/ui/HomeGridScreenshotTest.kt` that stacks `DockShelf`
  (with `bottomExtensionPx` equal to 48 dp) and `DockRow`, both offset to `dockIconTop` as
  `HomeSurface.kt` does (contract row D1; `HomeSurface` reads real insets that the test cannot
  fake). The shelf's front face must reach the bottom of the image, and the `dock_N` tag bounds
  (set by `DockRow`) must equal those of the no-extension case.
- [X] T036 [US6] In `M/ui/home/DockShelf.kt`, add `bottomExtensionPx` and draw the front face
  that much further down without clipping (research.md R9). Pass `navigationBars.bottom` plus
  the surface's bottom padding from `M/ui/home/HomeSurface.kt`. Re-record the dock goldens.
  T035 must pass.

---

## Phase 9: Polish & Cross-Cutting Concerns

- [X] T037 Record the full JVM suite and goldens in `build/008/unit.txt` with
  `./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug` (9 min timeout, watchdog). The test count must be ≥ T001's plus the new tests.
- [X] T038 Record the full connected suite on the emulator in `build/008/connected.txt` with
  `./gradlew :app:connectedDebugAndroidTest` (20 min timeout,
  watchdog on `SAFEFLOW`, `TAPS`, `RESETFLOW` and failure lines).
- [X] T039 Run quickstart.md §3 on the emulator into `build/008/device-check.md`. Each adb step
  runs under `timeout 30` (`screenrecord` 60) and appends `CHECK008 step=N` to
  `build/008/device-check.log`. A monitor watches that log and the run is stopped if a step
  exceeds 3× its budget.
  The step numbers match quickstart §3:
  1. install and set the home role;
  2. order and camera dock (SC-003, SC-004);
  3. double tap (SC-002), with the taps sent in one shell: 20 double taps from page 2, each
     checked by a `taps: page0 shownMs=` line under 500 and page 1 shown. Then 20 triple taps
     from page 2 (no screen lock yet, so the Safe opens directly, FR-014). Each needs a
     `taps: Triple` line, and a uiautomator dump showing the Safe ("Safe" title or "No apps in
     Safe"). Then Back closes the Safe, and the page must still be 2;
  4. the Safe with a real PIN via `locksettings` (the PIN is cleared by a trap), including the
     triple tap, cancel, relock after a launch, and Reset/Undo. SC-005 repeats: 10 × (Put to
     Safe, timed by the in-app `SAFE put elapsedMs=` log line from T019, then unlock, then the
     app listed in the Safe, then Reset, then the app on the grid by its content-desc (label) in
     a uiautomator dump), and 10 Back-cancels that leave the Safe closed. `uiautomator` cannot
     see Compose test tags and is too slow to time 0.5 s. Also choose Uninstall
     on a user app: `dumpsys activity activities` must show the package installer's uninstall
     dialog. Press Back to cancel, and check the app is still installed (FR-011);
  5. 20 returns, each a short clip from `scripts/record-launches.sh`, plus a contact sheet
     (SC-001). First update the script: record 5 s per return (`--time-limit 5`) and sample the
     sheet over 1.0–4.0 s (`-ss 1.0 -t 3.0`, `fps=6`, `tile=18x1`), because the home screen only
     shows about 1.5 s after Home (research.md R4). Check each sheet by eye for no full-screen
     card and one bounce. Tally `Bounce`/`None` instead of `Shrink`/`Fade`; make
     `OUT` overridable (default stays `build/006`); add `SKIP_GUARD=1` to skip the backup,
     `installDebug` and restore on the emulator. Run it with
     `OUT=build/008 RUNS=20 ROTATED=0 SKIP_GUARD=1`, so no rotated run makes a record stale.
     This step has its own budget: about 10 min, capped at 20 min, with a watchdog on its
     `[rec] run` lines;
  6. dock screenshots in gesture and 3-button navigation (SC-007), then restore gestural;
  7. folder previews (SC-006).
- [X] T040 Back up the Pixel's v2 layout in `build/device-guard/` first. Every adb and guard
  command in this task runs with `ANDROID_SERIAL=57021FDCR0068L` (the default for other tasks
  is the emulator), as in quickstart §4:
  `adb install -r build/008/pre008-debug.apk` over the release build (same debug keystore, data
  kept; a pre-008 build, so the home restart does not migrate to v3), then
  `scripts/device-data-guard.sh backup`. Never use `installDebug` here: the 008 debug build
  would save v3 before the backup. The update migrates the owner's v2 layout to v3 one way.
  Then build `./gradlew :app:assembleRelease`, install it on the Pixel
  (`ANDROID_SERIAL=57021FDCR0068L adb install -r …`) and set the home role. Keep the backup for
  `restore` if the layout does not load writable. Screenshot to
  `build/008/release_home.png`, and confirm the owner's layout is unchanged apart from the
  dock edge and the folder previews.

---

## Dependencies & Execution Order

### Phase Dependencies

- Setup (T001) → Foundational (T002–T007) → user stories.
- US1 needs T002–T007. US3 needs T004–T007. US4 needs T002–T003, and T019 for its Remove from
  Safe case in T029. US2 needs T018 (`LaunchOrigin.InSafe`) and edits files US1 and US3 also
  edit, so build it after US1. US5 and US6 need only T001.
- Polish (T037–T040) comes after every story it covers.

### Within Each Story

- Tests first, with compile stubs (see **Tests** above); see them fail.
- US1: T013 → T014 → T015 (engine), T016/T017 in parallel, then T018 → T019 → T020 → T021 → T022.
- US2: T025 → T026. US4: T029–T031 after T019 (T029 tests Remove from Safe by label).

### Parallel Opportunities

- T002 ∥ T004 (foundational tests).
- T008 ∥ T009 ∥ T010 ∥ T011 (US1 tests); T016 ∥ T017.
- US5 and US6 can be built in parallel with US1 by different people. They touch other files,
  except `HomeSurface.kt` and `DockShelf.kt`, which T022, T028 and T036 edit in turn.
- US2 runs after US1: T025 and T026 edit `HomeUiState.kt`, `HomeViewModel.kt`, `HomeScreen.kt`,
  `PageGrid.kt`, `FolderGrid.kt` and `FolderOverlay.kt`, which T006 and T018–T021 also edit.

## Parallel Example: User Story 1

```text
T008 LayoutEngineSafeTest  ∥  T009 LayoutSnapshotSafeTest  ∥  T010 HomeViewModelSafeTest  ∥  T011 menu tests
T016 InstalledApp.canUninstall  ∥  T017 SafeAuthenticator
```

## Parallel Example: P3 stories

```text
T033 FolderOrderTest/FolderIconPreviewTest  ∥  T035 dock inset golden
```

## Implementation Strategy

### MVP First (User Story 1 only)

T001–T022, then T037/T038 for that scope: the Safe works end to end with a real unlock.

### Incremental Delivery

US1 → US2 (visible bug) → US3 → US4 → US5 → US6, each verified on the emulator before the next.
The release build goes to the Pixel once, at the end (T040).

## Coverage

| Requirement | Tasks |
|-------------|-------|
| FR-001 | T004, T005, T027, T028 |
| FR-002 | T004, T005, T007, T012, T022 |
| FR-003 | T007, T010, T027 |
| FR-004 | T002, T003, T029, T031 |
| FR-005 | T030, T032 |
| FR-006 | T033, T034 |
| FR-007 | T033 |
| FR-008 | T023, T024, T025, T026, T039 |
| FR-009 | T035, T036, T039 |
| FR-010 | T011, T020 |
| FR-011 | T011, T016, T020 |
| FR-012 | T008, T015, T019 |
| FR-013 | T008, T012, T013 |
| FR-014 | T010, T017, T019, T022, T039 |
| FR-014a | T010, T019, T022, T039 |
| FR-015 | T011, T012, T020, T021 |
| FR-016 | T008, T010, T012, T015 |
| FR-017 | T009, T014 |
| FR-018 | T008, T015 |
| FR-019 | T010, T019 |
| SC-001 | T039 |
| SC-002 | T027, T039 |
| SC-003 | T029, T039 |
| SC-004 | T030, T039 |
| SC-005 | T012, T039 |
| SC-006 | T033, T039 |
| SC-007 | T035, T039 |

## Notes

- Never regenerate this file once tasks are checked; edit open tasks and add new IDs.
- No git repository: nothing is committed.
- Emulator first: if `emulator-5554` disappears, boot it again before rerunning.
