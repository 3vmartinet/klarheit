---

description: "Task list for implementing the 4 × 4 spacious black home grid, two-line centered labels, and default dock app resolution"
---

# Tasks: Spacious Black Home Grid

**Input**: Design documents from `/specs/002-spacious-dark-grid/`
**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/home-grid-contract.md](./contracts/home-grid-contract.md), [contracts/dock-defaults-contract.md](./contracts/dock-defaults-contract.md), [quickstart.md](./quickstart.md)

**Tests**: Test updates and additions are included because [plan.md](./plan.md), [research.md](./research.md) (D11), [quickstart.md](./quickstart.md), and [contracts/home-grid-contract.md](./contracts/home-grid-contract.md) (§6) explicitly specify unit, screenshot, contrast, and instrumented verification for each story.

**Organization**: Tasks are grouped by user story (`US1`–`US4`) so each story can be implemented and validated independently.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story this task belongs to (`US1`, `US2`, `US3`, `US4`)
- Exact file paths are included in every task description

## Path Conventions

- Single Android app module under `app/src/main/`, `app/src/test/`, and `app/src/androidTest/`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Verify toolchain prerequisites and add package-visibility manifest `<queries>` for initial dock category discovery (no new permissions or Gradle dependencies).

- [X] T001 Verify JDK 21 toolchain and baseline debug build (`./gradlew :app:assembleDebug :app:checkNoWidgetSupport --console=plain`) in [app/build.gradle.kts](app/build.gradle.kts) per [quickstart.md](./quickstart.md)
- [X] T002 [P] Add `<queries>` intent entries for telephone (`ACTION_DIAL`), SMS (`ACTION_SENDTO` `smsto:`, `CATEGORY_APP_MESSAGING`), web browser (`ACTION_VIEW` `https:`, `CATEGORY_APP_BROWSER`), and music player (`CATEGORY_APP_MUSIC`) in [app/src/main/AndroidManifest.xml](app/src/main/AndroidManifest.xml) per [dock-defaults-contract.md](./contracts/dock-defaults-contract.md) (§4)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Update the single source of truth for the 4 × 4 grid shape, runtime model validation bounds, and fixed home colour tokens before any user story work begins.

**⚠️ CRITICAL**: No user story implementation can begin until this phase is complete.

- [X] T003 Update `ROWS` from `6` to `4` (yielding `PAGE_CELLS = 16`, preserving `COLUMNS = 4`, `DOCK_SLOTS = 4`, `FOLDER_COLUMNS = 3`, `FOLDER_ROWS = 3`) in [app/src/main/kotlin/dev/klarheit/launcher/layout/CellIndex.kt](app/src/main/kotlin/dev/klarheit/launcher/layout/CellIndex.kt) per [data-model.md](./data-model.md) (`GridShape`)
- [X] T004 Update `HomePage` validation messages to interpolate `PAGE_CELLS - 1` instead of hard-coded `23`, preserving validation on `HomePage.index`, `HomePage.cells`, `HomePage.pinnedGaps`, `Dock.slots`, `Folder.id`, `Folder.name`, `Folder.pages`, `HomeLayout.pages`, `HomeLayout.dock`, and `HomeLayout.folders` in [app/src/main/kotlin/dev/klarheit/launcher/layout/HomeLayout.kt](app/src/main/kotlin/dev/klarheit/launcher/layout/HomeLayout.kt) per [data-model.md](./data-model.md)
- [X] T005 [P] Add `HomeBlack = Color(0xFF000000)` and `HomeLabel = Color(0xFFFFFFFF)` colour tokens in [app/src/main/kotlin/dev/klarheit/launcher/ui/theme/Color.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/theme/Color.kt) per [home-grid-contract.md](./contracts/home-grid-contract.md) (§2)

**Checkpoint**: Foundation ready — 4 × 4 cell bounds (`0..15`) and fixed home colour tokens exist; user story phases can proceed.

---

## Phase 3: User Story 1 - A roomier grid with fewer icons per page (Priority: P1) 🎯 MVP

**Goal**: Deliver the 4 × 4 (16 cells/page) home grid with unchanged icon width and horizontal spacing, expanded vertical row pitch derived above the dots/dock band, landscape + font-scale `iconCap`, width-safe page dots, and initial 4-slot dock defaults (telephone, SMS, web browser, music player).

