---

description: "Task list for 007 Vendor-First App Order, Reset and Undo Reset"
---

# Tasks: Vendor-First App Order, Reset and Undo Reset

**Input**: Design documents from `/specs/007-vendor-first-app-order/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/reset-order-contract.md, quickstart.md

**Tests**: Included. The plan and quickstart name the JVM and connected tests that prove each
contract row. Write each test before its implementation and see it fail first.

**Organization**: Tasks are grouped by user story so each story can be built and tested on its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an open task)
- **[Story]**: US1 Reset and Undo Reset, US2 sorted insertion, US3 fresh layout

## Path Conventions

- `M/` = `app/src/main/kotlin/dev/klarheit/launcher/`
- `T/` = `app/src/test/kotlin/dev/klarheit/launcher/`
- `A/` = `app/src/androidTest/kotlin/dev/klarheit/launcher/`
- Run tests with `JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`
  and `ANDROID_SERIAL=57021FDCR0068L`. Use a hard timeout for each Gradle run (JVM 9 min;
  connected: 10 min for `ResetFlowTest` alone, 20 min for the full suite in T022) and a watchdog.

---

## Phase 1: Setup

**Purpose**: Record a baseline. Device tasks (T014, T022, T023) each guard the owner's data themselves.

- [X] T001 Record the full JVM baseline with `./gradlew :app:testDebugUnitTest` (JDK 21, 9 min timeout; see quickstart.md §1) in `build/007/baseline.txt`. No device work here.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: The single sort rule and the Reset transition. US1 and US3 both use them.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T002 [P] Write `T/layout/AppOrderTest.kt`:
  - covers contract O1–O3, `data-model.md` `AppClass.isVendor`, and every rank of the
    `data-model.md` `AppOrder` comparator (`isVendor`, `packageName` ignoring case, exact
    `packageName`, `userSerial`, `className`);
  - covers the contract examples (`com.googlefan.app` is not a vendor app,
    `android.autoinstalls.config.google.nexus` is);
  - checks the order stays the same under `Locale.setDefault(Locale("tr"))`.
- [X] T003 [P] Write `T/layout/LayoutEngineResetTest.kt`:
  - covers contract R1–R3 and V1: a layout with folders, pinned gaps and a custom dock resets
    to 0 folders, 0 gaps and the given preferred dock;
  - the grid is sorted and packed from page 0, cell 0, with `ceil(n/20)` pages;
  - the result's `pages`, `dock` and `folders` equal those of the fresh-install layout for the
    same apps (layout equality ignores `revision`, which is not persisted; contract V2);
  - the revision is the previous revision + 1.
- [X] T004 Implement `M/layout/AppOrder.kt` per research.md R1–R2: `object AppOrder` with
  `isVendor(packageName)` (`data-model.md` `AppClass.isVendor`) and
  `val comparator: Comparator<AppKey>` (`data-model.md` `AppOrder` ranks 1–5). Use no Android
  types. T002 must pass.
- [X] T005 Add `LayoutEngine.reset(previous: HomeLayout, installed: List<AppKey>, preferredDock: List<AppKey?>, order: Comparator<AppKey> = AppOrder.comparator)` in `M/layout/LayoutEngine.kt`:
  - It calls `initialise(installed.distinct().sortedWith(order), preferredDock)` and sets the
    revision to `previous.revision + 1` (research.md R3).
  - T003 must pass.

**Checkpoint**: The order and Reset transitions are pure and covered on the JVM.

---

## Phase 3: User Story 1 - Reset the home screen on request (Priority: P1) 🎯 MVP

**Goal**:

- The empty-area menu offers **Reset**, which asks for confirmation and gives a sorted
  fresh-install home screen.
- **Undo Reset** restores the previous home screen until the next change the person makes,
  across restarts.

**Independent Test**:

- On a hand-arranged home screen with a folder and a custom dock, run Reset → Cancel (nothing
  moves), then Reset → confirm.
- The grid reads vendor apps first, then the other apps, each in package order; there are no
  folders and the dock is the default.
- Undo Reset brings everything back; after one more move, Undo Reset is gone.

### Tests for User Story 1

- [X] T006 [P] [US1] Write `T/data/LayoutRepositoryPreResetTest.kt`, using a temp-file DataStore
  as in the 005 tests, but under Robolectric (`@RunWith(AndroidJUnit4::class)`,
  `@Config(sdk = [36])`, as `HomeViewModelLaunchTest` does): the repository's newer-version path
  calls `AppDiagnostics.log` → `Log.d`, which a plain JVM test cannot run:
  - `resetTo(previous, new)` stores `data-model.md` `PreResetSnapshot.key` and
    `PreResetSnapshot.content` together with the new layout (contract R4);
  - `hasPreReset` emits true;
  - `save(userInitiated = true)` clears the key; `save(userInitiated = false)` keeps it
    (contract U4–U5);
  - `readPreReset()` returns the stored layout; `undoTo(layout)` saves it as the layout and
    removes the key in the same write;
  - an undecodable or newer-version copy is removed from the store when read by `hasPreReset`,
    which emits false;
  - a copy whose stored layout fingerprint no longer matches `layout_snapshot` (the layout was
    saved by an older build) is removed and `hasPreReset` emits false (contract U6);
  - `save(userInitiated = false)` while a valid copy exists updates the fingerprint, so the copy
    stays;
  - an older-build layout (string changed without the fingerprint) followed by
    `save(userInitiated = false)` before anything collects `hasPreReset` still drops the copy
    (contract U6);
  - `resetTo` and `undoTo` are skipped while the store is locked (newer version) and not
    unlocked: seed a newer-version `layout_snapshot` and collect `repository.load.first()` (it
    must be `Ready` with `readOnly = true`) before calling them, because `writesLocked` is set only
    while `load` is collected;
  - with a newer-version `layout_snapshot`, collecting `hasPreReset` emits false and removes
    nothing;
  - `readPreReset()` returns null on a fingerprint mismatch; `undoTo` on a stale copy leaves
    `layout_snapshot` unchanged, removes the copy and fingerprint, and returns false;
  - `undoTo` skipped by the write-lock gate changes nothing and returns false; a successful
    `undoTo` returns true;
  - everything survives a new repository instance on the same file (U3): create the `File`
    once, open the first store in its own `CoroutineScope`, `cancel()` and `join()` that scope,
    then open the second store and `LayoutRepository` on the same `File` in a new scope (DataStore
    refuses two active stores on one file, and `newFile` refuses an existing name).
- [X] T007 [P] [US1] Write `T/ui/home/HomeViewModelResetTest.kt` (Robolectric, fake sources as in
  `HomeViewModelLaunchTest.kt`):
  - `onReset()` gives the R1–R2 layout, and `state.canUndoReset` becomes true;
  - `onUndoReset()` restores the pre-reset `pages`, `dock` and `folders` exactly (U1; equality
    ignores `revision`, contract V2);
  - with an app uninstalled or installed in between, it drops the removed app and inserts the
    new one (U2);
  - a move after the reset makes `canUndoReset` false (U4);
  - an install or uninstall reconcile after the reset keeps it true (U5);
  - with a newer-version (read-only) stored layout, `state.canReset` is false and `onReset()`
    changes nothing (contract M5);
  - `onReset()` during a drag or with a folder open does nothing (contract M6);
  - `onUndoReset()` with no stored copy does nothing;
  - `onReset()` before the stored layout and the apps have loaded does nothing;
  - `onUndoReset()` during a drag, with a folder open, or with a read-only store does nothing;
  - a read-only store that later turns `Missing` makes `canReset` true again (contract M7);
  - renaming apps (different labels, same keys) gives the same Reset layout, including the dock
    (contract O3). Use a fake `DockAppResolver` that returns the first matching key in the order
    it is given, so passing keys in label order would fail the test;
  - V1 holds after every step.

  Use explicit package names or `AppOrder.comparator` for expected orders: `LayoutFixtures.app(n)`
  sorts as text (`app10` before `app2`).
- [X] T008 [P] [US1] Extend `T/ui/home/EmptyAreaMenuTest.kt`:
  - the menu shows `menu_reset` with contentDescription "Reset" (M1);
  - it shows `menu_undo_reset` / "Undo Reset" only when `canUndoReset` (M2);
  - it hides `menu_reset` when `canReset` is false (M5);
  - the confirmation dialog has the title "Reset Home Screen?" and the buttons `reset_confirm`
    and `reset_cancel` (M3);
  - `reset_confirm` calls `actions.onReset` once and closes the dialog (M3);
  - Cancel and dismiss call no reset callback (M4);
  - M6: compose `HomeSurface` from a `mutableStateOf(HomeUiState(...))` with no drag, then set
    `drag` (and, in a second case, `openFolderId`) after the first composition, then long-press
    the band: `empty_area_menu` does not show. Setting the state before composing would not catch
    a stale gesture lambda.

### Implementation for User Story 1

- [X] T009 [US1] Extend `M/data/LayoutRepository.kt` per research.md R4 (`data-model.md`
  `PreResetSnapshot.key`, `PreResetSnapshot.content`, lifecycle diagram). T006 must pass.
  - Add key `PRE_RESET_KEY = stringPreferencesKey("pre_reset_snapshot")`.
  - Add key `PRE_RESET_FINGERPRINT_KEY = stringPreferencesKey("pre_reset_layout_fingerprint")`
    (`data-model.md` `PreResetSnapshot.fingerprint`).
  - **Fingerprint rule**: encode a layout once into a local string, write exactly that string,
    and store the SHA-256 (hex) of its UTF-8 bytes. Never re-encode for the hash: `encode`
    embeds a save timestamp. A missing `layout_snapshot` counts as a mismatch.
  - **Stale-copy check**: a private helper, run at the start of every `edit` that touches these
    keys, compares the stored fingerprint with the hash of the stored `layout_snapshot`; on a
    mismatch or a missing layout it removes the copy and the fingerprint before doing anything
    else.
  - Add `val hasPreReset: Flow<Boolean>`: true only when the copy decodes as a supported version
    and the fingerprint matches. Otherwise it removes both keys inside its own `edit`, re-checking
    there (so it never removes a copy `resetTo` has just written), and emits false.
    - While `layout_snapshot` decodes as `NewerVersion` (read-only store), it emits false and
      removes nothing.
    - Read errors: `.catch { if (it is IOException) emit(false) else throw it }`; a failed read is
      never treated as a mismatch, and the cleanup `edit` is wrapped in `runCatching`.
  - Add `suspend fun resetTo(previous: HomeLayout, layout: HomeLayout)`, which writes the layout,
    the copy and the fingerprint in one `edit`. It uses the same gate as
    `save(userInitiated = true)`: skipped while `writesLocked && !writesUnlocked`.
  - Add `suspend fun readPreReset(): HomeLayout?`, which decodes the copy without removing it and
    returns null when it is bad or its fingerprint does not match.
  - Add `suspend fun undoTo(layout: HomeLayout): Boolean`, which writes the restored layout and removes
    the copy and the fingerprint in one `edit` (research.md R4), with the same gate as `resetTo`.
    When its stale check drops the copy inside that `edit`, it writes nothing else and returns
    false (so the caller keeps the current layout).
  - In `save`, in the same `edit`: run the stale-copy check first; then, when `userInitiated` is
    true, remove the copy and the fingerprint; otherwise, while a copy remains, set the
    fingerprint to the hash of the string just written.
- [X] T010 [US1] Add `canUndoReset: Boolean = false`, `canReset: Boolean = true` and
  `resetStartedAtNanos: Long? = null` to `M/ui/home/HomeUiState.kt` (`data-model.md`
  `PreResetSnapshot` → `canUndoReset`), and add `onReset: () -> Unit = {}`,
  `onUndoReset: () -> Unit = {}` and `onResetFrameLogged: () -> Unit = {}` to
  `M/ui/home/HomeActions.kt`.
- [X] T011 [US1] Implement Reset and Undo Reset in `M/ui/home/HomeViewModel.kt`. T007 must pass.
  - **Collecting the flags**: collect `layoutRepository.hasPreReset`; update `canReset =
    !stored.readOnly` on every `LayoutLoad.Ready` emission (not only the first one, which the
    `!layoutKnown` branch handles), and `canReset = true` on `LayoutLoad.Missing`. Publish `canReset` and `canUndoReset = hasPreReset && canReset`.
  - **`onReset()`**:
    - return early unless `layoutKnown && appsLoaded`, and when `!canReset`, `drag != null` or
      `openFolderId != null` (contract M5, M6);
    - resolve the preferred dock with
      `dockAppResolver?.resolvePreferredDock(installedKeys.sortedWith(AppOrder.comparator))`, so
      labels never affect it (contract O3);
    - build the layout with `LayoutEngine.reset(layout, installedKeys, dock)`;
    - set `layout`, reset `currentPage` to 0;
    - publish, then call `layoutRepository.resetTo(previous, new)` (after `unlockWrites()`).
  - **`onUndoReset()`**:
    - return early under the same conditions as `onReset()`, and when `!canUndoReset`;
    - `readPreReset()`; when it returns null, do nothing;
    - otherwise `LayoutEngine.reconcile(restored, installedKeys)`;
    - set `layout` and publish;
    - save with `layoutRepository.undoTo(reconciled)` (after `unlockWrites()`), which also
      removes the undo copy in the same write; if it returns false, put back the previous
      layout and publish.
  - **Errors**: a failed save shows the existing snackbar "Couldn't save the home screen".
  - **Timing**: set `resetStartedAtNanos = System.nanoTime()` at the top of `onReset()` and
    publish it with the reset layout; `onResetFrameLogged()` clears it. `HomeSurface` logs
    `RESET elapsedMs=<n> apps=<count>` through `AppDiagnostics` from a
    `LaunchedEffect(state.resetStartedAtNanos)` with `withFrameNanos`, only when the field is
    non-null, then calls `actions.onResetFrameLogged`, i.e. when the first frame of
    the reset layout is drawn (SC-005). Add a JVM case to T007: `onReset()` with 150 fake keys
    publishes in under 200 ms (the engine part of the 1 s budget).
- [X] T012 [US1] Add **Reset** and **Undo Reset** to `M/ui/home/EmptyAreaMenu.kt` per research.md
  R6 and contract M1–M4. T008 must pass.
  - Add `DropdownMenuItem`s `menu_reset` and `menu_undo_reset`. Reset shows only when the new
    parameter `canReset` is true, Undo Reset only when `canUndoReset` is true. Each item has a
    contentDescription.
  - Add `confirmReset: Boolean = false` to `EmptyAreaMenuState` and a 4th entry to its `Saver`,
    read with `getOrNull(3)` so state saved by the old 3-entry form still restores.
  - Add a `ResetConfirmDialog(onConfirm, onDismiss)` composable (Material 3 `AlertDialog`):
    - title: "Reset Home Screen?";
    - text: "All folders are deleted, the dock returns to its default apps, and apps are sorted
      with Google and Android apps first.";
    - buttons: `reset_confirm` "Reset" and `reset_cancel` "Cancel".
- [X] T013 [US1] Wire the menu in `M/ui/home/HomeSurface.kt`:
  - Pass `state.canReset` and `state.canUndoReset`.
  - Open the menu only when `!state.editMode && currentDrag == null && currentOpenFolder == null`
    (contract M6). Use the existing `currentDrag` (`rememberUpdatedState(state.drag)`, moved above
    the `openEmptyAreaMenu` lambda) and a new
    `val currentOpenFolder by rememberUpdatedState(state.openFolderId)`: the `pointerInput` blocks
    in `PageGrid.kt` are keyed on `editMode` only, so they keep an old `state` capture.
  - **Reset**: sets `menu = EmptyAreaMenuState(confirmReset = true)` (anchor null, so the menu
    closes). `HomeSurface` renders `ResetConfirmDialog` when `menu.confirmReset`, next to
    `BackgroundPicker`; confirming calls `actions.onReset`, and both buttons close it.
  - **Undo Reset**: calls `actions.onUndoReset` and closes the menu.
  - Add the `RESET elapsedMs=` frame log described in T011 (`LaunchedEffect(state.resetStartedAtNanos)`
    with `withFrameNanos`, only when non-null, then `actions.onResetFrameLogged`).
  - Then wire `onReset`, `onUndoReset` and `onResetFrameLogged` to the view model where `HomeActions` is built, in
    `M/ui/home/HomeScreen.kt`.
- [X] T014 [US1] Write the connected test `A/ResetFlowTest.kt`, following quickstart.md §2 and
  the `FolderDragOutTest.kt` setup (in-memory store; the device's real layout is never opened):
  - Seed apps that include `com.google.*` and `com.android.*` keys as well as `com.example.*`
    keys, a folder, and every seeded app placed, so start-up reconcile inserts nothing.
  - Pass a fake `DockAppResolver` that returns exactly 4 non-null `com.example.*` keys (seed at
    least 4 such apps), so no dock slot falls back to a vendor app; seed at least 3 vendor keys,
    so the vendor block is on the grid; assert a vendor key is at cell 0.
  - Keep the seed to at most 19 grid apps after Reset (at most 23 apps in total), so the sorted
    grid fits on page 1 with `cell_0_19` empty; every long-press targets `cell_0_19`.
  - Read the grid order through the `cell_0_N` tags (N = 0..19), each holding one
    `icon_${key.stableId}` node; never collect all `icon_*` nodes, because the dock uses the same
    tag.
  1. Long-press `cell_0_19`, tap `menu_reset`, then `reset_cancel`: the layout is unchanged.
  2. Capture `viewModel.state.value.layout`, long-press `cell_0_19` again, then `menu_reset` →
     `reset_confirm`: the
     `icon_${key.stableId}` nodes in `cell_0_N` order (not `contentDescription`s, which are labels)
     match the installed apps sorted by `AppOrder` minus the dock (vendor block first), and
     there are no folders.
  3. Wait until `canUndoReset` is true (asynchronous store write), then long-press and tap
     `menu_undo_reset`; `waitUntil` the layout's `pages`, `dock` and `folders` equal the captured
     layout (contract V2) and `canUndoReset` is false (both asynchronous). Then long-press an empty cell of the restored seed (seed it with `cell_0_19` empty), assert
     `menu_reset` is shown (the menu really opened), and check `menu_undo_reset` is absent (U4:
     Undo Reset itself ends the window).
  4. `menu_reset` → `reset_confirm` again, wait until `canUndoReset` is true, drag `cell_0_0` onto
     `cell_0_1` (an app-on-app drop creates a folder through `onDragEnd`, a user-initiated change;
     `cell_0_19` stays empty; do not assert where the icons end up), wait until
     `canUndoReset` is false (asynchronous store write), then long-press `cell_0_19`, assert
     `menu_reset` is shown, and check `menu_undo_reset` is absent (U4: a move ends the window).

  Log a `RESETFLOW step=N` marker at each step. Run it only through T022, which guards the
  device data.

**Checkpoint**: US1 is fully usable and testable on its own (MVP).

---

## Phase 4: User Story 2 - A new app goes to its sorted place (Priority: P2)

**Goal**: A newly installed app is inserted before the first grid app that sorts after it. The
rest of the grid after it is packed; nothing before it moves.

**Independent Test**: On a sorted grid with empty cells and a folder after the middle, install
`com.example.notes`:

- it sits between its package neighbours;
- the cells before it are unchanged;
- after it there are no empty cells and the order is kept, with the folder moved along.

### Tests for User Story 2

- [X] T015 [P] [US2] Write `T/layout/LayoutEngineInsertSortedTest.kt`, covering contract I1–I5
  and V1 and spec US2 scenarios 1–6:
  - insertion in the middle;
  - overflow onto the next page and onto a new page;
  - a vendor app lands in the vendor block;
  - empty cells and pinned gaps after the point are closed, and those before it are kept;
  - a folder after the point moves along with its contents unchanged;
  - with no later app, the new app goes right after the last item;
  - the new app is never placed in the dock or in a folder.

  Spec scenarios count pages and cells from 1; the engine counts from 0 (spec cell 9 = engine
  cell 8). Use explicit package names: `LayoutFixtures.app(n)` sorts as text.
- [X] T016 [P] [US2] Update `T/layout/ReconciliationTest.kt`: replace the append expectations
  (`install appends after the last occupied cell and skips pinned gaps`,
  `appending after a full twenty-cell page spills onto page two cell zero`) with the
  sorted-insertion expectations. Add a case where 3 apps added in one reconcile end up in
  `AppOrder` order (I4). The removal tests stay unchanged. Expected orders come from
  `AppOrder.comparator`, not numeric order: `LayoutFixtures.app(n)` (in
  `T/LayoutFixtures.kt`) gives `com.example.app$n`, so `app24` sorts before `app4`.

### Implementation for User Story 2

- [X] T017 [US2] Implement `LayoutEngine.insertSorted(layout, app, order = AppOrder.comparator)`
  in `M/layout/LayoutEngine.kt` per research.md R5 and `data-model.md` Layout transitions
  `insertSorted`.
  - Flatten the grid in reading order.
  - The target is the first `ItemRef.App` that sorts after the new app.
  - Keep the cells and `pinnedGaps` before the target as they are.
  - Re-pack `[app] + later items` from the target cell, clearing `pinnedGaps` from that cell on.
  - Spill onto later pages and add pages as needed.
  - Finish with `withoutEmptyPages().reindexPages().validate().bump()`.

  T015 must pass.
- [X] T018 [US2] Change `LayoutEngine.reconcile(layout, installed, order = AppOrder.comparator)`
  in `M/layout/LayoutEngine.kt`:
  - Removal is unchanged.
  - Then insert the apps missing from the layout, sorted by `order`, with `insertSorted`.
  - Delete `appendNewApp` and update every caller (`grep -rn appendNewApp app/src`).

  T016 and T007 (U2) must pass.

**Checkpoint**: US1 and US2 both work. New installs keep a sorted grid sorted.

---

## Phase 5: User Story 3 - A fresh home screen starts in vendor-first order (Priority: P3)

**Goal**: The first start, or a missing or corrupt saved layout, gives the same layout as Reset.

**Independent Test**: Start the view model with no stored layout. Its layout equals
`LayoutEngine.reset` for the same installed apps and preferred dock.

- [X] T019 [P] [US3] Add a test to `T/ui/home/HomeViewModelResetTest.kt`: with a missing layout
  document, await the first published layout that holds every installed app (as
  `HomeViewModelLaunchTest`'s `await("layout reconciled")` does; an empty layout is published
  while the apps load), then its `pages`, `dock` and `folders` equal the R1–R2 layout
  (contract R3, V2) and `canUndoReset` is false.
- [X] T020 [US3] In `M/ui/home/HomeViewModel.kt` `reconcileIfPossible`, replace
  `LayoutEngine.initialise(installedKeys, preferredDock)` with
  `LayoutEngine.reset(layout, installedKeys, preferredDock)`, and resolve `preferredDock` from
  `installedKeys.sortedWith(AppOrder.comparator)`. Keep `persist(userInitiated = false)`
  (research.md R7). T019 must pass.

**Checkpoint**: All three stories work on their own.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T021 Run the full JVM suite and the goldens into `build/007/unit.txt`, with a 9 min timeout and a watchdog:
  `./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug`. Compare with
  `build/007/baseline.txt`. Re-record goldens only if the menu golden changed on purpose.
- [X] T022 Run the full connected suite on the Pixel into `build/007/connected.txt`, with a 20 min
  timeout (about 8 min expected) and a watchdog, as one self-contained block (quickstart.md §2):
  1. `./gradlew :app:installDebug` (the release build is not debuggable, so the guard's `run-as`
     needs the debug build first; same signing key, data kept);
  2. `scripts/device-data-guard.sh backup`;
  3. `./gradlew :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`;
     `ResetFlowTest` and all existing tests must pass;
  4. `adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher` (safety net:
     the guard's restore waits for the launcher to take focus);
  5. `scripts/device-data-guard.sh restore`.

  Steps 4–5 run whatever step 3 returns (from a `trap … EXIT` or after recording Gradle's exit
  status); only then does the task fail on that status. A watchdog kill also ends in steps 4–5.
- [X] T023 Run the device checks from `quickstart.md` §3 into `build/007/device-check.md`:
  - first `./gradlew :app:installDebug`, then `scripts/device-data-guard.sh backup`
    (restored in T024);
  - drive Reset with `uiautomator`/`adb shell input` on the installed launcher, then dump the
    layout and compare it with the sorted launcher activities (SC-001);
  - check Undo Reset is still offered after `am force-stop` (U3);
  - install the probe APK (I1–I3, SC-004): a minimal no-code app with package
    `com.example.sortprobe` and one launcher activity, linked with `aapt2` from a
    manifest in `build/007/sortprobe/` and signed with `apksigner` (debug key), then uninstall it;
  - run Undo Reset (SC-007);
  - read `RESET elapsedMs=` (first frame of the reset layout) from `adb logcat` and record it
    with the Pixel's launcher app count (SC-005 on the real device; the 150-app engine budget is
    covered by T007).
- [X] T024 Restore the owner's data with `scripts/device-data-guard.sh restore` (pairs with
  T023's backup). Build the
  release with `./gradlew :app:assembleRelease`, install it with `adb install -r`, and confirm
  that `dev.klarheit.launcher` holds the home role. Save a screenshot to
  `build/007/release_home.png`.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none.
- **Foundational (Phase 2)**: after Setup. Blocks all stories.
- **US1 (Phase 3)**: after Phase 2.
- **US2 (Phase 4)**: after Phase 2. It is independent of US1, except that T018 also turns T007's
  U2 case green.
- **US3 (Phase 5)**: after Phase 2. T019 adds to the file created by T007, so do it after T007.
- **Polish (Phase 6)**: after all stories.

### Within Each Story

- Tests come before the implementation and must fail first.
- In US1, do the repository (T009) and the state/actions (T010) before the view model (T011),
  and the view model before the UI wiring (T012–T013). The connected test (T014) comes last and
  runs on the device only inside T022.
- Device data: each device block is install debug → backup → run → restore. T022 is
  self-contained; T023's backup is restored by T024. Never take a second backup before the first
  is restored (the guard refuses).
- In US2, T017 comes before T018 (`reconcile` uses `insertSorted`).

### Parallel Opportunities

- T002 and T003 (different test files).
- T006, T007 and T008 (different test files).
- T015 and T016.
- Once Phase 2 is done, US2 (T015–T018) can run alongside US1. They touch different files,
  except that T018 and T011 both depend on `LayoutEngine.kt`, so edit that file one task at a
  time.

## Parallel Example: User Story 1

```text
Task: "T006 [P] [US1] LayoutRepositoryPreResetTest in T/data/LayoutRepositoryPreResetTest.kt"
Task: "T007 [P] [US1] HomeViewModelResetTest in T/ui/home/HomeViewModelResetTest.kt"
Task: "T008 [P] [US1] EmptyAreaMenuTest additions in T/ui/home/EmptyAreaMenuTest.kt"
```

## Parallel Example: User Story 2

```text
Task: "T015 [P] [US2] LayoutEngineInsertSortedTest in T/layout/LayoutEngineInsertSortedTest.kt"
Task: "T016 [P] [US2] ReconciliationTest update in T/layout/ReconciliationTest.kt"
```

## Implementation Strategy

### MVP First (User Story 1 only)

1. Phases 1–2: the order and the Reset transition.
2. Phase 3: Reset and Undo Reset in the menu.
3. **Stop and validate**: run T014 through the T022 block (install debug, backup, run, restore).

### Incremental Delivery

1. Then US2 (sorted insertion), which changes how every future install is placed.
2. Then US3 (fresh layout), a two-line switch once Reset exists.
3. Finish with Phase 6. The last action is always a fresh release build on the Pixel (T024).

## Coverage

| Requirement | Tasks |
|---|---|
| FR-001 | T002, T004 |
| FR-002 | T002, T004 |
| FR-003 | T007, T008, T011, T012, T013 |
| FR-004 | T008, T012, T013, T014 |
| FR-005 | T003, T005, T011, T014 |
| FR-006 | T003, T005 |
| FR-007 | T015, T016, T017, T018 |
| FR-008 | T019, T020 |
| FR-009 | T016, T018, T020 |
| FR-010 | T003, T007, T015, T022 |
| FR-011 | T006, T007, T009, T011, T013, T014, T023 |
| SC-001 | T014, T023 |
| SC-002 | T003, T014 |
| SC-003 | T002, T007, T011, T020 |
| SC-004 | T015, T023 |
| SC-005 | T007, T011, T013, T023 |
| SC-006 | T007, T021, T022 |
| SC-007 | T007, T014, T023 |

## Notes

- The project is not a git repository, so there are no commit tasks.
- The Pixel is the owner's daily launcher. Every device task runs between a data-guard backup
  and restore. Never run `pm clear`.
