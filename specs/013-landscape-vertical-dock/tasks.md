---

description: "Task list for 013 Landscape Side Dock, Icon Folder Previews and Single Drag Image"
---

# Tasks: Landscape Side Dock, Icon Folder Previews, Single Drag Image and Label Protection

**Input**: Design documents from `/specs/013-landscape-vertical-dock/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/landscape-home-contract.md, quickstart.md

**Tests**: Requested (owner works test-first). Each story's tests are written first and must fail before
the implementation (red run logged), then pass. Where a test needs a type or parameter that does not exist yet, the test task adds a minimal compiling stub (signature only, e.g. `LabelProtection.kt` with `LocalLabelProtection = staticCompositionLocalOf { false }`, `FolderIcon(iconLoader)` unused) that the story's implementation tasks then fill, so the red run fails on assertions, not on compilation. Contract rows L/M/P/D/F are pinned by JVM unit tests,
Robolectric node/pixel tests, Roborazzi goldens, connected tests and scripted emulator checks
(research R11, quickstart).

**Standing rules for every run**: hard `timeout` on each Gradle/adb run, grep-able progress markers, a
watchdog at ~2–3× the expected duration, logs under `build/013/`, `JAVA_HOME` = JBR 21 for unit tests,
device checks on the headless emulator (`emulator-5554`, `-gpu host -no-window`) only, connected runs
wrapped in `scripts/device-data-guard.sh` with `KLARHEIT_GUARD_DIR` in the scratchpad (reinstall + HOME
role before `restore`); the Pixel receives only the final release install (T040).

**Rotation in JVM tests**: the arrangement is derived from the safe-area constraints (research R1) and
the reference size from the full window's short side (HomeSurface's outer box), so a test simulates a
rotation by running under `w852dp-h852dp-xhdpi` and rendering `HomeSurface` inside a
`Box(Modifier.requiredSize(w, h))` whose size is switched between 393 × 852 dp and 852 × 393 dp through
a test-local `mutableStateOf` (one `setContent` per test); `requiredSize` keeps the box from being
clamped to the window.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: US1 landscape side dock + vertical paging, US2 folder icon previews, US3 single drag image, US4 label protection on image backgrounds

## Path Conventions

- Main code: `app/src/main/kotlin/dev/klarheit/launcher/`
- JVM/Robolectric tests: `app/src/test/kotlin/dev/klarheit/launcher/`
- Connected tests: `app/src/androidTest/kotlin/dev/klarheit/launcher/`
- Goldens: `app/src/test/screenshots/`

---

## Phase 1: Setup

**Purpose**: Baselines that later checks compare against.

- [X] T001 Create `build/013/` with `before/` copies of `app/src/main/kotlin/dev/klarheit/launcher/ui/home/{HomeSurface,PageGrid,DockDivider,PageDots,DragGhost,HomeDropResolver}.kt`, `ui/components/{IosGridMetrics,FolderIcon}.kt`, `ui/folder/FolderOverlay.kt`, `ui/components/{IconLabel,ChromeTuning}.kt`, `app/src/main/AndroidManifest.xml`, `app/build.gradle.kts`, `app/src/main/baseline-prof.txt`, a `keys-before.txt` (grep of the DataStore preference keys and the layout snapshot schema version, as `build/012/before/keys-before.txt`), and a copy of every golden in `app/src/test/screenshots/` as `build/013/goldens-before/`; run the full JVM suite + `verifyRoborazziDebug` (cap 20 min) into `build/013/baseline.txt` and record the test count
- [X] T002 Record the portrait paging jank baseline on the emulator with the release build (adapt `build/012/jank012.py` into `build/013/jank013.py` with an orientation argument; pads APKs for a second page) into `build/013/jank-portrait-before.txt` for SC-006

---

## Phase 2: Foundational (blocking all stories)

**Purpose**: one geometry API for placement and hit testing (research R2), with portrait behaviour and
goldens unchanged.

- [X] T003 Create `HomeGeometry` (sealed interface) in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/HomeGeometry.kt` with the members of data-model.md §2, declaring the `rtl: Boolean = false` defaults of `cellLeft`/`cellAt`/`dockSlotAt` on the interface (research R2 amended F4) (`HomeGeometry.columns`, `rows`, `cellCount`, `iconEdge`, `labelWidth`, `labelFontSize`, `columnPitch`, `rowPitch`, `cellLeft/cellTop`, `cellAt`, `dockSlotLeft/dockSlotTop`, `dockSlotWidth/Height`, `dockSlotAt`, divider geometry, dots placement, edge-dwell axis, `dockOriginX/Y` (dock container origin; dock slot positions are relative to it — portrait (0, `dockIconTop`), slot y 0, so `DockStack` in `HomeGridScreenshotTest` and the DockRow box in `DockDividerTest` stay valid), `emptyBands` (portrait: today's `gridBottom … dockIconTop` band))
- [X] T004 Make `IosGridMetrics` implement `HomeGeometry` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt` with values identical to today, dropping the default arguments from the overrides and marking `cellCount` etc. `override` (dock slots: `dockSlotLeft = dockCellLeft`, `dockSlotTop = dockIconTop`; divider horizontal at `dockDividerY`/`dockInsetBottomY`; dots row); keep every existing public member
- [X] T005 Switch `PageGrid`/`DockRow` (`ui/home/PageGrid.kt`), `DockDivider.kt`, `PageDots.kt`, `DragGhost.kt`, `HomeDropResolver.kt`, `HomeSurface.kt` (incl. `DropTargetHighlight`) from `IosGridMetrics` to `HomeGeometry`, placing dock slots with `dockSlotLeft/dockSlotTop` (relative to `dockOriginX/Y`) and PageGrid's empty band from `emptyBands`; no behaviour change (`FolderIcon`, `AppIcon` and `IconLabel` only use `IosGridMetrics` companion constants and stay as they are)
- [X] T006 Checkpoint: full JVM suite + `verifyRoborazziDebug` green with **no golden re-recorded** (pure refactor, FR-013), log `build/013/foundation.txt`

**Checkpoint**: user stories can start, in sequence US1 → US2 → US3 → US4 (their portrait parts are functionally independent of US1, but share the single test compilation unit and gating runs).

---

## Phase 3: User Story 1 - Landscape home with a side dock and vertical paging (Priority: P1) 🎯 MVP

**Goal**: in landscape, a 4-slot dock column at the start edge with a vertical glass divider, vertical
portrait-size dots, a 4 × C grid (C 4–6) showing the same pages, vertical paging; portrait unchanged.

**Independent Test**: rotate a populated multi-page home to landscape (a 393 × 852 phone, and a 1280 × 800 dp tablet: 5 columns): dock
column left (right in RTL) with divider, vertical dots of portrait size, 4 rows × C columns, vertical
swipes page and horizontal ones do not, rotating back shows the unchanged portrait layout.

### Tests for User Story 1 (write first, run red, log `build/013/us1-red.txt`)

- [X] T007 [P] [US1] `LandscapeGridMetricsTest` in `app/src/test/kotlin/dev/klarheit/launcher/ui/LandscapeGridMetricsTest.kt`: contract L1–L8 for 852 × 393, 915 × 412, 1280 × 800, 740 × 360, a 4-column narrow window (e.g. 560 × 360) and 200% font: C ∈ [4, 6]; C = 6 on 852 × 393, 915 × 412, 740 × 360 and 1600 × 800 (add 1600 × 800 to the windows tested), C = 5 on 1280 × 800, C = 4 on 560 × 360 (formula of contract L1); 4 rows with labels fit; `iconEdge ≤` the device's portrait `iconEdge`; dock slot k top = row k top (±1 px); order dock < divider line < dots < grid with no overlaps (the divider line = highlight + seam strip; the inner shadow may lie over the dock column up to `dockInsetX`, contract L3); dots diameter/spacing within 1 dp of the portrait values of the same window, also with landscape safe insets `top = 24 dp, bottom = 24 dp` (reference from the full window's short side, research R3 amended C1; FR-003, SC-001a); RTL mirrors x
- [X] T008 [P] [US1] `LandscapePagesTest` in `app/src/test/kotlin/dev/klarheit/launcher/layout/LandscapePagesTest.kt`: contract M1–M5 / data-model.md §3 — 5 and 6 columns (one page per portrait page, cell k ↔ k, cells 20–23 unmapped), 4 columns (continuation page only when one of cells 16–19 is occupied, continuation cell k ↔ 16 + k), round trip for every occupied cell of a 3-page layout with a folder, `firstLandscapePageOf`/`portraitPageOf` for rotation (FR-006, FR-006a, FR-007)
- [X] T009 [P] [US1] `HomeDropResolverTest` in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeDropResolverTest.kt`: portrait hover/drop unchanged; landscape `hover(pointer, landscapePage)` returns portrait page/cell (data-model.md §4 `DragState.hoveredPage`/`hoveredCell`), unmapped cells → no target, continuation page cells → 16–19, the dock column returns the slot under the pointer, a drop on an occupied landscape cell targets the portrait cell holding that app (folder creation path, FR-008); a folder-out drag hovering a continuation page resolves to cells 16–19 (research R6 amended I4)
- [X] T010 [P] [US1] `LandscapeHomeTest` in `app/src/test/kotlin/dev/klarheit/launcher/ui/LandscapeHomeTest.kt` (Robolectric, `w852dp-h393dp-xhdpi`, plus `w1280dp-h800dp-mdpi` and RTL): dock nodes only inside the start-edge column (right in RTL); `dots` vertical and between dock and grid; 4 rows × C columns from node bounds; vertical divider pixels by fixed columns (highlight on the grid side, seam, shadow fading to the dock icons' horizontal middle) reaching the physical top/bottom under vertical insets (`safeInsets = WindowInsets(top = 24.dp, bottom = 16.dp)`), nothing drawn on the grid side; swipe up/down changes page, swipe left/right does not (SC-002); size-switch rotation keeps the page per M5 and shows every item once (FR-007); a size-switch rotation during a drag cancels it and the item stays at its source (FR-007, D3); in a 560 × 360 dp box (4 columns) swiping from (p+1, 0) down to (p, 16) stays on the continuation page and Back from it goes to page 0 (M5); a drag started on a continuation page has source `Page(p, 16 + k)` (M6); unmapped cells carry no `cell_` tag (M6); in the 560 × 360 box a drop on the landscape page right after a continuation page is saved into the right portrait page and the dots read "Page x of n" with the landscape n (FR-006a, contract M7); a continuation before the current page appearing or disappearing through a layout change, and emptying the last page, keep the visible page and the ViewModel page consistent (contract M8, spec edge case "page count changes"); rotation during a drag cancels it for a page source, a dock source and a folder source (contract D3); a long-press in the landscape empty band (between dock column and grid area) opens the home menu; empty dock and a dock folder render
- [X] T011 [P] [US1] `LandscapeHomeConnectedTest` in `app/src/androidTest/kotlin/dev/klarheit/launcher/LandscapeHomeConnectedTest.kt`, hosted in `RotationHostActivity` (T043) so the composition survives a real rotation like `MainActivity`: rotate via `UiAutomation.setRotation`, restoring `ROTATION_0` and unfreezing rotation in `@After`, 10 rotations keep the saved layout identical (SC-003), vertical paging by swipe, drag an app from the grid into an empty dock-column slot and back, drag onto an app creates a folder, edge dwell at the bottom pages down (FR-008)

### Implementation for User Story 1

- [X] T043 [US1] Add a debug-only test host `RotationHostActivity` (a `ComponentActivity` with exactly `MainActivity`'s `configChanges`) in `app/src/debug/kotlin/dev/klarheit/launcher/RotationHostActivity.kt`, declared in `app/src/debug/AndroidManifest.xml`, for T011/T026 (connected tests otherwise run in the ui-test `ComponentActivity`, which is recreated on rotation); verify the release merged manifest does not contain it
- [X] T012 [P] [US1] Implement `LandscapeGridMetrics` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/LandscapeGridMetrics.kt` per research R3/R10 and data-model.md §2 (landscape column of the table), with the `windowShortSide` input (`HomeGeometry` inputs)
- [X] T013 [P] [US1] Implement `LandscapePages` in `app/src/main/kotlin/dev/klarheit/launcher/layout/LandscapePages.kt` per data-model.md §3 (`LandscapePage.portraitPage`, `LandscapePage.cellOffset`, `portraitCellOf`, `landscapeOf`, `firstLandscapePageOf`, `portraitPageOf`)
- [X] T014 [US1] Extend `HomeDropResolver` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeDropResolver.kt` with an optional `LandscapePages` and `hover(pointer, landscapePage)`; `Hover` gains `page` (portrait); hover/drop in portrait page and cell terms (research R6, contract M3); recreate it when the `LandscapePages` change; it holds a `() -> Int` current-landscape-page provider for HomeScreen's folder-drag path
- [X] T015 [P] [US1] Add `orientation` (`Horizontal` | `Vertical`) to `DockDivider` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockDivider.kt`: vertical draws the 012 layers with horizontal gradients, highlight on the grid side, shadow to the geometry's shadow end, mirrored in RTL (research R9, contract L6)
- [X] T016 [P] [US1] Add `vertical` to `PageDots` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageDots.kt`: beads in a `Column`, spacing compacted to the available height, same tag and semantics (research R10, contract L5)
- [X] T017 [US1] `PageGrid`/`DockRow` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt`: place `geometry.cellCount` cells from a landscape-page item map (landscape cell → item via `LandscapePages`) and dock slots in a column when the geometry says so; labels as portrait; every `SlotLocation.Page`, `LaunchOrigin.Page` and `cell_<page>_<cell>` tag uses portrait terms; unmapped cells get no `cell_` tag and are never drag sources (data-model.md identifiers, contract M6)
- [X] T018 [US1] `HomeSurface` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt`: arrangement switch (data-model.md §1 `HomeArrangement.landscape`), `VerticalPager` with its own `PagerState` per arrangement and the page mapping to/from the ViewModel's portrait `currentPage` (data-model.md §5), vertical dock `scrollable`, vertical edge dwell (contract P2), vertical divider placement widened by the vertical safe insets, vertical dots placement, `DropTargetHighlight` mapped with `landscapeOf`; measure `windowShortSide` on the outer box (research R3); re-sync the pager only when `portraitPageOf(pager.currentPage) != state.currentPage`, and key the landscape re-sync on the `LandscapePages` list too, keeping the shown `LandscapePage` identity (fallback `firstLandscapePageOf(currentPage)`, contract M8); every `onDragMove`/`dropTarget` page argument is `hover.page` or `portraitPageOf(pager.currentPage)`, edge dwell passes `portraitPageOf(target)` and clamps to the landscape page count, the dock `scrollable` and `PageDots` use the landscape page count (contract M7); landscape `emptyBands` take the empty-space tap/long-press; Back and double tap act on the landscape pager index (contract M5); record the arrangement at drag start and turn an `onDragEnd` arriving after the arrangement changed into `onDragCancel`, reading the arrangement through `rememberUpdatedState`, plus an effect that cancels a running drag only when the arrangement differs from the one recorded at composition/drag start (guarded like today's configuration cancel, never on first composition) (contract D3); T010/T025 start their drag after the first composition; `ui/home/HomeScreen.kt`'s folder-drag path passes the surface's current landscape page to `hover` (research R1, R4–R7)
- [X] T019 [US1] Goldens in `app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt` and `HomeGridScreenshotTest.kt`: re-record the existing landscape goldens (`home_landscape_852x393`, `bg_*_852x393`, other `w852dp-h393dp`) and add `landscape_tablet_1280x800`, `landscape_rtl_852x393`, `landscape_font_scale_200_852x393`, `landscape_4col_560x360`, `landscape_empty_dock_852x393`, `landscape_dock_folder_852x393`; update the landscape KDoc in `ResponsiveLayoutScreenshotTest` (it still says "landscape stays 4 × 4 centred")
- [X] T041 [US1] Rewrite the landscape cases that assert the old behaviour: `landscapeSwipeOnGridAppIconAdvancesPageWithoutLaunching` and `landscapeDockHorizontalSwipeAdvancesPagesWithoutLaunchingDockedApp` in `app/src/test/kotlin/dev/klarheit/launcher/ui/IconSwipePagingTest.kt` (vertical swipes page, horizontal swipes neither page nor launch, contract P1), and the landscape cases of `app/src/test/kotlin/dev/klarheit/launcher/ui/DockDividerTest.kt` (`dividerReachesThePhysicalEdgesUnderSideInsets[InRtl]`, `innerShadowDarkensTheInsetColumns`, helper `captureLandscapePair`; add a new `assertDockColumnBounds` and keep `assertDockBounds` for the portrait test that uses it) to the vertical band reaching the physical top/bottom under `WindowInsets(top, bottom)`, LTR and RTL (contract L6)
- [X] T020 [US1] Checkpoint: T007–T010 green, JVM suite + `verifyRoborazziDebug` green, T011 green on the emulator (guarded run), log `build/013/us1.txt`

**Checkpoint**: US1 is the MVP: the landscape home works end to end.

---

## Phase 4: User Story 2 - Folder previews show real app icons (Priority: P2)

**Goal**: every folder preview tile shows the app's icon miniature, no letters, both orientations.

**Independent Test**: a 2-app and a 9-app folder in portrait and landscape: each occupied tile shows the
app's icon, no text glyph; unloaded icons show the placeholder colour, then the icon.

### Tests for User Story 2 (write first, run red, log `build/013/us2-red.txt`)

- [X] T021 [P] [US2] `FolderPreviewIconTest` in `app/src/test/kotlin/dev/klarheit/launcher/ui/components/FolderPreviewIconTest.kt`: with an `IconLoader` over a fake `IconSource` returning solid-colour drawables per app, each occupied `folder_preview_slot` centre pixel equals that app's colour, no `Text` node under the folder, empty tiles white α 0.08, a source returning null keeps `placeholderColor`, 2 × 2 / 3 × 3 counts unchanged (contract F1–F4), in portrait and landscape (the landscape case needs T018); update `FolderIconPreviewTest.kt` for the new `iconLoader` parameter

### Implementation for User Story 2

- [X] T022 [US2] `FolderIcon` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt`: `iconLoader` parameter; per tile `produceState` + `iconLoader.load(app, tilePx, LocalIconStyle.effectiveFor(app))` drawn in the tile squircle over the placeholder colour (data-model.md §6 `FolderPreviewTile.image`, `FolderPreviewTile.background`); a null `LocalIconStyle` loads nothing; remove the letter `Text` (research R8)
- [X] T023 [US2] Pass the `IconLoader` to `FolderIcon` from `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` (`PageGrid`, `DockRow`) and `ui/home/DragGhost.kt` (its only callers)
- [X] T024 [US2] Re-record the goldens that show a folder (portrait; landscape ones after T019) in `app/src/test/screenshots/`; checkpoint: T021 green, JVM suite + `verifyRoborazziDebug` green, log `build/013/us2.txt`

---

## Phase 5: User Story 3 - A dragged app shows only once (Priority: P2)

**Goal**: while dragging, the item is drawn only as the drag ghost; its origin (cell, dock slot, folder
tile, folder preview tile) is empty; after drop/cancel it is drawn once.

**Independent Test**: drag from a page, from the dock and out of an open folder (portrait and landscape):
mid-drag the source position shows the background and the ghost shows the icon; cancel and rotation put
it back once.

### Tests for User Story 3 (write first, run red, log `build/013/us3-red.txt`)

- [X] T025 [P] [US3] `DragSourceHiddenTest` in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/DragSourceHiddenTest.kt`: with `HomeSurface` given a `DragState` (data-model.md §4 `DragState.source`) for a page cell and a dock slot (portrait; landscape after T018), and for a folder app composed as `HomeScreen` does (`HomeSurface`, then `FolderOverlay(drag = …)`, then `DragGhost` with the resolver from `onDropResolverChanged`, since `HomeSurface` draws no ghost for `InsideFolder` sources), the source area's pixels equal the same render without that item while the ghost is drawn at the pointer; the folder's preview is computed without the dragged app (compacted, grid size by the remaining count, contract F2); hidden sources expose no semantics (one node with the app's description: the ghost, contract D5); with `drag = null` the item is back; a real pointer drag (down, hold, move) keeps receiving moves after the source turns invisible (contract D1–D4)
- [X] T026 [P] [US3] Add a mid-drag single-image assertion to `app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt` (exactly one node with the dragged app's description while dragging, contract D5) and a rotation-during-drag check by real rotation in `LandscapeHomeConnectedTest` (`RotationHostActivity`, ViewModel-backed layout), asserting the item is back at its source and the saved layout unchanged (D3); rotation restored to `ROTATION_0` in `@After`

### Implementation for User Story 3

- [X] T027 [US3] `PageGrid`/`DockRow` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt`: `dragSource: SlotLocation?` (+ the page's `LandscapePage`, so continuation pages match portrait cells 16–19); the matching item stays composed with `graphicsLayer { alpha = 0f }`, no label and cleared semantics (`clearAndSetSemantics {}`) without touching pointer input (research R7, contract D5)
- [X] T028 [US3] `FolderGrid` in `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt` already draws the dragged tile at α 0 (`draggingCell`): also clear its semantics (contract D5); `FolderIcon` in `ui/components/FolderIcon.kt` computes its preview from the folder's apps without the dragged app while `drag.source` is `InsideFolder` of that folder (data-model.md §6 `FolderPreviewTile.app`, contract F2)
- [X] T042 [US3] In `app/src/test/kotlin/dev/klarheit/launcher/ui/home/IconBackgroundScreenshotTest.kt` (`darkDragGhost`), set the fixture's `DragState.source` to `SlotLocation.DockSlot(0)` (where the dragged `white` app actually is) and re-record `iconbg_dark_drag_ghost.png` (the only portrait non-folder golden US3 may change)
- [X] T029 [US3] Pass `state.drag?.source` from `ui/home/HomeSurface.kt` and `ui/home/HomeScreen.kt` to `PageGrid`, `DockRow`, `FolderOverlay` and the folder icons; checkpoint: T025 green, JVM suite + `verifyRoborazziDebug` green, T026 green on the emulator, log `build/013/us3.txt`

---

## Phase 6: User Story 4 - App names stay readable on image backgrounds (Priority: P2)

**Goal**: on the iOS 4 / iOS 6 backgrounds every name has a subtle centred dark halo; Black unchanged.

**Independent Test**: names over the brightest image areas in portrait and landscape get a ring ≥ 20%
darker than today with no visible box; names on Black, in folders and in the Safe are unchanged.

### Tests for User Story 4 (write first, run red, log `build/013/us4-red.txt`)

- [X] T044 [P] [US4] `LabelProtectionTest` in `app/src/test/kotlin/dev/klarheit/launcher/ui/components/LabelProtectionTest.kt`: `IconLabel` rows (short and ellipsised names; for ellipsised names the ring gain is also ≥ 20% in the ring segments outside the Text node's left, right and bottom bounds, proving the halo is not clipped to the text box, FR-015) over the iOS 4 / iOS 6 background images at their brightest label positions with `LocalLabelProtection` true: ring gain ≥ 20% in Rec.601 luma vs the unprotected render, portrait (11 dp) and landscape label sizes (contract LP2; stroke mask from a render of the text alone over transparent); pixels > 4 dp from strokes equal the unprotected render ± 2 levels (LP3); `false` → pixel-identical to the pre-013 label (LP1); `textAlpha = 0` hides the halo, toggling the local re-renders (LP4); `labelHaloEnabled(protection, sdkInt)` false for sdk 29/30 and for protection false, true for 31+ with protection (plain unit cases, no SDK 30 runtime needed); a `HomeSurface` case on IOS6 showing the halo on page and dock names with exactly one text node per name, a `HomeSurface` case switching `state.background` IOS6 → BLACK → IOS6 in one composition (halo, then identical to the unprotected render, then halo; FR-016, LP4), and `FolderOverlay` / `SafeOverlay` cases on IOS6 showing none (data-model.md §7 `LabelProtection.enabled`)

### Implementation for User Story 4

- [X] T045 [US4] Add `LocalLabelProtection` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/LabelProtection.kt`, draw the halo in `ui/components/IconLabel.kt` on API ≥ 31 only as a dilated copy (fill + `Stroke` draw style, round joins) softened by a small unbounded blur, alpha × `textAlpha`, `clearAndSetSemantics {}` like the shadow copy; if T044 shows the stroked copy clipped at the text box on ellipsised names, draw it from the main Text's layout instead (visible string via `onTextLayout`/`getLineEnd(0, visibleEnd = true)` + "…", `overflow = TextOverflow.Visible`) (research R12; data-model.md §7 `LabelProtection.haloAlpha`, `LabelProtection.haloStroke`, `LabelProtection.haloSoftness` with ChromeTuning extras `ha`/`hs`/`hb` in `ui/components/ChromeTuning.kt`), and provide it inside `ui/home/HomeSurface.kt` around pager and dock from `effectiveBackground.isImage`, not around folder/Safe overlays (research R12); tune the defaults with T044's ring-gain harness to the smallest α meeting LP2 (emulator debug build with `ha`/`hs`/`hb` only to judge the look), set them in T044's assertions and record them in `build/013/us4.txt`; the API gate is the pure `labelHaloEnabled(protection, sdkInt)` in `LabelProtection.kt`
- [X] T046 [US4] Re-record the goldens that render `HomeSurface` on an image background in `app/src/test/screenshots/` (`bg_ios4_*`, `bg_ios6_*`, `chrome_*_ios4/ios6`, `chrome_outer_column_360x800`, `chrome_suspended_missing_393x852`, `iconbg_transparent_home_ios4_light`, `iconbg_transparent_home_ios6_dark`, `iconbg_dark_safe`, `iconbg_transparent_safe`, `safe_*_ios4/ios6_*` (surface behind the Safe), landscape image goldens) and confirm each of them actually differs (the `dots_*_ios6` goldens capture only the dots and stay unchanged); checkpoint: T044 green, Black goldens unchanged by this story, JVM suite + `verifyRoborazziDebug` green, log `build/013/us4.txt`

---

## Phase 7: Polish & Cross-Cutting

- [X] T030 Golden diff: `build/013/golden_diff.py` (from `build/012/golden_diff.py`) comparing `build/013/goldens-before/` with `app/src/test/screenshots/`: fail when a portrait golden on the Black background without a folder changed (FR-013, FR-016), except `iconbg_dark_drag_ghost.png` (T042); every comparison tolerates ± 2 levels per channel (LP3); portrait goldens on image backgrounds may change only within 4 dp (8 px at xhdpi, scaled by the golden's density) of a label stroke pixel (all channels ≥ 0xF0 in the before image), except: goldens also containing a folder (US2), T042's, and those whose labels are dimmed or behind a scrim (`chrome_suspended_missing_393x852`, `iconbg_transparent_home_ios4_light`, `iconbg_transparent_home_ios6_dark`, `safe_*_ios4/ios6_*`, `iconbg_dark_safe`, `iconbg_transparent_safe`), for which only the listed change is recorded and T044 carries the measurement; list landscape and folder goldens changed; log `build/013/golden-diff.txt`
- [X] T031 Full JVM suite + `verifyRoborazziDebug` with `--rerun-tasks` (cap 20 min), log `build/013/unit.txt` with the test count from the XML
- [X] T032 Full connected suite on the emulator, guarded (cap 15 min), log `build/013/connected.txt` with per-suite results
- [X] T033 Scope check in `build/013/scope-check.md`: main manifest, `app/build.gradle.kts`, DataStore keys and layout snapshot schema unchanged versus `build/013/before/` (the debug-only `app/src/debug/AndroidManifest.xml` entry of T043 is the one allowed addition, absent from the release merged manifest); `checkNoWidgetSupport` passes
- [X] T034 Emulator release check `build/013/dc013.py` (release APK, pads for a second page): landscape screenshots for Black/iOS 4/iOS 6, 3-button and gesture navigation, RTL (`cmd locale set-app-locales … ar`), 200% font; checks SC-001 (dock column, no dock content outside the start-edge column, 4 rows, 6 columns), SC-001a (dot size vs portrait), SC-002 (adb swipes), SC-004 (folder tiles not letters), SC-005 (mid-drag single image via `input motionevent`, 1.5 s hold), SC-007 visually (iOS 4/iOS 6 screenshots portrait and landscape: names readable, no box; the measured gain and 4 dp rule come from T044); log `build/013/device-check.md`
- [X] T035 Landscape jank with `build/013/jank013.py landscape` on the release build: median ≤ `jank-portrait-before.txt` median + 1 pp (SC-006), log `build/013/jank-landscape.txt`
- [X] T036 Trace every acceptance scenario (US1-1…US4-3), FR-001–FR-016 and SC-001–SC-007 to its test/golden/device check in `build/013/device-check.md`
- [X] T037 Restore the emulator (pads, Klarheit and test APK uninstalled, HOME role to the stock launcher, rotation/locale/font settings reset) and stop only the emulator process started for this feature; log in `build/013/device-check.md`
- [X] T038 Before T035, update `app/src/main/baseline-prof.txt` for changed signatures: method rules whose descriptors use `Ldev/klarheit/launcher/ui/components/IosGridMetrics;` in `HomeSurfaceKt`, `PageGridKt`, `PageDotsKt`, `DragGhostKt`, `DockDividerKt`, and `FolderIconKt;->FolderIcon-*`, rewritten to the new signatures (`HomeGeometry`, `FolderIcon`'s `iconLoader`) and class rules added for `LandscapeGridMetrics`, `LandscapePages`, `LabelProtectionKt`; record the before/after grep in `build/013/scope-check.md`
- [X] T039 Note in `specs/009-drag-reorder-feedback/spec.md` (one dated line under Clarifications) that its "original vanishes during drag" requirement is delivered by 013 US3
- [X] T040 Final release build and install on the Pixel (USB or via the Pi): same signer as the installed build, `adb install -r` (keeps data), HOME role is `dev.klarheit.launcher`, screenshot; no tests on the Pixel; log `build/013/release-install.md`

---

## Dependencies & Execution Order

- Phase 1 → Phase 2 → stories. US2 and US3 depend on Phase 2 for their portrait parts; their landscape
  cases (T021, T024, T025, T026) need US1's T018/T019 and run after them;
  `PageGrid.kt` is edited by T017 → T023 → T027, `HomeSurface.kt` and `HomeScreen.kt` by T018 → T029
  (→ T045 for the label-protection provider): run those sequentially in that order. T026 extends
  `LandscapeHomeConnectedTest` and runs after T011 and T043.
- US4 depends only on Phase 2 (T045 edits `HomeSurface.kt` after T018/T029; `IconLabel.kt` and `ChromeTuning.kt` are only touched by T045); its landscape goldens follow T019.
- Within each story: tests (red) → implementation → checkpoint.
- T022 before T028 (both in `FolderIcon.kt`). T038 before T035; T030–T036 after all stories; T037 after the last
  emulator use; T040 last.

### Parallel opportunities

- US1 tests T007–T011 in parallel; T012, T013, T015, T016 in parallel (separate files).
- Stories run strictly in sequence (US1 → US2 → US3 → US4): `app/src/test` compiles as one unit, so a story's red tests written early would break the previous story's green checkpoint.

```text
Example (US1): T043, then T007, T008, T009, T010, T011 together → red run → T012 + T013 + T015 + T016 together → T014 → T017 → T018 → T019 → T041 → T020
```

## Implementation Strategy

1. Setup + Foundational (portrait identical) → US1 (MVP: landscape home) → validate.
2. US2 (folder previews) → validate.
3. US3 (single drag image) → validate.
4. US4 (label protection) → validate.
4. Polish: golden diff, full suites, emulator release check, jank, trace, Pixel install.

## Coverage

| Requirement | Tasks |
|-------------|-------|
| FR-001 dock column, RTL mirrored | T007, T010, T012, T017, T018, T019, T034 |
| FR-002 vertical divider | T010, T015, T018, T019, T034, T041 |
| FR-003 vertical dots, short-side size | T007, T010, T016, T018, T034 |
| FR-004 4 rows × 4–6 columns | T007, T010, T012, T019, T034 |
| FR-005 vertical paging | T010, T011, T018, T034, T041 |
| FR-006 / FR-006a same pages, landscape moves saved as portrait | T008, T009, T011, T013, T014, T017 |
| FR-007 rotation keeps page, no layout change, cancels a drag | T008, T010, T011, T018, T026, T043 |
| FR-008 edit-mode actions in landscape | T009, T011, T018 |
| FR-009 / FR-010 folder miniatures | T021, T022, T023, T024, T034 |
| FR-011 / FR-012 single drag image | T025, T026, T027, T028, T029, T034, T042 |
| FR-013 portrait unchanged | T006, T030 |
| FR-014 / FR-015 label halo on image backgrounds, subtle | T044, T045, T046, T030, T034 |
| FR-016 Black unchanged, live switch | T044, T045, T030 |
| SC-001 / SC-001a | T007, T010, T034 |
| SC-002 | T010, T011, T034 |
| SC-003 | T008, T011, T043 |
| SC-004 | T021, T034 |
| SC-005 | T025, T026, T034 |
| SC-006 | T002, T035 |
| SC-007 | T044, T034 |

## Phase 8: Convergence

- [X] T047 Reset a folder preview tile's loaded icon whenever its app, size or style changes (and clear it when the tile becomes empty) in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt`, with a regression test in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/DragSourceHiddenTest.kt` that starts a folder drag-out on an existing composition and checks the preview shows each remaining app once and the freed tile empty per FR-010, FR-011, SC-005 (contradicts)
- [X] T048 Place the drop-target highlight and the drag image with absolute offsets so RTL does not mirror the already-mirrored x again, in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DragGhost.kt`, with an RTL landscape test in `app/src/test/kotlin/dev/klarheit/launcher/ui/LandscapeHomeTest.kt` (highlight over the hovered dock slot / cell, ghost under the pointer) per edge case "Right-to-left languages", FR-008 (contradicts)
- [X] T049 Measure the full window synchronously (no first frame with the safe height as the short side) in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt`, with a first-frame test in `app/src/test/kotlin/dev/klarheit/launcher/ui/LandscapeHomeTest.kt` per FR-003, contract L1/L5 (partial)
- [X] T050 Extend `build/013/jank013.py` with a drag mode (long-press, move across cells, release) and measure portrait drag on `build/013/before/app-release-before.apk` vs landscape drag on the 013 release build on the emulator; median ≤ before + 1 pp; log `build/013/jank-drag.txt` per SC-006 (partial)
- [X] T051 In `app/src/test/kotlin/dev/klarheit/launcher/ui/components/LabelProtectionTest.kt` take the landscape label size from `LandscapeGridMetrics` (852 × 393 dp), cover all 8 background × orientation × name cases, add a landscape HomeSurface halo-count case, and pixel-compare the Black step of the background switch with an unprotected render per T044, SC-007, FR-016 (partial)
- [X] T052 Record in `specs/013-landscape-vertical-dock/research.md` (Amended note under R12) that the halo is the stroked copy only, because the opaque text covers the fill area, and (Amended note in the plan's T038 rationale, `build/013/scope-check.md`) why class-wide wildcard rules replaced rewritten synthetic-lambda signatures per R12/T045, T038 (contradicts)

## Phase 9: Convergence

- [X] T053 Place the drag image of a drag out of a folder from the root origin of the box it is drawn in (not the pager's `gridOrigin`), so it stays under the finger with safe-area insets in portrait and landscape, in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`, with an edge-to-edge connected test in `app/src/androidTest/kotlin/dev/klarheit/launcher/FolderDragOutTest.kt` per FR-008, SC-005 (partial)

## Phase 10: Convergence

- [X] T054 Place the landscape empty-space strip (`emptyBands`, already mirrored) and the empty-area menu anchor (a physical pointer) from the physical top-left with absolute offsets, so in RTL landscape the strip between the dock column and the grid takes long-press/taps and the menu opens at the finger, in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/home/EmptyAreaMenu.kt`, with an RTL case in `app/src/test/kotlin/dev/klarheit/launcher/ui/LandscapeHomeTest.kt` per FR-008, edge case "Right-to-left languages", data-model.md §2 `emptyBands` (contradicts)