**Independent Test**: Run `IosGridMetricsTest`, `LayoutEnginePackTest`, `DockAppResolverTest`, `HomePagingTest`, `DragInteractionTest`, and `AccessibleMoveTest` (or install on device per [quickstart.md](./quickstart.md) V1/V4/V5/V7) and verify 4 × 4 cells, `rowPitch = 159.5` at `393 × 852`, 20-vs-21 installed-app paging boundary, landscape non-overlap, and default dock slots.

### Implementation for User Story 1

- [X] T006 [P] [US1] Implement `DockCategory` and `DockAppResolver` to resolve system default and category-fallback `AppKey`s for telephone, SMS, web browser, and music player (ignoring resolver stubs, preferring current user profile, avoiding duplicates across `Dock.slots`) in [app/src/main/kotlin/dev/klarheit/launcher/platform/DockAppResolver.kt](app/src/main/kotlin/dev/klarheit/launcher/platform/DockAppResolver.kt) per [dock-defaults-contract.md](./contracts/dock-defaults-contract.md) (§1–§2) and [data-model.md](./data-model.md) (`Dock.slots`)
- [X] T007 [US1] Update `LayoutEngine.initialise(installed, preferredDock)` to place valid distinct `preferredDock` items into `Dock.slots`, fill remaining null slots from unused `installed` apps, and chunk remaining apps by `PAGE_CELLS` into `HomePage.index` and `HomePage.cells` in [app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt](app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt) per [dock-defaults-contract.md](./contracts/dock-defaults-contract.md) (§3) and [data-model.md](./data-model.md) (`Dock.slots`, `HomePage.index`, `HomePage.cells`)
- [X] T008 [US1] Wire `DockAppResolver` in [app/src/main/kotlin/dev/klarheit/launcher/di/AppContainer.kt](app/src/main/kotlin/dev/klarheit/launcher/di/AppContainer.kt), pass `preferredDock` on first-launch initialization in [app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt) (with an optional/defaulted resolver parameter on `HomeViewModel.factory`), and pass `container.dockAppResolver` in [app/src/main/kotlin/dev/klarheit/launcher/MainActivity.kt](app/src/main/kotlin/dev/klarheit/launcher/MainActivity.kt)
- [X] T009 [P] [US1] Update `IosGridMetrics` to accept `density` and `fontScale`, compute `ROWS`-aware `iconCap`, keep `columnPitch`/`iconEdge` horizontal geometry, derive `rowPitch` from `(0.828f * gridHeight - iconEdge - dotDiameter) / ROWS`, set `labelGap = 4f * density`, `labelFontSize = 0.2324f * iconEdge`, `labelClearance`, and add `dotSpacingFor(pageCount)` in [app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt) per [home-grid-contract.md](./contracts/home-grid-contract.md) (M1–M13, M16–M18)
- [X] T010 [US1] Pass `density.density` and `density.fontScale` to `IosGridMetrics` in [app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt), use `metrics.dotSpacingFor(pageCount)` in [app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageDots.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageDots.kt), and update the `PageGrid` KDoc from `4 × 6` / `24 cells` to `4 × 4` / `16 cells` in [app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt)

### Tests for User Story 1

