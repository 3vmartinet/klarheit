---
description: "Task list for the iOS-style app grid launcher"
---

# Tasks: iOS-Style App Grid Launcher

**Input**: Design documents from `/specs/001-ios-style-launcher/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/](./contracts/), [quickstart.md](./quickstart.md)

**Tests**: Included. The spec does not demand TDD, but the approved plan gates the
pure layout core on JVM tests (plan gate G4) and SC-002/SC-007 on golden images and
a capability guard, so test tasks are part of the deliverable.

**Organization**: Tasks are grouped by user story. Every path is relative to the
repository root.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependency on an incomplete task)
- **[Story]**: `US1`–`US4`, mapping to spec.md priorities
- Every task names the file it creates or edits

## Path Conventions

Android app per plan.md: `app/src/main/kotlin/dev/klarheit/launcher/…`,
`app/src/main/res/…`, `app/src/test/kotlin/…`, `app/src/androidTest/kotlin/…`,
plus `benchmark/src/main/kotlin/…` and `scripts/`.

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Buildable, installable skeleton with the pinned toolchain and the
home-app manifest entry.

- [X] T001 Create Gradle scaffolding: `settings.gradle.kts` (modules `:app`, `:benchmark`), root `build.gradle.kts`, `gradle.properties` (`android.useAndroidX=true`, JVM args), `gradle/libs.versions.toml` pinned per plan.md (AGP 9.5.3, Kotlin 2.5.0, Compose BOM 2026.12.00, Gradle 9.9.3), and `gradle/wrapper/gradle-wrapper.properties`
- [X] T002 [P] Create `app/build.gradle.kts`: `com.android.application`, Kotlin/Compose/serialization plugins, `compileSdk 37`, `minSdk 29`, `targetSdk 36`, JVM 17, Compose enabled, unit-test `includeAndroidResources`, Robolectric/Roborazzi config, dependencies from the version catalog (no Hilt, Coil, Room or Navigation)
- [X] T003 [P] Create `app/src/main/AndroidManifest.xml`: `MainActivity` with `ACTION_MAIN` + `CATEGORY_HOME` + `CATEGORY_DEFAULT`, `singleTask`, `stateNotNeeded`, `excludeFromRecents`, `clearTaskOnLaunch`, the `configChanges` list from `contracts/platform-contract.md` §1, and **zero** `uses-permission` entries
- [X] T004 [P] Create `app/src/main/res/values/strings.xml`, `themes.xml` (edge-to-edge, no action bar), and `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` with a monochrome adaptive icon
- [X] T005 [P] Create `.gitignore` (`.gradle/`, `build/`, `local.properties`, `.idea/`) and `.editorconfig`; do not commit `local.properties`
- [X] T006 Verify the bootstrap compiles: `./gradlew :app:assembleDebug` and `:app:compileDebugKotlin`; resolve the AGP-9 built-in-Kotlin conflict per plan.md risk table by changing only `gradle/libs.versions.toml` (document the outcome in a commit message)
- [X] T007 [P] Create `benchmark/build.gradle.kts` using `com.android.test` with `targetProjectPath = ":app"`, `benchmark-macro-junit4` and the `androidx.benchmark` runner argument
- [X] T008 Create `scripts/check-no-widgets.sh` (fails on `AppWidgetHost|AppWidgetManager|AppWidgetProviderInfo|BIND_APPWIDGET|REQUEST_PIN_APPWIDGET` in `app/src` or the manifest) and register it as the Gradle task `checkNoWidgetSupport` in `app/build.gradle.kts` (depends on T002)

**Checkpoint**: `./gradlew :app:assembleDebug` succeeds, the app installs, and
`:app:checkNoWidgetSupport` passes on the empty skeleton.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Model, pure layout core, storage, app source, icon loading, DI and the
Activity shell that every story builds on.

**⚠️ CRITICAL**: No user story work starts before this phase completes.

- [X] T009 [P] Create `app/src/main/kotlin/dev/klarheit/launcher/model/AppKey.kt` implementing the identity value type with validation for `data-model.md` `AppKey.packageName` (non-blank; additionally enforce the package-name pattern from `contracts/layout-snapshot.schema.json` as a task-specific narrowing), `AppKey.className` (non-blank) and `AppKey.userSerial` (≥ 0), plus the `stableId` helper
- [X] T010 [P] Create `app/src/main/kotlin/dev/klarheit/launcher/model/ItemRef.kt` with the sealed `App`/`Folder` variants; folder references must be non-blank per `data-model.md` `ItemRef` (`folderId`)
- [X] T011 [P] Create `app/src/main/kotlin/dev/klarheit/launcher/model/InstalledApp.kt`: label with the empty→package-name fallback per `data-model.md` `InstalledApp.label`, plus the work-profile, suspended and enabled flags from `InstalledApp`; no persisted icon
- [X] T012 [P] Create `app/src/main/kotlin/dev/klarheit/launcher/layout/CellIndex.kt`: row-major `0..23` index/row/column helpers, `PAGE_CELLS`, `COLUMNS`, `ROWS`, `DOCK_SLOTS`, folder dims, and RTL mirroring helper (`contracts/home-ui-contract.md` M1, M15)
- [X] T013 Create `app/src/main/kotlin/dev/klarheit/launcher/layout/HomeLayout.kt` with `HomeLayout`, `HomePage`, `Dock`, `Folder` and a `validate()` implementing invariants I1–I7; enforce `data-model.md` `HomePage.cells` (keys 0..23), `HomePage.pinnedGaps` (disjoint from cells), `Dock.slots` (exactly 4), `HomeLayout.pages` (≥ 1, contiguous), `Folder.name` (non-blank) and `Folder.pages` (≥ 1 page, ≤ 9 per page) (depends on T009–T012)
- [X] T014 Create `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutSnapshot.kt`: serialisable DTOs and bidirectional mappers matching `contracts/layout-snapshot.schema.json`; enforce `data-model.md` `LayoutSnapshot.version`, sparse `PageRecord.cells` key range and `meta.savedAtEpochMillis`; configure `ignoreUnknownKeys = true` (depends on T011, T013)
- [X] T015 Create `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutMigration.kt`: version dispatch, corrupt-JSON fallback with one diagnostic log, and read-only behaviour for `version` newer than supported, per `data-model.md` §3 migration table (depends on T014)
- [X] T016 Create `app/src/main/kotlin/dev/klarheit/launcher/data/LayoutRepository.kt`: DataStore Preferences at key `layout_snapshot`, `Mutex`-serialised whole-document writes, off-main-thread first read, expose `Flow<HomeLayout>`; exclude the key from auto-backup (depends on T014, T015)
- [X] T017 [P] Create `app/src/main/kotlin/dev/klarheit/launcher/data/source/LauncherAppsSource.kt`: `getProfiles()` + `getActivityList(null, user)`, filter synthesized entries via `PackageManager.getLaunchIntentForPackage`, map to `InstalledApp`, and expose package/profile changes through a `callbackFlow` registered/unregistered with the lifecycle per `contracts/platform-contract.md` §3 (depends on T009, T011)
- [X] T018 Create `app/src/main/kotlin/dev/klarheit/launcher/data/InstalledAppsRepository.kt`: deduplicate by `AppKey`, merge change events, emit `Set<InstalledApp>` with retry on locked profiles (depends on T017)
- [X] T019 Create `app/src/main/kotlin/dev/klarheit/launcher/icons/IconCache.kt` and `IconLoader.kt`: `LruCache` bounded to 5% heap keyed by `AppKey` + `lastUpdateTime` + density (profile identity is already `AppKey.userSerial`), rasterising `getBadgedIcon` to `ImageBitmap` at cell pixel size off the main thread with a neutral placeholder (depends on T009, T011)
- [X] T020 [P] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/theme/Color.kt`, `Type.kt`, `Theme.kt`: flat grid surface, label typography at `0.165 × pitch` scale, dark/light tokens, reduced-motion-aware animation defaults
- [X] T021 Create `app/src/main/kotlin/dev/klarheit/launcher/KlarheitApplication.kt` and `app/src/main/kotlin/dev/klarheit/launcher/di/AppContainer.kt`: manual constructor wiring for the repositories and the icon loader; platform actions are added to the container when introduced in US1 (depends on T016, T018, T019)
- [X] T022 Create `app/src/main/kotlin/dev/klarheit/launcher/MainActivity.kt` shell: `enableEdgeToEdge()`, `setContent { KlarheitTheme { … } }`, `onStart` re-checks, and intent routing that declines `ACTION_CONFIRM_PIN_APPWIDGET` without a dialog or crash (`contracts/platform-contract.md` §4) (depends on T020)
- [X] T023 [P] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DragState.kt`: data-only drag model (dragged `ItemRef`, finger offset, hovered cell, source page) with no gesture handling, so state types exist before any UI (depends on T010)
- [X] T024 Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeUiState.kt`: `@Immutable` state with `layout`, `apps`, `currentPage`, `openFolderId`, `editMode`, `drag`, `pageCount`, `isDefaultLauncher` exactly as `data-model.md` §2 (depends on T011, T013, T023)
- [X] T025 Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`: single `StateFlow<HomeUiState>` combining `LayoutRepository` and `InstalledAppsRepository`, `viewModelFactory`, `HomeEvent` channel for launch/uninstall/snackbar; no gestures yet (depends on T016, T018, T024)
- [X] T026 [P] Create `app/src/test/kotlin/dev/klarheit/launcher/LayoutFixtures.kt`: builders for apps, pages, dock and folders used by every JVM test, plus an invariant assertion helper
- [X] T027 [P] Create `app/src/main/kotlin/dev/klarheit/launcher/dev/AppDiagnostics.kt`: tagged logging for migration/reconciliation events and a debug-only `StrictMode` policy that flags main-thread disk and package-manager IO

**Checkpoint**: App builds, shows an empty Compose surface inside the real home
Activity, persists and reloads an empty layout — story work can begin.

---

## Phase 3: User Story 1 — See installed apps in an iOS-shaped grid (Priority: P1) 🎯 MVP

**Goal**: A person sets the app as home, sees installed apps in a 4 × 6 grid plus a
4-slot dock, uniformly sized, squircle-masked, labelled, filled top-left to
bottom-right, and can tap an icon to launch its app.

**Independent Test**: Set as home with 20 apps installed and screenshot: 16 grid
positions filled row-major plus 4 dock icons, identical icon silhouettes,
single-line labels, no scrolling; tapping any icon opens its app.

### Tests for User Story 1

- [X] T028 [P] [US1] Write `app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEnginePackTest.kt` asserting row-major packing into pages of 24, top-left anchoring, dock taking the first 4 apps, and a minimum of one page; run it and confirm it fails
- [X] T029 [P] [US1] Write `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt` (Robolectric + Roborazzi, `sdk = 36`, Pixel-7 profile, capture at 393 × 852 / 412 × 915 / 360 × 800 / 800 × 1280) covering an empty layout, 20 apps and 28 apps (24 grid + 4 dock)
- [X] T030 [P] [US1] Write `app/src/test/kotlin/dev/klarheit/launcher/ui/IosGridMetricsTest.kt` asserting M2–M12 of `contracts/home-ui-contract.md` produce the reference values within 1 dp at 393 × 852
- [X] T031 [P] [US1] Write `app/src/androidTest/kotlin/dev/klarheit/launcher/TapLaunchTest.kt` against the `AppLauncher` seam: tapping an icon emits a launch for that `AppKey`, a launch failure shows the `snackbar` without leaving home, and a disabled app shows a message instead of crashing (expected not to compile until T039 introduces the seam)

### Implementation for User Story 1

- [X] T032 [US1] Implement `initialise()` and `packIntoPages()` in `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt` (pure Kotlin, no Android imports) so T028 passes
- [X] T033 [P] [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt` holding every tunable from `contracts/home-ui-contract.md` M1–M15 as functions of the safe drawing area, with no literal dp in composables
- [X] T034 [P] [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/components/SquircleShape.kt`: cached `RoundedPolygonShape` from `graphics-shapes` with radius `0.2237 × edge` and `cornerSmoothing = 0.6` (M5)
- [X] T035 [P] [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconLabel.kt`: one line, ellipsis, 4 dp gap, width = column pitch, readable over bright surfaces (M8, M9, a11y contrast)
- [X] T036 [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt`: squircle-clipped icon, selection/edit visuals, work-profile badge slot, `testTag = "icon_<stableId>"` and `contentDescription = label` (`contracts/platform-contract.md` §8) (depends on T034, T035, T019)
- [X] T037 [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt`: custom `Layout` placing 24 cells top-left anchored at row pitch = column pitch, no scrolling, `testTag = "cell_<page>_<index>"` (M7, M15) (depends on T033, T036)
- [X] T038 [P] [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockRow.kt`: 4 fixed slots, no labels, same icon edge as the grid, `testTag = "dock_<index>"` (M10, M11; FR-007)
- [X] T039 [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/platform/AppLauncher.kt`: an `AppLauncher` interface plus a `LauncherApps`-backed implementation for launch (`startMainActivity`), app info (`startAppDetailsActivity`) and uninstall (`ACTION_DELETE`), mapping `ActivityNotFoundException`, `SecurityException` and `IllegalStateException` to typed failures that surface as a snackbar (FR-015, FR-016; `contracts/platform-contract.md` §5)
- [X] T040 [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`: compose grid page 0 + dock on a flat surface, applying `safeDrawing` insets only; cutout, landscape and tablet specifics are owned by T077 (depends on T037, T038)
- [X] T041 [US1] Wire icons, initial layout and launcher effects into `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt` and `HomeScreen.kt`: `IconLoader` results as `Map<AppKey, ImageBitmap>`, placeholder while loading, tap → launch, App info / Uninstall from the `HomeEvent` channel, failure snackbar, empty grid that never shows an error screen, and register `AppLauncher` in `AppContainer` (depends on T019, T025, T039, T040)
- [X] T042 [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/platform/RoleRequester.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/role/RoleScreen.kt`: `RoleManager.isRoleHeld(ROLE_HOME)` check, `createRequestRoleIntent` via `StartActivityForResult`, `Settings.ACTION_HOME_SETTINGS` fallback, `testTag = "role_screen"` (`contracts/platform-contract.md` §2)
- [X] T043 [US1] Connect the role check in `app/src/main/kotlin/dev/klarheit/launcher/MainActivity.kt` (`onStart` → `isDefaultLauncher`) and gate grid interaction behind the role screen; then record and commit goldens to `app/src/test/screenshots/` with `./gradlew :app:recordRoborazziDebug` and confirm `:app:verifyRoborazziDebug` is green

**Checkpoint**: MVP. Screenshot matches the reference grid and tapping launches
apps; US1 is demoable independently of paging, drag or full persistence.

---

## Phase 4: User Story 2 — Move between home screen pages (Priority: P2)

**Goal**: Swipe horizontally between pages with dots showing position; the dock
stays fixed and interactive.

**Independent Test**: Install 30 apps, swipe through both pages, confirm every app
is reachable, dots track the page, the dock never moves and still launches apps.

### Tests for User Story 2

- [X] T044 [P] [US2] Write `app/src/androidTest/kotlin/dev/klarheit/launcher/HomePagingTest.kt`: swipes advance/retreat pages within 300 ms, overdrag at the ends creates no page, dock contents identical on every page and tappable

### Implementation for User Story 2

- [X] T045 [US2] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageDots.kt`: dots sized/spaced per M12, hidden when `pageCount == 1`, `testTag = "dots"` with the current index in semantics
- [X] T046 [US2] Integrate `HorizontalPager` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` with `pageCount = max(1, layout.pages.size)`, rendering one `PageGrid` per page and keeping `DockRow` and `PageDots` outside the pager (FR-006, FR-007) (depends on T040, T045)
- [X] T047 [US2] Add `currentPage` to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeUiState.kt` with `SavedStateHandle` persistence and an `onPageChanged` handler in `HomeViewModel.kt` so process death restores the page; dots and content stay in sync
- [X] T048 [US2] Add `BackHandler` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`: page > 0 → page 0; otherwise consume the event (never leave an empty home)
- [X] T049 [US2] Tune end-of-range behaviour in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`: rubber-band overscroll without creating a page, page settle within the 300 ms budget (SC-005), and dock interaction unaffected during a swipe

**Checkpoint**: US1 and US2 both work; the grid is now usable with any number of apps.

---

## Phase 5: User Story 3 — Arrange icons the way iOS does (Priority: P3)

**Goal**: Long-press drag to move icons between cells, pages and the dock; gaps
the user creates persist; dropping an icon on another creates a folder; folders
can be renamed or deleted.

**Independent Test**: Drag icons between cells and pages, into and out of the
dock, onto each other; rename and delete a folder; verify positions, gaps and
folder contents match the spec.

### Tests for User Story 3

- [X] T050 [P] [US3] Write `app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEngineMoveTest.kt`: move-to-empty creates a `pinnedGaps` entry, move-to-occupied swaps, cross-page move deletes an emptied page, dock move/swap, 5th dock icon rejected, folder creation, rename fallback, dissolve when a removal leaves one member; confirm failures first
- [X] T051 [P] [US3] Write `app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt`: 300 ms/8 dp arbitration lets a quick horizontal swipe page instead of dragging, long-press then drag moves an icon, release without movement opens the context menu, edge dwell auto-pages, folder rename and delete work from the folder menu

### Implementation for User Story 3

- [X] T052 [P] [US3] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/CellBoundsRegistry.kt`: registers each cell and page bound via `onGloballyPositioned` and hit-tests screen coordinates to `(page, cell)`; drag state mutations live here on top of the Phase-2 `DragState` (depends on T023)
- [X] T053 [US3] Add the long-press drag gesture to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` and `ui/components/AppIcon.kt` via `pointerInput` + `detectDragGesturesAfterLongPress`, and arbitrate against the pager per `contracts/home-ui-contract.md` §2 (300 ms hold, 8 dp movement threshold) (depends on T046, T052)
- [X] T054 [US3] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DragGhost.kt`: floating icon overlay following the finger with scale/alpha lift and a highlighted target cell
- [X] T055 [US3] Implement edge dwell auto-paging (450 ms) in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/CellBoundsRegistry.kt` and continue the drag on the new page
- [X] T056 [US3] Implement `moveWithinPage` in `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt` preserving user gaps via `data-model.md` `HomePage.pinnedGaps` (FR-009)
- [X] T057 [US3] Implement `swap` in `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt` for drops on occupied cells (no gap created)
- [X] T058 [US3] Implement `moveAcrossPages` in `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt`, including deletion of an emptied source page and continuation of contiguous page indices (`data-model.md` `HomeLayout.pages`)
- [X] T059 [US3] Implement `moveToDock`/`moveFromDock` in `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt` with swap-or-fill semantics and rejection of a 5th icon, surfaced as a snackbar (FR-007; `data-model.md` `Dock.slots`)
- [X] T060 [US3] Implement `createFolder`, `dissolveFolder` and `renameFolder` in `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt`: 3 × 3 folder pages (`data-model.md` `Folder.pages`), generated name with "Folder" fallback and the trimmed ≤ 40-character rule for `data-model.md` `Folder.name`, and dissolution when a removal leaves one member with the survivor taking the folder's cell (FR-010, `data-model.md` §2 Folder lifecycle)
- [X] T061 [P] [US3] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt`: 9-cell mini-grid with folder dots, no home-screen labels, icon reuse from `AppIcon`
- [X] T062 [US3] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderOverlay.kt`: scale-in from the folder cell (~220 ms), scrim, background tap and back close, `testTag = "folder_overlay"`, closes cleanly if the last member is uninstalled (depends on T060, T061)
- [X] T063 [US3] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderContextMenu.kt`: long-press folder → **Rename** (dialog, non-blank, ≤ 40 chars, prefilled with the current name) and **Delete** (dissolve, members return to the first free cells), per `contracts/home-ui-contract.md` §2 (depends on T060, T062)
- [X] T064 [US3] Implement edit mode ("Edit Home Screen") in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` and `ui/components/AppIcon.kt` (jiggle modifiers): jiggle animation, Done button, drop-target affordances, entered from the context menu and from a long-press on empty space
- [X] T065 [US3] Create the icon context menu in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/IconContextMenu.kt` with App info, Uninstall and Edit Home Screen, opened by hold-and-release (FR-015) and reusing the gesture arbitration from T053
- [X] T066 [US3] Add the accessible "Move icon" alternative (choose page and cell from a list) plus focus order, 48 dp targets and TalkBack descriptions in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` per `contracts/home-ui-contract.md` §4
- [X] T067 [US3] Add haptics on pickup and target change, and make folder/page animations instantaneous under the system reduced-motion setting, in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`
- [X] T068 [US3] Cancel any in-flight drag on configuration change without mutating the layout, and assert it in `app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt`

**Checkpoint**: All P1–P3 interactions work; layout can be arranged like iOS.

---

## Phase 6: User Story 4 — Layout survives restarts and installs (Priority: P4)

**Goal**: Arrange once; new apps append, uninstalls close gaps, and the exact
layout returns after restart, update or screen-size change.

**Independent Test**: Rearrange icons across pages and the dock, force-stop,
reboot, install and uninstall apps, then compare the layout before and after.
Folder restore is additionally covered by the snapshot and move tests.

### Tests for User Story 4

- [X] T069 [P] [US4] Write `app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutSnapshotTest.kt`: schema round-trip, unknown-key tolerance, corrupt-JSON fallback, newer-version read-only, migration chain, and a 100-app document under 64 KB
- [X] T070 [P] [US4] Write `app/src/test/kotlin/dev/klarheit/launcher/layout/ReconciliationTest.kt`: install appends after the last occupied cell without overwriting gaps, uninstall compacts up to the next pinned gap, a folder left with one member dissolves with the survivor in its cell, empty pages are removed, duplicates never appear (I1)
- [X] T071 [P] [US4] Write `app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt` with Roborazzi variants for a display cutout, landscape and tablet, and a Compose assertion that work-profile entries expose the profile marker in semantics

### Implementation for User Story 4

- [X] T072 [US4] Implement `appendNewApp` in `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt`: first free cell strictly after `lastOccupied` on the last page, skipping pinned gaps, creating a page when full (FR-013)
- [X] T073 [US4] Implement `removeApp` in `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt`: removal from pages, dock and folders, upward compaction bounded by the next pinned gap, dissolve-at-one-member, empty-page cleanup (FR-011)
- [X] T074 [US4] Wire reconciliation in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt` and `data/InstalledAppsRepository.kt`: every emission reconciles layout against the installed set; handle added/removed/changed, suspend/unsuspend, profile add/remove and locale change per `contracts/platform-contract.md` §3
- [X] T075 [US4] Restore full screen state after process death in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`: page, open folder, edit mode cleared, drag cleared, placeholders never persisted
- [X] T076 [US4] Refresh icons in `app/src/main/kotlin/dev/klarheit/launcher/icons/IconLoader.kt` when `lastUpdateTime` changes without moving the app's cell, and update labels on package/locale change
- [X] T077 [US4] Apply cutout and form-factor rules in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`: `displayCutout` padding beyond `safeDrawing`, landscape and tablet keep 4 × 6 centred with proportional spacing, no icon or label obscured (FR-002, FR-017)
- [X] T078 [US4] Render work-profile and secondary-user markers (visible badge) and the suspended/unavailable state at 40% alpha with a snackbar on tap, in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt` (FR-018)
- [X] T079 [US4] Support 200% font scale and RTL in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconLabel.kt` and `ui/home/PageGrid.kt`: labels stay single-line, grid never overlaps, fill order and pager direction mirror
- [X] T080 [US4] Ensure write-through durability in `app/src/main/kotlin/dev/klarheit/launcher/data/LayoutRepository.kt` and `ui/home/HomeViewModel.kt`: every completed transition persists before interaction continues, auto-backup excludes the layout key, a failed write surfaces a snackbar without losing the in-memory layout

**Checkpoint**: All four stories work together; restart and install/uninstall
cycles preserve the layout exactly.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Prove the measurable outcomes and harden the delivery.

- [X] T081 [P] Create `benchmark/src/main/kotlin/dev/klarheit/launcher/HomeBenchmark.kt`: `StartupTimingMetric` and `FrameTimingMetric` for cold/warm start, page swipe, folder open and app launch
- [X] T082 Generate a Baseline Profile for `:app` and wire `baseline-prof.txt` into `app/src/main` with the benchmark module as generator
- [X] T083 [P] Run the capability audit via `scripts/check-no-widgets.sh`: `:app:checkNoWidgetSupport`, `dumpsys package` grep, and manual exhaustion of every long-press and menu; record the result for SC-007
- [X] T085 [P] Accessibility audit of `app/src/main/kotlin/dev/klarheit/launcher/ui/` with TalkBack, Switch Access and 200% font; fix focus order, descriptions and the drag alternative
- [X] T086 [P] Verify label contrast ≥ 4.5:1 on light and dark wallpapers in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconLabel.kt`; add the translucent scrim if needed
- [X] T087 [P] Add budget tests: snapshot ≤ 64 KB for 100 apps and icon cache ≤ 5% heap, asserted in `app/src/test/kotlin/dev/klarheit/launcher/BudgetTest.kt`
- [X] T088 [P] Run the app under the `app/src/main/kotlin/dev/klarheit/launcher/dev/AppDiagnostics.kt` StrictMode policy for 10 minutes of paging and dragging to prove zero main-thread disk or package-manager IO
- [X] T089 [P] Write `README.md`: build, role setup, architecture in one page, and the no-widgets decision
- [X] T090 Execute quickstart V1–V6 on a physical phone end to end and record screenshots/observations in `specs/001-ios-style-launcher/validation.md`
- [X] T091 Run the full suite — `:app:testDebugUnitTest`, `:app:verifyRoborazziDebug`, `:app:connectedDebugAndroidTest`, `:benchmark:connectedBenchmarkAndroidTest` — and confirm every SC target in `plan.md` is met

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: starts immediately
- **Phase 2 (Foundational)**: after Phase 1; **blocks all user stories**
- **Phases 3–6 (US1–US4)**: after Phase 2; sequential in priority order is the
  safest path because they all touch `HomeScreen.kt`
- **Phase 7 (Polish)**: after all desired stories

### User Story Dependencies

| Story | Depends on | Notes |
|---|---|---|
| US1 (P1) | Phase 2 | MVP; owns `HomeScreen.kt`, `PageGrid.kt`, dock, launch and role flow |
| US2 (P2) | US1 | Adds the pager around `PageGrid`; no contract change |
| US3 (P3) | US1, US2 | Drag needs pager arbitration; folders reuse `AppIcon` |
| US4 (P4) | US1, US2, US3 | Install/uninstall reconciliation is engine-only, but full restore covers pages and folders, so US4 runs last |

### Within Each Story

Tests first (T028–T031, T044, T050–T051, T069–T071) and must fail before the
matching implementation. Models → engine → composables → screen wiring → golden
capture. T031 is expected not to compile until T039 introduces the `AppLauncher`
seam; that is the accepted red state.

### Parallel Opportunities

- Phase 1: T002, T003, T004, T005, T007 can run together after T001; T008 needs T002
- Phase 2: T009–T012, T017, T019, T020, T023, T026, T027 run in parallel;
  T013–T016, T018, T021–T022, T024–T025 form a dependency chain
- US1: T033, T034, T035, T038, T039 in parallel after the tests; T036–T037 and
  T040–T041 chain
- US3: T052 and T061 in parallel with the engine tasks; T056–T060 all touch
  `LayoutEngine.kt` and must stay sequential
- Phase 7: T081, T083–T089 are independent

### Parallel Example: User Story 1

```bash
# Tests, all in different files:
Task: "LayoutEnginePackTest.kt"      # app/src/test/…/layout/
Task: "HomeGridScreenshotTest.kt"    # app/src/test/…/ui/
Task: "IosGridMetricsTest.kt"        # app/src/test/…/ui/
Task: "TapLaunchTest.kt"             # app/src/androidTest/…

# Independent implementation files:
Task: "IosGridMetrics.kt"            # ui/components/
Task: "SquircleShape.kt"             # ui/components/
Task: "IconLabel.kt"                 # ui/components/
Task: "DockRow.kt"                   # ui/home/
Task: "AppLauncher.kt"               # platform/
```

---

## Implementation Strategy

### MVP First (User Story 1)

1. Phase 1 → Phase 2 (both are prerequisites for anything visible)
2. Phase 3 (US1)
3. **STOP and validate**: 20 apps render in a 4 × 6 grid + 4-slot dock with
   identical silhouettes and single-line labels, and tapping launches apps
4. Demo the home screen with the launcher role granted

### Incremental Delivery

| Increment | Adds | Validates |
|---|---|---|
| Setup + Foundational | Buildable home Activity, model, storage, app source, icon loader | `assembleDebug`, empty grid |
| + US1 | The iOS grid, icons, dock, labels, launch, role flow | FR-016, SC-001/SC-002/SC-006 |
| + US2 | Paging, dots, fixed dock | FR-006/007, SC-005 |
| + US3 | Drag, gaps, folders, folder menu, edit mode, menus | FR-008/009/010/015, SC-008 |
| + US4 | Install/uninstall reconciliation, restore, insets/RTL | FR-011/012/013/017/018, SC-003/SC-004 |
| + Polish | Benchmarks, audits, reference tuning | SC-006/SC-007 |

### Parallel Team Strategy

After Phase 2: developer A takes US1 → US2; developer B can build the pure US3
and US4 engine transitions (T056–T060, T072–T073) in parallel because they live in
`LayoutEngine.kt` behind tests and do not touch composables. Reconcile on
`HomeScreen.kt`/`HomeViewModel.kt` sequentially at integration points to avoid
conflicts.

## Notes

- `LayoutEngine.kt`, `HomeScreen.kt` and `HomeViewModel.kt` are single-writer
  files; do not parallelise tasks that edit them.
- Every constrained field cites its canonical definition in `data-model.md`:
  `AppKey.packageName`/`className`/`userSerial` (T009), `InstalledApp.label`
  (T011), `HomePage.cells`/`pinnedGaps`, `Dock.slots`, `HomeLayout.pages`,
  `Folder.name`, `Folder.pages` (T013), `LayoutSnapshot.version`,
  `PageRecord.cells`, `meta.savedAtEpochMillis` (T014).
- The `AppLauncher` seam (T039) exists so tap-to-launch is testable with a fake
  and so US1 owns FR-016 end to end.
- Commit after each task or logical group; stop at every checkpoint to validate
  the increment independently.

---

## Implementation notes (2026-12-09)

- **T052** — hit-testing lives in `IosGridMetrics` (`cellAt`, `dockSlotAt`, RTL-aware) instead of a separate `CellBoundsRegistry`; the registry would have duplicated the same geometry. Edge-dwell stays in `HomeSurface`.
- **T061** — the 3 × 3 folder grid is `ui/folder/FolderGrid.kt`; the overlay (`FolderOverlay.kt`) composes it per page and owns the dots, rather than keeping the grid inline.
- **T063** — folder menu and rename dialog are `ui/folder/FolderContextMenu.kt`; they moved out of `ContextMenus.kt` so the home menu and folder menu are independent files.
- **T082** — the profile was generated by `:benchmark` (`BaselineProfileBenchmark`) and checked in as `app/src/main/baseline-prof.txt` (5047 HSPL entries merged into the benchmark APK).
- **T083** — audit evidence, including `dumpsys` output and the pin-intent check, is in `validation.md`.
- **T084** — **dropped** on 2026-12-10 by the requester: the 10-reviewer SC-002 panel and the physical iPhone side-by-side are out of scope; no ratings are claimed.
- **T090/T091** — quickstart evidence was recorded on 2026-12-09; the full suite was
  executed on 2026-12-10 and is logged in `validation/suite/`. JVM tests require
  JDK 21 (Robolectric SDK 36), so every command ran with `JAVA_HOME` pointing at
  JBR 21.
- **T091 fix** — the pager used the default spring snap (~330 ms after finger
  lift), breaking the `≤ 300 ms` settle budget in `home-ui-contract.md` §2.
  `HomeSurface` now passes an explicit `PagerDefaults.flingBehavior` with a
  220 ms `tween` (instant under reduced motion); measured settle is 164–276 ms.
- **T091 fix** — the benchmark harness could not produce startup numbers for a
  home app: `StartupMode.COLD` cannot kill a foreground home process,
  `warmStartup` measured nothing while the launcher was already top, and a killed
  home process left ActivityManager delivering the next home intent to a dead
  task. `HomeBenchmark`/`BenchmarkSupport` now force-stop explicitly, background
  the launcher before warm measurement, and retry once through
  `ensureHomeRole()`. `appLaunch` resolves the first icon through semantics and
  measures the launched app. `folderOpen` reports memory because macrobenchmark
  1.5.0 gets no frame slices from this API 37 image; frame cadence is measured
  with `dumpsys gfxinfo framestats` instead.
- Contract fix — "long-press empty area" is now also handled by the band between the last row and the dock (all 24 cells can be full).
- Contract fix — the landscape pitch guard now reserves the dots band, so page dots never overlap the last row of labels.