- [X] T011 [P] [US1] Update `IosGridMetricsTest` to verify 4 × 4 reference values (`rowPitch = 159.5`, `clearance = 62.2`), `fontScale = 2.0`, `852 × 393` landscape clearance (`>= 4 * density`), `cellAt` (`0..15`, `16` = null), and `dotSpacingFor` bounds in [app/src/test/kotlin/dev/klarheit/launcher/ui/IosGridMetricsTest.kt](app/src/test/kotlin/dev/klarheit/launcher/ui/IosGridMetricsTest.kt)
- [X] T012 [P] [US1] Update `LayoutEnginePackTest` for `PAGE_CELLS = 16` (`20` apps = 1 page, `21` apps = 2 pages) and add `preferredDock` ordering, deduplication, and fallback tests in [app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEnginePackTest.kt](app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEnginePackTest.kt)
- [X] T013 [P] [US1] Create `DockAppResolverTest` verifying system-default priority, resolver-activity ignoring, category fallback, multi-profile selection, and duplicate-slot prevention in [app/src/test/kotlin/dev/klarheit/launcher/platform/DockAppResolverTest.kt](app/src/test/kotlin/dev/klarheit/launcher/platform/DockAppResolverTest.kt) per [dock-defaults-contract.md](./contracts/dock-defaults-contract.md)
- [X] T014 [P] [US1] Update `HomeViewModelLaunchTest` to verify first-launch initialization with `preferredDock` resolution in [app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelLaunchTest.kt](app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelLaunchTest.kt)
- [X] T015 [P] [US1] Update `AccessibleMoveTest` to assert `move_to_1_15` instead of `move_to_1_23` in [app/src/androidTest/kotlin/dev/klarheit/launcher/AccessibleMoveTest.kt](app/src/androidTest/kotlin/dev/klarheit/launcher/AccessibleMoveTest.kt)
- [X] T016 [P] [US1] Update `DragInteractionTest` empty-band long-press coordinate to `height * 0.84f` in [app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt](app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt)
- [X] T017 [P] [US1] Update `HomePagingTest` for the 16-cell page boundary (`20` apps = 1 page vs `21` apps = 2 pages; `30` apps = 2 pages of `16 + 10`) in [app/src/androidTest/kotlin/dev/klarheit/launcher/HomePagingTest.kt](app/src/androidTest/kotlin/dev/klarheit/launcher/HomePagingTest.kt)

**Checkpoint**: User Story 1 is complete and independently testable — 4 × 4 grid, spacing, paging boundary, and initial dock defaults work.

---

## Phase 4: User Story 2 - Two-line centered app names with room to breathe (Priority: P2)

**Goal**: Allow app and folder names on the home grid to wrap onto at most 2 centered lines with ellipsis on line 2, reserved 2-line height (`sp = px / density`, `includeFontPadding = false`, `LineHeightStyle`), and guaranteed clearance above the next row while keeping open folder popup labels on 1 line.

**Independent Test**: Verify via Compose bounds assertions and Roborazzi tests (`HomeGridScreenshotTest` `home_longnames_393x852` and `ResponsiveLayoutScreenshotTest` `fontScale = 2f`) that 1-line names stay single-line, long names wrap to at most 2 centered lines with ellipsis, rows do not overlap, and `FolderGrid` items remain 1 line.

### Implementation for User Story 2

- [X] T018 [US2] Update `IconLabel` to accept `maxLines: Int = 1`, `minLines: Int = 1`, and `useShadow: Boolean = true`, convert `fontSizePx` and `lineHeight` using `(px / density.density).sp`, enable `softWrap = maxLines > 1`, and apply `PlatformTextStyle(includeFontPadding = false)` and `LineHeightStyle` in [app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconLabel.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconLabel.kt) per [home-grid-contract.md](./contracts/home-grid-contract.md) (M8–M9, §3)
- [X] T019 [P] [US2] Add `labelColor`, `labelMaxLines = 1`, `labelMinLines = 1`, and `labelUseShadow = true` parameters to `AppIcon` and `MissingAppIcon` and forward them to `IconLabel` in [app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt)
- [X] T020 [P] [US2] Add `labelColor`, `labelMaxLines = 1`, `labelMinLines = 1`, and `labelUseShadow = true` parameters to `FolderIcon`, forward them to `IconLabel`, and move `Spacer(Modifier.height(4.dp))` inside `if (showLabel)` in [app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt)
- [X] T021 [US2] Pass `labelMaxLines = 2`, `labelMinLines = 2`, and `labelUseShadow = false` to home-grid `AppIcon`, `MissingAppIcon`, and `FolderIcon` calls (`Folder.name` on home grid), and pass `showLabel = false` to `FolderIcon` in `DockRow` in [app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt) (keeping [app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt) at 1-line, `useShadow = true` defaults) per [data-model.md](./data-model.md) (`Folder.name`)

### Tests for User Story 2

- [X] T022 [P] [US2] Add `home_longnames_393x852` screenshot and bounds verification test (checking 1-line short names, max 2-line wrapped/ellipsised long names including spaceless tokens and CJK/RTL labels, and positive row clearance) in [app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt](app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt)
- [X] T023 [P] [US2] Update `twoHundredPercentFontKeepsCellsFromOverlapping` (and update the stale `4 × 6` class KDoc to `4 × 4`) in [app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt](app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt) to verify `cell_0_0` and `cell_0_4` non-overlap and clearance under two-line labels at `fontScale = 2f`

**Checkpoint**: User Stories 1 and 2 both work independently — two-line centered labels render cleanly on the home grid with zero overlap.

---

## Phase 5: User Story 3 - Always-black home screen with white names (Priority: P3)

**Goal**: Make the home screen surface pure `#000000` with pure `#FFFFFF` app/folder labels, page dots, and edit-mode `"Done"` text in both light and dark system themes, force light system-bar icons, and eliminate pre-Compose flash while keeping open folder popups, menus, dialogs, and role screen on `MaterialTheme`.

**Independent Test**: Run `ContrastTest` (`#FFFFFF` on `#000000` = `21:1`), verify Roborazzi screenshots and Compose checks rendered with both `darkTheme = false` and `darkTheme = true` have `#000000` background and `#FFFFFF` labels/dots while `FolderOverlay` and dialogs keep `MaterialTheme` and 1-line child labels.

### Implementation for User Story 3

- [X] T024 [P] [US3] Replace `MaterialTheme.colorScheme.background` with `HomeBlack` and set `HomeLabel` colour on the edit-mode `"Done"` `TextButton` in [app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt) per [home-grid-contract.md](./contracts/home-grid-contract.md) (§2)
- [X] T025 [P] [US3] Replace `MaterialTheme.colorScheme.onSurface` with `HomeLabel` (`1f` active, `0.35f` inactive) in [app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageDots.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageDots.kt) per [home-grid-contract.md](./contracts/home-grid-contract.md) (M12, §2)
- [X] T026 [P] [US3] Pass `labelColor = HomeLabel` to home-grid `AppIcon`, `MissingAppIcon`, and `FolderIcon` calls in [app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt) (keeping [app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt](app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt) on theme colour)
- [X] T027 [P] [US3] Set `launcher_background` to `#000000` in [app/src/main/res/values/colors.xml](app/src/main/res/values/colors.xml)
- [X] T028 [P] [US3] Configure `enableEdgeToEdge` with `SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)` when `state.isDefaultLauncher` is true and `SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)` on `RoleScreen` in [app/src/main/kotlin/dev/klarheit/launcher/MainActivity.kt](app/src/main/kotlin/dev/klarheit/launcher/MainActivity.kt) per [home-grid-contract.md](./contracts/home-grid-contract.md) (§2, §4)

### Tests for User Story 3

- [X] T029 [P] [US3] Add contrast assertion (`>= 4.5f`, `21:1`) for `HomeLabel` (`#FFFFFF`) on `HomeBlack` (`#000000`) in [app/src/test/kotlin/dev/klarheit/launcher/ContrastTest.kt](app/src/test/kotlin/dev/klarheit/launcher/ContrastTest.kt)
- [X] T029a [P] [US3] Add automated theme-invariance and overlay checks in [app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt](app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt) verifying `HomeSurface` keeps `#000000` background / `#FFFFFF` labels under both `darkTheme = false` and `darkTheme = true` and `FolderOverlay` preserves `MaterialTheme` surface colours and 1-line child labels (`FR-008`, `FR-009`, `FR-015`, `SC-005`)

**Checkpoint**: User Stories 1, 2, and 3 all work independently — pure black home surface, pure white labels/dots, and light system-bar icons in both themes.

---

## Phase 6: User Story 4 - 4 × 4 arrangements persist cleanly (Priority: P4)

**Goal**: Verify and enforce 16-cell persistence under schema v1 (`LayoutSnapshot.CURRENT_VERSION = 1`) with zero loss, duplication, or reordering across 100-app layouts, pinned gaps, folders, and 4 dock slots, rejecting out-of-range (`>= 16`) cell or gap indices as `Corrupt`.

**Independent Test**: Run `LayoutSnapshotTest`, `BudgetTest`, `LayoutEngineMoveTest`, and `ReconciliationTest` to verify 100-app round-trips across 6 exact 16-cell pages, out-of-range (`16`) rejection, and move/reconciliation invariants.

### Implementation for User Story 4

- [X] T030 [US4] Verify `SnapshotCodec.toRuntime` in [app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutSnapshot.kt](app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutSnapshot.kt) and `LayoutMigration.decode` in [app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutMigration.kt](app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutMigration.kt) enforce `LayoutSnapshot.version` (`<= CURRENT_VERSION` = `1`, `> 1` returns `NewerVersion`), `LayoutSnapshot.pages` (`>= 1`, contiguous indices), `PageRecord.index >= 0`, `PageRecord.cells` (`"0".."15"`), `PageRecord.pinnedGaps` (`0..15`), `LayoutSnapshot.dock` (`4` slots), and `FolderRecord.pages` (`"0".."8"`), returning `LayoutDecodeResult.Corrupt` for empty/non-contiguous `LayoutSnapshot.pages` or out-of-range indices per [data-model.md](./data-model.md) (§2)

### Tests for User Story 4

- [X] T031 [P] [US4] Add tests in [app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutSnapshotTest.kt](app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutSnapshotTest.kt) rejecting empty/non-contiguous `LayoutSnapshot.pages`, `cell >= 16`, and `pinnedGap >= 16` as `LayoutDecodeResult.Corrupt` and asserting 100-app persistence round-trips across 6 full 16-cell pages + 4 dock slots
- [X] T032 [P] [US4] Verify and update 16-cell boundary assertions if needed in [app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEngineMoveTest.kt](app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEngineMoveTest.kt)
- [X] T033 [P] [US4] Verify and update 16-cell reconciliation assertions if needed in [app/src/test/kotlin/dev/klarheit/launcher/layout/ReconciliationTest.kt](app/src/test/kotlin/dev/klarheit/launcher/layout/ReconciliationTest.kt)

**Checkpoint**: All 4 user stories are complete and verified on the JVM.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Regenerate Roborazzi golden screenshots, run the full automated JVM verification suite, and run device/emulator checks.

- [X] T034 Re-record the 16 existing Roborazzi screenshots and `home_longnames_393x852.png` in [app/src/test/screenshots/](app/src/test/screenshots/) via `./gradlew :app:recordRoborazziDebug --console=plain` and inspect visual diffs
- [X] T035 Run the full JVM verification suite (`./gradlew :app:checkNoWidgetSupport :app:testDebugUnitTest :app:verifyRoborazziDebug --console=plain`) with JDK 21 per [quickstart.md](./quickstart.md) (§5)
- [X] T036 Run device/emulator validation scenarios V1–V8 and instrumented/benchmark suites (`./gradlew :app:connectedDebugAndroidTest :benchmark:connectedBenchmarkAndroidTest --console=plain`) per [quickstart.md](./quickstart.md) (§4–§5) when an API 36+ device/emulator is available

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — can start immediately (`T001`, `T002` in parallel).
- **Foundational (Phase 2)**: Depends on Setup (`T001` baseline check) — **BLOCKS all user stories** (`T003` → `T004`; `T005` in parallel).
- **User Story 1 (Phase 3)**: Depends on Phase 2 (`T003`, `T004`).
- **User Story 2 (Phase 4)**: Depends on Phase 2 and `T010` (`PageGrid.kt` / `IosGridMetrics` updates in US1).
- **User Story 3 (Phase 5)**: Depends on Phase 2 (`T005`) and touches `HomeSurface.kt` (`T010`), `PageDots.kt` (`T010`), `PageGrid.kt` (`T021`), and `MainActivity.kt` (`T008`) after their US1/US2 edits land.
- **User Story 4 (Phase 6)**: Depends on Phase 2 (`T003`, `T004`).
- **Polish (Phase 7)**: Depends on Phases 3–6 (`T034` before `T035` verifyRoborazziDebug).

### User Story Dependencies

- **US1 (P1)**: Core 4 × 4 grid, `IosGridMetrics`, `DockAppResolver`, `LayoutEngine.initialise` — independent after Phase 2.
- **US2 (P2)**: Two-line `IconLabel` + `AppIcon`/`FolderIcon` parameters + `PageGrid` wiring — builds cleanly on US1's `IosGridMetrics` label clearance.
- **US3 (P3)**: Pure black/white home colours + light system bars — independent conceptually, serialized on shared UI files (`HomeSurface.kt`, `PageDots.kt`, `PageGrid.kt`, `MainActivity.kt`) after US1/US2.
- **US4 (P4)**: 16-cell persistence bounds — independent of US2/US3 after Phase 2.

### Parallel Opportunities

- **Phase 1**: `T001` and `T002` can run in parallel.
- **Phase 2**: `T005` (`Color.kt`) can run in parallel with `T003` (`CellIndex.kt`) → `T004` (`HomeLayout.kt`).
- **Phase 3 (US1)**: `T006` (`DockAppResolver.kt`) and `T009` (`IosGridMetrics.kt`) can run in parallel; once `T006`–`T010` land, `T011`–`T017` (all 7 test tasks) can run in parallel.
- **Phase 4 (US2)**: `T019` (`AppIcon.kt`) and `T020` (`FolderIcon.kt`) can run in parallel with or right after `T018` (`IconLabel.kt`); `T022` and `T023` run in parallel after `T021`.
- **Phase 5 (US3)**: `T024`–`T029a` all touch distinct files (`HomeSurface.kt`, `PageDots.kt`, `PageGrid.kt`, `colors.xml`, `MainActivity.kt`, `ContrastTest.kt`, `HomeGridScreenshotTest.kt`) and can run in parallel once US1/US2 edits to those files complete (and `T029a` runs after `T022` if both edit `HomeGridScreenshotTest.kt`).
- **Phase 6 (US4)**: `T031`, `T032`, `T033` run in parallel after `T030`.

---

## Parallel Example: User Story 1

```bash
# Start platform resolver and grid metrics in parallel:
Task: "T006 [P] [US1] Implement DockCategory and DockAppResolver in app/src/main/kotlin/dev/klarheit/launcher/platform/DockAppResolver.kt"
Task: "T009 [P] [US1] Update IosGridMetrics in app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt"

# After US1 implementation tasks (T007, T008, T010) finish, update all US1 test files in parallel:
Task: "T011 [P] [US1] Update IosGridMetricsTest in app/src/test/kotlin/dev/klarheit/launcher/ui/IosGridMetricsTest.kt"
Task: "T012 [P] [US1] Update LayoutEnginePackTest in app/src/test/kotlin/dev/klarheit/launcher/layout/LayoutEnginePackTest.kt"
Task: "T013 [P] [US1] Create DockAppResolverTest in app/src/test/kotlin/dev/klarheit/launcher/platform/DockAppResolverTest.kt"
Task: "T014 [P] [US1] Update HomeViewModelLaunchTest in app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelLaunchTest.kt"
Task: "T015 [P] [US1] Update AccessibleMoveTest in app/src/androidTest/kotlin/dev/klarheit/launcher/AccessibleMoveTest.kt"
Task: "T016 [P] [US1] Update DragInteractionTest in app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt"
Task: "T017 [P] [US1] Update HomePagingTest in app/src/androidTest/kotlin/dev/klarheit/launcher/HomePagingTest.kt"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1: Setup (`T001`–`T002`)
2. Complete Phase 2: Foundational (`T003`–`T005`)
3. Complete Phase 3: User Story 1 (`T006`–`T017`)
4. **STOP and VALIDATE**: Run `IosGridMetricsTest`, `LayoutEnginePackTest`, `DockAppResolverTest`, and `HomePagingTest` to verify the 4 × 4 grid, spacing, paging, and default dock before proceeding.

### Incremental Delivery

1. Setup + Foundational → 4 × 4 cell constants and colour tokens ready
2. Add User Story 1 → 4 × 4 layout, expanded vertical spacing, and default dock apps (MVP)
3. Add User Story 2 → Two-line centered labels with reserved clearance on the home grid
4. Add User Story 3 → Pure `#000000` home surface, `#FFFFFF` labels/dots, light system bars
5. Add User Story 4 → 16-cell persistence bounds and 100-app round-trip verification
6. Polish → Re-record Roborazzi goldens (`T034`), run full JVM suite (`T035`), run device/benchmark validation (`T036`)

---

## Notes

- `[P]` tasks modify separate files with no unmet dependencies within their phase.
- `[US1]`–`[US4]` map every user-story task to [spec.md](./spec.md) for traceability and independent testing.
- No 4 × 6 → 4 × 4 snapshot migration is implemented (`LayoutSnapshot.CURRENT_VERSION` stays `1`) because the app is unreleased.
- Commit after each phase or verified user story.
