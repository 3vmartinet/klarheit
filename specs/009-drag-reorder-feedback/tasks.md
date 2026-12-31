---
description: "Task list for Icon Drag Reorder Feedback"
---

# Tasks: Icon Drag Reorder Feedback

**Input**: Design documents from `/specs/009-drag-reorder-feedback/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/home-009-contract.md`, `quickstart.md`

**Tests**: Included because the plan and quickstart define automated JVM and connected tests, and the spec has measurable success criteria. Write each story's tests before its implementation and confirm they fail first.

**Organization**: Tasks are grouped by user story so each story is an independent increment. Every task includes exact file paths; `[P]` marks tasks in different files with no incomplete dependencies.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: User story label (`[US1]`, `[US2]`, `[US3]`)
- Include exact file paths in every description
- Long test runs follow the owner's rules: hard timeout, grep-able progress markers (`DREORDER step=`, `DWELL step=`, `SWAY step=`), and a watchdog.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: confirm the existing single-module project needs no dependency, build or persistence-schema setup.

- [ ] T001 Verify the baseline and confirm no build or schema change is needed: run `timeout 540 ./gradlew :app:testDebugUnitTest :app:checkNoWidgetSupport` with JDK 21 (Robolectric SDK 36), and inspect `app/build.gradle.kts` and `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutSnapshot.kt` (`CURRENT_VERSION = 3` stays unchanged, no new library, no widget APIs). Record any pre-existing failures before editing code. (traces FR-014)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: runtime drag session and displayed-layout plumbing shared by US1 and US2. US3 only needs the existing active `DragState`; it can start after this phase too.

**⚠️ CRITICAL**: No user-story implementation can begin until this phase is complete.

- [ ] T002 Implement the pure runtime drag session in `app/src/main/kotlin/dev/klarheit/launcher/layout/DragReorder.kt`: `DragSession`, `DragReorder.lift(baseLayout, item, source)` and `DragReorder.cancel(session)`, with no Android types, following `data-model.md` (`DragSession.item`, `DragSession.source`, `DragSession.baseLayout`, `DragSession.workingLayout`, `DragSession.hole`, `DragSession.placeholder`, `DragSession.swaps`) and invariants D1–D5. Lift removes the item from its page/dock slot, keeps a lifted folder as cargo in `folders`, removes a folder-sourced app from its exact folder cell while keeping the folder tile/reference/object even when temporarily empty, leaves pages un-reindexed while dragging, respects the `data-model.md` pinned-gap rule (`HomePage.pinnedGaps`: never places an item in a pinned cell and leaves commit pin updates to the existing-move equivalents), and defensively leaves `workingLayout` unchanged if `source` does not hold `item`. (traces FR-002, FR-010)
- [ ] T003 Wire live drag sessions into `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`, `DragState.kt` and `HomeUiState.kt`: add `DragState.placeholder` (`data-model.md`: `DragState.placeholder`); keep the committed `layout` separate from the active `DragSession`; `onDragStart` starts a session via `DragReorder.lift` and ignores a second start while one is active (D11); publish `session.workingLayout` through `HomeUiState.layout` (`data-model.md`: `HomeUiState.layout`, `DragSession.workingLayout`) while dragging and the committed layout otherwise; keep `onDragUpdate` pointer/hover-only with no committed-layout mutation; make `onDragCancel` clear any active session and drag idempotently and publish the committed layout with no save (the shared cancel path reused by edit-mode entry and interruptions). No persistence/schema change. (traces FR-002, FR-010)

**Checkpoint**: Foundation ready — US1, US2 and US3 can proceed in priority order.

---

## Phase 3: User Story 1 - Reorder icons with one drag preview (Priority: P1) 🎯 MVP

**Goal**: dragging an app or folder tile shows only the drag preview, never a duplicate at the source; existing drop outcomes, cancel/interruption restore and persistence keep working.

**Independent Test**: long-press and drag an app from a grid cell, dock slot or open folder to an empty cell/dock slot/another page: source has no copy and `drag_ghost` is visible; quick drop on another app creates a folder, on a folder adds to it; Back/rotation/`ON_STOP`/gesture cancellation restores the pre-drag layout; a successful move survives a fresh repository read.

### Tests for User Story 1

> Write these tests first and confirm the story-specific assertions fail against the current implementation.

- [ ] T004 [P] [US1] Create `app/src/test/kotlin/dev/klarheit/launcher/layout/DragReorderTest.kt` with JVM tests for lift, existing drop rules and cancel (contract D1–D12, C5, C7 pure parts): lift from page/dock/folder tile/inside folder with D1–D5 invariants; drop on an empty page cell, another page, an empty dock slot from a page/folder source and back at source; DockSlot→DockSlot quick drops keep the existing no-op/refusal (folder on any dock slot; app on an empty dock slot not the placeholder); quick app-on-app creates a folder at its page-cell or dock-slot target containing `[target, dragged]` using the supplied `folderName` (derived from dragged/working target labels) and deterministic `folderIdProvider`, including on a full dock; app-on-folder appends, including to a docked folder when the dock is full; folder-over-app and folder-over-folder keep existing swap positions (page-grid and page↔dock where allowed); folder drag-out quick drops (free cell, dock, app creates folder, folder merges, own-folder refusal, emptied source folder removed on commit); full-dock refusal only where existing rules refuse a page/folder-tile dock move, plus null-target refusal; commit normalisation drops/reindexes empty pages, packs folder pages, updates `HomePage.pinnedGaps` like the equivalent `LayoutEngine` moves (a dock-slot dwell-swap hole leaves a vacated page cell unpinned; a page/folder hole pins it until filled), validates with no cell in both `cells` and `pinnedGaps`, and bumps revision once. Log `DREORDER step=` markers. (traces FR-001, FR-003, FR-004, FR-009, FR-010; SC-002, SC-009)
- [ ] T005 [P] [US1] Create `app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelDragTest.kt` with JVM tests for the drag lifecycle (C5–C11): second `onDragStart` ignored; `HomeUiState.layout` shows the working layout during drag and committed layout after; `onDragUpdate` never mutates or persists the committed layout; drop commits and saves once with one revision bump; refusal/null drop restores the pre-drag layout and shows the full-dock snackbar when applicable; `onDragCancel`, `onConfigurationChanged` and `onHomeHidden` discard the drag with no save; reconciliation cancels an active drag before reconciling; Reset stays blocked; entering edit mode during a drag cancels the active session, restores the pre-drag layout (discarding swaps) and saves nothing. Use the real `LayoutRepository` backed by an in-memory fake `DataStore<Preferences>` so saves can be counted. (traces FR-003, FR-008, FR-010, FR-014, FR-015; SC-002, SC-006)
- [ ] T006 [P] [US1] Create `app/src/androidTest/kotlin/dev/klarheit/launcher/DragReorderFeedbackTest.kt` with Compose tests for single preview and existing drag/drop gestures (D1–D6, D9–D12, C6 via Back/config, C11 edit-mode entry): grid, dock and folder-drag-out drags show `drag_ghost` while the source `icon_...`/`folder_...` node and its cell/slot show no tile; quick drops on an empty cell, another page and empty dock slot place the tile; a dock-slot-to-dock-slot quick drop without swaps keeps the existing no-op; quick app-on-app creates the folder; app-on-folder appends; folder-drag-out quick drops keep feature-006 outcomes; hold-and-release opens the menu without starting drag/sway; Back and configuration change cancel and restore; entering edit mode during a drag cancels and restores the pre-drag layout. Log `DREORDER step=` markers and use per-test timeouts. (traces FR-001, FR-002, FR-003, FR-004, FR-010, FR-014; SC-001, SC-002, SC-006, SC-009)

### Implementation for User Story 1

- [ ] T007 [US1] Implement `DragReorder.drop(session, target, folderName, folderIdProvider)` in `app/src/main/kotlin/dev/klarheit/launcher/layout/DragReorder.kt` (matching research R3 and factoring/reusing rule helpers from `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutEngine.kt` without changing `LayoutEngine.move` behaviour), applying existing rules to `session.workingLayout` plus `session.item` per `data-model.md` (`DragSession.item`, `DragSession.baseLayout`, `DragSession.workingLayout`, `DragSession.hole`, `DragSession.placeholder`): place on an empty page cell, an empty dock slot from a page cell or folder, or the active placeholder from any source (including a dock-slot placeholder after a dock→dock swap); create a folder on an app at the target place (page cell or dock slot, including a full dock) with target first then dragged using the supplied `folderName` (derived by the ViewModel from the dragged app and working-layout target app via `LayoutEngine.folderNameFrom`) and `folderIdProvider`, without removing a displaced app now at the pre-drag source; append on a folder (including a docked folder on a full dock); swap folder-over-X for page-grid and page↔dock targets where the existing rule allows by moving the target into `hole` and placing the lifted folder at the target; and refuse null, existing-rule refusal (including a page item or page folder-tile move to a full dock where no folder outcome applies), own-folder, DockSlot→DockSlot folder drop off the active placeholder, app drop on an empty non-placeholder dock slot from a dock slot, or no-change drops by returning `baseLayout`. Commit normalisation removes an emptied source folder/reference, packs folder pages, applies the `data-model.md` pinned-gap rule (`HomePage.pinnedGaps` updates matching the equivalent existing `LayoutEngine` transition; no cell in both `cells` and `pinnedGaps`; vacated swap cells pinned only when still empty and only for page/folder holes, never a dock-slot hole), drops/reindexes empty pages, validates and bumps revision once; a content-equal result returns `baseLayout` unchanged. (traces FR-003, FR-004, FR-007, FR-008, FR-009, FR-010)
- [ ] T008 [US1] Wire `HomeViewModel.onDragEnd` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt` to `DragReorder.drop`, supplying a folder name computed from the dragged app and the `session.workingLayout` target app via `LayoutEngine.folderNameFrom` (never stale committed-layout occupants) and a folder-id provider (default random UUID like `LayoutEngine.move`): on a real change update committed layout and persist once user-initiated through `applyUserLayout`, close the folder overlay when an app really left a folder, clear the session/drag; on refusal or no change clear the session, restore/publish `baseLayout`, and show `The dock is full` when the target is a dock slot, the pre-drag dock is full and no change was committed (matching existing `onDragEnd`; a successful app-on-dock-app/folder drop shows no snackbar); keep `DragState.placeholder` (`data-model.md`: `DragState.placeholder`, `DragSession.placeholder`) and displayed `HomeUiState.layout` (`data-model.md`: `HomeUiState.layout`) coherent. (traces FR-003, FR-008, FR-009, FR-015; SC-002)
- [ ] T009 [US1] Separate real finger-up drops from gesture cancellation: add `onDragCancel: () -> Unit` to `Modifier.slotGestures` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/Gestures.kt` and call it instead of `onDragEnd` when a drag is cancelled, the pointer gesture is aborted, or the gesture host is actually disposed (never on working-layout recomposition because T011 keeps the gesture owner composed); thread an optional defaulted callback through `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt`, `FolderIcon.kt`, `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` (`PageGrid` and `DockRow`), `HomeSurface.kt`, `HomeScreen.kt`, `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt` and `FolderOverlay.kt`, wired to `actions.onDragCancel` / `viewModel.onDragCancel`. Keep direct callers (`DragGhost`, screenshot tests) compiling via defaults. (traces FR-010)
- [ ] T010 [US1] Complete interruption handling (C6/C9/C11): in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt` cancel any active session via the shared cancel path in `onConfigurationChanged`, in `onHomeHidden` before `onCloseSafe`, and before `reconcileIfPossible` reconciles installed apps; in `HomeScreen.kt` make the Back handler cancel any active drag (`state.drag != null`) and in `HomeSurface.kt` restrict its Back handler to idle edit-mode/page handling (`state.drag == null`) so all drags share one cancel path; keep Reset blocked during drag; make `onEditModeChanged(true)` cancel any active session, clear `DragState` and publish the committed layout without saving (discarding swaps), not merely null the drag. (traces FR-010, FR-014; SC-006)
- [ ] T011 [US1] Finish single-preview rendering and stable gesture ownership in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt`, `HomeScreen.kt`, `PageGrid.kt`, `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt`, and `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt`/`FolderIcon.kt`: render pages, dock and open folder tiles from the displayed working layout so the lifted app/folder visual and its `icon_...`/`folder_...` node are absent from its source (including while a folder-source drag is still inside the panel), while keeping the active drag detector on a stable per-slot/cell gesture-owner node owned by each slot/cell wrapper in `PageGrid`/`DockRow`/`FolderGrid` (separate icon visuals from gesture ownership, e.g. via a visual-only/gesture-disabled path on `AppIcon`/`FolderIcon`, so there is no duplicate detector), keyed only on stable slot identity (not slot contents or the lifted tile node) and composed across working-layout updates so removing the lifted tile never disposes the gesture or self-cancels the drag; for a grid-source drag keep the source page's gesture owner composed for the whole drag even after edge paging turns two or more pages away (expand `beyondViewportPageCount` to cover at least the source page before/while paging or otherwise keep it composed, returning to `1` when idle) so pager disposal never cancels the drag; render `icon_...`/`folder_...` visuals and semantics only when an occupant exists; keep a lifted folder's cargo resolvable for `DragGhost`; keep the folder overlay composed during folder-source drags; ensure no hidden gesture-owner layer or `FolderGrid.draggingCell` handling hides a displaced app after a swap, and that displaced apps render in swapped slots/cells; confirm `DropTargetHighlight` still highlights a hovered empty/original cell. No widget APIs introduced. (traces FR-002, FR-003, FR-005, FR-007, FR-014; SC-001)

**Checkpoint**: US1 works independently: single preview, existing drops, cancel/interruption and persistence.

---

## Phase 4: User Story 2 - Hover-dwell swap shows where the icon will land (Priority: P1)

**Goal**: a 600 ms continuous ≥50% overlap over an app icon swaps it into the dragged tile's current hole, shows one placeholder, supports swap chains, dock↔grid, folder-over-app and folder drag-out swaps, and keeps earlier swaps on later quick drops.

**Independent Test**: drag A over B and hold ≥600 ms: B appears at A's initial cell and B's former cell becomes empty; release drops A there. Repeat over C to chain, hover B to swap back; drag from dock/grid both ways; drag a folder tile over an app; drag an app out of an open folder over a grid/dock app; hold an app over a folder >600 ms with no swap; cancel after swaps restores everything.

### Tests for User Story 2

- [ ] T012 [P] [US2] Create `app/src/test/kotlin/dev/klarheit/launcher/ui/home/DwellResolverTest.kt` with pure JVM tests for dwell geometry and selection (W11, W12, W14; `data-model.md`: `DwellTarget.location`, `DwellTarget.app`, `DWELL_MS`, `MIN_OVERLAP`): preview footprint is an `iconEdge` square centred on the pointer; 49% vs exactly 50% overlap; greater overlap wins; exact tie picks the target icon rect containing the preview centre; deterministic fallback grid before dock and lower index; folders and empty slots skipped; only visible page and dock considered; RTL icon rects; folder-source drags return no candidate while `leftFolder == false`; candidate identity changes when slot or occupant changes. Log `DWELL step=` markers. (traces FR-005, FR-006)
- [ ] T013 [US2] Extend `app/src/test/kotlin/dev/klarheit/launcher/layout/DragReorderTest.kt` (created by T004) with JVM tests for dwell swaps and post-swap commits (W1–W10, W15–W17, C1–C4): swap moves the target app into the current hole and makes the target the single placeholder (D1–D3 hold, `HomePage.pinnedGaps` never overlaps `cells`, commit validates and pin updates match the equivalent `LayoutEngine` move/swap: a page-cell or folder-cell hole pins the vacated target page cell until filled, a dock-slot hole leaves it unpinned); five-swap chains across grid, pages and dock (including a dock→dock dwell swap and release on its dock placeholder) keep exactly one placeholder with no loss/duplication; swap-back; folder tile over app allowed while app over folder and folder over folder are rejected; folder drag-out swap inserts the target at the dragged app's exact folder cell/order while the folder tile stays; drop on the placeholder/free slot keeps earlier swaps; quick drop after swaps on another app creates `[target, dragged]` folder with the previous placeholder left empty and the displaced app at the pre-drag source intact, including a quick drop on the displaced app after swapping back whose folder name is derived from the dragged app and working-layout target app (never stale committed occupants); app on folder appends with placeholder empty and the displaced app at the pre-drag source intact; dragged folder tile over app/folder moves target into the current hole; DockSlot→DockSlot drops off the placeholder keep the existing no-op/refusal. Log `DREORDER step=` markers. (traces FR-005, FR-006, FR-007, FR-008, FR-009, FR-010, FR-015; SC-004, SC-005, SC-009, SC-010)
- [ ] T014 [US2] Extend `app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelDragTest.kt` (created by T005) with JVM tests for `onDwellSwap` (`data-model.md`: `DwellTarget.location`, `DwellTarget.app`, `DragSession.hole`, `DragSession.placeholder`, `DragSession.swaps`, `DragState.placeholder`): guards require active drag, `leftFolder` for folder-source drags and the expected `ItemRef.App` still at the target location; stale/folder/empty targets are ignored; repeated swaps update working layout, `state.drag.placeholder` and displayed `HomeUiState.layout` without persistence; cancel restores pre-drag exactly (W16); a drop after swaps saves once with earlier swaps kept (C1–C4, C8), including a post-swap quick app-on-app drop whose saved folder name comes from the dragged app and working-layout target app rather than stale committed-layout occupants. (traces FR-005, FR-007, FR-008, FR-009, FR-010; SC-004, SC-006)
- [ ] T015 [US2] Extend `app/src/androidTest/kotlin/dev/klarheit/launcher/DragReorderFeedbackTest.kt` (created by T006) with connected Compose tests for dwell swaps (W1–W15, W17, C1–C4) and multi-page grid drags: using `composeRule.mainClock`, 590 ms of continuous ≥50% overlap does not swap and 610 ms swaps; moving away, below 50% or to another target resets the timer; displaced app renders at the initial slot and placeholder renders empty with `state.drag.placeholder`; release in placeholder drops there without a folder; 5-swap chain keeps one placeholder; grid↔dock both directions and dock app over dock app; folder tile over app swaps; app over folder held >600 ms never swaps and adds to the folder; folder over folder never swaps; folder drag-out only swaps after `leftFolder`; quick drop after a swap keeps the earlier swap and leaves the previous placeholder empty; a grid-source drag (with ≥3 pages available) edge-pages two or more pages away stays active with its preview and can dwell-swap/drop on the new page while preserving earlier swaps. Log `DWELL step=` markers. (traces FR-005, FR-006, FR-007, FR-008, FR-009, FR-010, FR-014, FR-015; SC-003, SC-004, SC-005, SC-006, SC-009, SC-010)
- [ ] T016 [P] [US2] Extend `app/src/androidTest/kotlin/dev/klarheit/launcher/FolderDragOutTest.kt` with connected tests for folder drag-out dwell swaps (W14–W16, SC-011): no dwell candidate/swap while the pointer stays inside the folder panel; after `leftFolder`, dwelling over a grid or dock app moves it into the dragged app's exact folder place/order while the folder tile stays and the app's former slot becomes the placeholder; release drops the dragged app there and the folder keeps the swapped app; cancel restores folder contents/order and grid/dock exactly; existing 50-drag-out invariants still hold. Log `DWELL step=` markers. (traces FR-005, FR-007, FR-010, FR-015; SC-006, SC-011)

### Implementation for User Story 2

- [ ] T017 [US2] Implement pure `DragReorder.swap(session, target)` in `app/src/main/kotlin/dev/klarheit/launcher/layout/DragReorder.kt` per `data-model.md` (`DragSession.item`, `DragSession.source`, `DragSession.workingLayout`, `DragSession.hole`, `DragSession.placeholder`, `DragSession.swaps`): require a live session, target holding an `ItemRef.App`, and dragged item `App` or `Folder`; remove the target app, place it into `session.hole` (page cell, dock slot, or exact `InsideFolder` folder cell), set `hole = target`, `placeholder = target`, increment `swaps`, and reject folder/empty targets. Preserve D1–D5 and folder cargo; apply the `data-model.md` pinned-gap rule (`HomePage.pinnedGaps`): writing the target app into a page-cell hole clears that cell's pin; removing the target app from a page cell pins the vacated cell only when the hole is a page cell or folder cell, not when the hole is a dock slot (matching `moveToDock`), and a target app in a dock slot/folder has no page pin to set; later writes clear pins at any filled cell so `HomePage.pinnedGaps` never overlaps `cells`. (traces FR-005, FR-007, FR-015)
- [ ] T018 [US2] Implement `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DwellResolver.kt` with `DwellTarget`, `DWELL_MS = 600L` and `MIN_OVERLAP = 0.50f` (`data-model.md`: `DwellTarget.location`, `DwellTarget.app`, `DWELL_MS`, `MIN_OVERLAP`): compute icon rects from `IosGridMetrics` (`iconLeft`/`cellTop`/`iconEdge` for visible-page cells; `dockIconLeft`/`dockIconTop`/`iconEdge` for dock slots) plus root `gridOrigin`, preview square of side `iconEdge` centred on pointer, overlap fraction = intersection area / `iconEdge²`, eligible targets are occupied `ItemRef.App` on the visible page or dock only, return `null` for folder-source drags with `leftFolder == false`, choose greatest overlap then pointer-in-rect tie-break then grid-before-dock/lower-index fallback. (traces FR-005, FR-006)
- [ ] T019 [US2] Add `onDwellSwap: (DwellTarget) -> Unit = {}` to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeActions.kt` and implement guarded `HomeViewModel.onDwellSwap` in `HomeViewModel.kt`: require an active session, reject folder-source drags while `!leftFolder`, verify the working-layout occupant at `target.location` is `ItemRef.App(target.app)`, apply `DragReorder.swap`, update `DragState.placeholder` (`data-model.md`: `DragState.placeholder`, `DragSession.hole`, `DragSession.placeholder`, `DragSession.swaps`), and publish the new displayed `HomeUiState.layout` (`data-model.md`: `HomeUiState.layout`) without persisting. (traces FR-005, FR-006, FR-007, FR-008)
- [ ] T020 [US2] Add the dwell timer in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt`: derive the candidate with `DwellResolver` from `state.drag`, displayed working layout, pointer, root `gridOrigin`, visible pager page, `metrics`, `rtl` and folder-source `leftFolder`; own a `LaunchedEffect(candidate)` that awaits `delay(DWELL_MS)` then calls `actions.onDwellSwap(candidate)`; candidate identity changes (away/below 50%/different slot or occupant/paging target off screen/drag end/folder exit) cancel and restart the timer; never run without a candidate or while a folder-source drag is still inside the panel. Use `data-model.md`: `DWELL_MS`, `DwellTarget.location`, `DwellTarget.app`. (traces FR-005, FR-006, FR-007)
- [ ] T021 [US2] Wire the displayed working layout through `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` and `HomeSurface.kt` for swap rendering: pass `onDwellSwap = viewModel::onDwellSwap` into `HomeActions`, resolve `openFolder`, folder menus and `DragGhost` folder cargo from `state.layout` (working while dragging), keep the folder overlay composed during folder-source drags (hidden after `leftFolder`), render displaced apps in swapped slots and the placeholder slot/cell with no tile/label while remaining hoverable. Cite `data-model.md`: `HomeUiState.layout`, `DragSession.workingLayout`, `DragSession.placeholder`. (traces FR-002, FR-005, FR-007, FR-008, FR-009, FR-015)

**Checkpoint**: US1 and US2 both work independently; P1 reorder experience is complete.

---

## Phase 5: User Story 3 - Grid icons shake while a drag is active (Priority: P2)

**Goal**: visible home-grid and dock app/folder tiles sway with deterministic staggered phases while a drag is active, stop upright within 0.3 s on drop/cancel, and stay still under reduced motion.

**Independent Test**: start a grid, dock or folder drag and observe `TileSwayAngle`/recordings: visible grid and dock tiles sway within ±2° with staggered phases and ~600 ms period; preview/placeholder/open-folder tiles report 0; folder-source sway starts only at `leftFolder`; edge-paged page sways; drop/cancel gives 0 within 300 ms; reduced motion gives 0 throughout while dwell/drop still work.

### Tests for User Story 3

- [ ] T022 [P] [US3] Create `app/src/test/kotlin/dev/klarheit/launcher/ui/components/SwayTest.kt` with pure JVM tests for sway math (`data-model.md`: `SWAY_PERIOD_MS`, `SWAY_AMPLITUDE_DEG`, `SWAY_STOP_MS`, `SwayClock.progress`, `SwayClock.envelope`, `Phase`, `Angle`, `Active`, `Reduced motion`): 600 ms period is ~1.67 cycles/s within 1.5–2; amplitude peaks at 2° (measurable 0.5–3°); sine angle formula; deterministic distinct grid and dock phases in `[0,1)`; envelope reaches 0 within ≤150 ms; reduced motion always returns 0; active predicate covers drag active, not reduced motion, grid/dock or folder-source `leftFolder`. Log `SWAY step=` markers. (traces FR-011, FR-012, FR-013; SC-007, SC-008)
- [ ] T023 [US3] Extend `app/src/androidTest/kotlin/dev/klarheit/launcher/DragReorderFeedbackTest.kt` (created by T006; coordinate with T015 edits) with connected Compose tests for sway (Y1–Y8): while dragging, visible grid and dock app/folder tiles expose `TileSwayAngle` within ±2° with staggered phases and ~600 ms period; drag preview, placeholder and open-folder/Safe tiles report 0; folder-source drag has 0 until `leftFolder=true` then grid/dock sway; edge paging (including a grid-source drag turned two or more pages away) keeps the drag active, shows a swaying new page while dock keeps swaying, and gives no sway to offscreen source pages kept composed; drop/cancel yields `TileSwayAngle == 0` and still within 300 ms; reduced motion yields 0 throughout while dwell swap/placeholder/quick-drop folder/cancel still work; hover/drop target and landing positions stay unchanged. Log `SWAY step=` markers. (traces FR-011, FR-012, FR-013, FR-014, FR-015; SC-007, SC-008)
- [ ] T024 [P] [US3] Extend `app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt` with connected tests for edit-mode/sway interplay (Y3, Y6, Y9): edit mode without a drag reports zero sway (`TileSwayAngle == 0`) and keeps existing jiggle behaviour; with a drag active (started while already in edit mode), sway overrides edit jiggle and `drag_ghost` reports no sway/jiggle; after drop, cancel and configuration cancellation sway stops (`TileSwayAngle == 0` within 300 ms), edit jiggle resumes if still in edit mode, and the preview is gone. Log `SWAY step=` markers. (traces FR-012, FR-014; SC-007)

### Implementation for User Story 3

- [ ] T025 [US3] Implement `app/src/main/kotlin/dev/klarheit/launcher/ui/components/TileSway.kt`: pure sway constants/functions and `rememberSwayClock(active, reducedMotion)` / `Modifier.tileSway(clock, phase)` / `TileSwayAngle` semantics key, following all rules in `data-model.md` (`SWAY_PERIOD_MS`, `SWAY_AMPLITUDE_DEG`, `SWAY_STOP_MS`, `SwayClock.progress`, `SwayClock.envelope`, `Phase`, `Angle`, `Active`, `Scope`, `Reduced motion`, `Stop`, `Independence`): one shared clock per surface, deterministic grid phase `(pageIndex * 20 + cell) * 0.173 mod 1` and dock phase `(slot * 0.137 + 0.41) mod 1`, angle `envelope * 2 * sin(2π * (progress + phase))`, reduced motion runs no clock and returns 0, inactive drag animates envelope 1→0 over 150 ms then stops at 0, rotation applied in `graphicsLayer.rotationZ` with state read only in the layer/semantics lambdas (no per-frame grid recomposition), and `TileSwayAngle` readable by tests via the semantics/graphicsLayer read path without recomposing the grids each frame. (traces FR-011, FR-012, FR-013; SC-007, SC-008)
- [ ] T026 [US3] Integrate optional sway into `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt` and `FolderIcon.kt`: add defaulted `swayClock`/`swayPhase` parameters and apply the sway rotation with `Modifier.tileSway` while composing with existing `rememberJiggle` (sway overrides jiggle during a drag, edit-mode jiggle stays when no sway clock is active), keeping bounce scale independent and `graphicsLayer`-only for rotation; expose `TileSwayAngle` (0 when no clock/reduced motion) per `data-model.md`: `SwayClock.progress`, `SwayClock.envelope`, `Angle`, `Active`, `Scope`, `Reduced motion`, `Stop`, `Independence`. `DragGhost`, `FolderGrid` and Safe calls receive defaults/no clock so preview and open-folder tiles stay still. (traces FR-011, FR-012, FR-013; SC-007, SC-008)
- [ ] T027 [US3] Wire sway in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` and `PageGrid.kt`: create one `rememberSwayClock` in `HomeSurface` with active predicate from `state.drag` (folder-source only after `leftFolder`) and the `reducedMotion` parameter; pass the clock and page/cell phases to `PageGrid` only for the visible page (`pagerState.currentPage`, including after edge paging) and dock slot phases to `DockRow`; offscreen pages kept composed for T011's gesture ownership receive no sway clock; never pass it to `DragGhost`, `FolderGrid` or Safe overlays; idle/edit mode has no sway and drop/cancel returns all angles to 0 within 150 ms; keep `PageGrid`/`DockRow` new parameters defaulted so existing direct callers/goldens compile unchanged. Cite `data-model.md`: `SWAY_PERIOD_MS`, `SWAY_AMPLITUDE_DEG`, `SWAY_STOP_MS`, `SwayClock.progress`, `SwayClock.envelope`, `Phase`, `Angle`, `Active`, `Scope`, `Reduced motion`, `Stop`, `Independence`. (traces FR-011, FR-012, FR-013; SC-007, SC-008)

**Checkpoint**: all three user stories work independently.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: full validation, regression fixes, emulator evidence and final release.

- [ ] T028 Run the full JVM suite, Roborazzi goldens and no-widget check with a hard timeout (`timeout 540 ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug :app:checkNoWidgetSupport > build/009/unit.txt 2>&1`), fix any regressions, and update existing tests that assumed `HomeUiState.layout` equals the committed layout mid-drag (`HomeViewModelResetTest.kt`, `HomeViewModelSafeTest.kt`); confirm snapshot fixture tests pass with `LayoutSnapshot.CURRENT_VERSION = 3` (`data-model.md` persisted tables) and idle/dock/folder goldens are unchanged (sway/golden assertions use reduced motion or a fixed clock). Grep `DREORDER step=`, `DWELL step=`, `SWAY step=` in logs. (traces FR-013, FR-014, FR-015; SC-002, SC-004, SC-008)
- [ ] T029 Run the connected suite on emulator `emulator-5554` (AVD `Medium_Phone_API_37.0`) with `timeout 1200 ./gradlew :app:connectedDebugAndroidTest > build/009/connected.txt 2>&1` and a watchdog; verify new `DragReorderFeedbackTest`, `DragInteractionTest`, `FolderDragOutTest` plus existing `SafeFlowTest`, `ResetFlowTest`, `HomePagingTest`, `HomeTapsTest`, `AccessibleMoveTest`, `TapLaunchTest` all pass; fix failures and rerun. (traces FR-014; SC-002, SC-003, SC-004, SC-005, SC-006, SC-007, SC-008, SC-009, SC-010, SC-011)
- [ ] T030 Execute the emulator validation in `specs/009-drag-reorder-feedback/quickstart.md` §3 and write evidence to `build/009/device-check.md`: record clips/frames confirming single preview and sway amplitude/phase/stop, run dwell timing and swap-chain/quick-drop/folder-drag-out trials, toggle system animation scales off with a restore trap and confirm zero rotation with all interactions still working, verify persistence with force-stop, reinstall `adb install -r` and a layout dump showing `version: 3`, and spot-check multi-page edge paging/menus/Move icon/Safe/Reset. (traces FR-013, FR-014; SC-001, SC-002, SC-003, SC-004, SC-006, SC-007, SC-008, SC-011)
- [ ] T031 Cross-story code cleanup in `app/src/main/kotlin/dev/klarheit/launcher/layout/DragReorder.kt`, `layout/LayoutEngine.kt`, `ui/home/{DwellResolver.kt,HomeViewModel.kt,HomeSurface.kt,HomeScreen.kt,PageGrid.kt,HomeActions.kt,DragState.kt,HomeUiState.kt}`, `ui/components/{TileSway.kt,AppIcon.kt,FolderIcon.kt,Gestures.kt}` and `ui/folder/{FolderGrid.kt,FolderOverlay.kt}`: remove dead locals/duplicated overlap or commit logic, keep comments aligned with the clarified rules, confirm sway remains graphicsLayer-only with no extra transitions per tile, and confirm no widget/AppWidget APIs were added. (traces FR-011, FR-014)
- [ ] T032 Final release install on the Pixel only after T028–T031 pass, following `specs/009-drag-reorder-feedback/quickstart.md` §4: run `ANDROID_SERIAL=57021FDCR0068L scripts/device-data-guard.sh backup`, build `:app:assembleRelease`, install `app/build/outputs/apk/release/app-release.apk` on the Pixel, confirm the existing arrangement is preserved and one dwell-swap drop persists after pressing Home, and leave the release installed. (traces FR-014, FR-015; SC-002)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies.
- **Foundational (Phase 2)**: depends on Setup; **blocks all user stories**.
- **User Stories (Phases 3–5)**: all depend on Foundational. US1 and US2 touch shared files (`DragReorder.kt`, `HomeViewModel.kt`, `HomeSurface.kt`, `HomeScreen.kt`, `DragReorderTest.kt`, `HomeViewModelDragTest.kt`, `DragReorderFeedbackTest.kt`), so implement US1 before US2; US2 test tasks T013–T015 extend files created by US1 (T004–T006). US3 is not fully independent of shared files: only T022 (`SwayTest.kt`) and T025 (`TileSway.kt`) can start after Foundational in parallel with US1/US2; T026 edits `AppIcon.kt`/`FolderIcon.kt` after US1 T009/T011, T027 edits `HomeSurface.kt`/`PageGrid.kt` after US1 T010/T011 and US2 T020/T021, T023 extends `DragReorderFeedbackTest.kt` after T006 and T015, and T024's connected run (`DragInteractionTest.kt`) waits for T025–T027.
- **Polish (Phase 6)**: depends on all desired user stories.

### User Story Dependencies

- **US1 (P1)**: starts after Foundational; no dependency on US2/US3. Delivers single preview, existing drop outcomes, cancel/interruption, persistence.
- **US2 (P1)**: starts after US1, because it builds on US1's drop/commit plumbing (`DragReorder.drop`, ViewModel session coroutines) and extends its test files; also testable independently through the contract dwell scenarios.
- **US3 (P2)**: pure sway work T022/T025 starts after Foundational and observes active drag state; its shared-file wiring is serialized after US1/US2 as noted above (`AppIcon.kt`/`FolderIcon.kt` after T009/T011, `HomeSurface.kt`/`PageGrid.kt` after T011/T020/T021, `DragReorderFeedbackTest.kt` after T006/T015, and `DragInteractionTest.kt` connected verification after T025–T027).

### Within Each User Story

- Test tasks come before implementation tasks; confirm story-specific tests fail first.
- Pure engine/model tasks precede ViewModel/UI wiring.
- UI rendering wiring precedes story checkpoint validation.

### Parallel Opportunities

- **Phase 1/2**: T001 is single; T002 and T003 are sequential (T003 needs `DragSession`).
- **US1**: T004, T005 and T006 touch different test files and can run in parallel; after T002/T007, implementation T009 (gestures across separate files) can proceed alongside T008/T010/T011 only where files do not overlap; keep shared `HomeViewModel.kt`/`HomeSurface.kt` edits sequential.
- **US2** (after US1): T012 and T016 create/extend their own test files and T013–T015 extend US1-created test files, so the test tasks touch different files and can run in parallel once US1 is complete (T013–T015 are not marked `[P]` because they depend on T004–T006); T017 and T018 can run in parallel after tests; T019, T020 and T021 are mostly separate files (`HomeActions.kt`/`HomeViewModel.kt`, `HomeSurface.kt`, `HomeScreen.kt`) but share call-site wiring, so review together.
- **US3**: T022 and T024 touch different test files and can be prepared after Foundational, but T024's connected verification waits for T025–T027; T023 extends `DragReorderFeedbackTest.kt` after T006 (and T015) exists. T025 (`TileSway.kt`) can start after Foundational; T026 (`AppIcon.kt`/`FolderIcon.kt` integration) follows T025's `TileSway.kt` API and US1 T009/T011's stable gesture-owner/icon refactor; T027 (`HomeSurface.kt`/`PageGrid.kt` wiring) follows T025, T026, US1 T010/T011 and US2 T020/T021.
- **Polish**: T031 can run while T028 results are reviewed; T029 requires T028, T030 requires T029, T032 requires all prior tasks.

---

## Parallel Example: User Story 1

```bash
# Launch the three US1 test tasks together (different files):
Task: "Create JVM lift/drop/cancel tests in app/src/test/kotlin/dev/klarheit/launcher/layout/DragReorderTest.kt"
Task: "Create JVM ViewModel drag lifecycle tests in app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelDragTest.kt"
Task: "Create connected single-preview/drop tests in app/src/androidTest/kotlin/dev/klarheit/launcher/DragReorderFeedbackTest.kt"
```

## Parallel Example: User Story 2

```bash
# After US1 is complete, launch all US2 test tasks together (different files):
Task: "Create DwellResolver JVM tests in app/src/test/kotlin/dev/klarheit/launcher/ui/home/DwellResolverTest.kt"
Task: "Extend DragReorderTest with swap/commit tests in app/src/test/kotlin/dev/klarheit/launcher/layout/DragReorderTest.kt"
Task: "Extend HomeViewModelDragTest with onDwellSwap tests in app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelDragTest.kt"
Task: "Extend DragReorderFeedbackTest with dwell timing/swap tests in app/src/androidTest/kotlin/dev/klarheit/launcher/DragReorderFeedbackTest.kt"
Task: "Extend FolderDragOutTest with folder drag-out dwell/cancel tests in app/src/androidTest/kotlin/dev/klarheit/launcher/FolderDragOutTest.kt"
```

## Parallel Example: User Story 3

```bash
# T022/T024 test files can be prepared after Foundational; T024's run needs T025–T027; run T023 after T006 (and T015) exists:
Task: "Create sway math tests in app/src/test/kotlin/dev/klarheit/launcher/ui/components/SwayTest.kt"
Task: "Extend DragReorderFeedbackTest with sway semantics/timing tests in app/src/androidTest/kotlin/dev/klarheit/launcher/DragReorderFeedbackTest.kt"
Task: "Extend DragInteractionTest with edit-mode/sway-stop tests in app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (T001) and Phase 2 (T002–T003).
2. Complete Phase 3 (T004–T011): tests first, then pure drop/commit/ViewModel/rendering/gesture cancellation.
3. **STOP and VALIDATE**: run JVM tests for `DragReorderTest` and `HomeViewModelDragTest` plus connected `DragReorderFeedbackTest` for D1–D12 and C5–C11.
4. Deploy the debug build to emulator `emulator-5554` for a single-preview smoke check if desired.

### Incremental Delivery

1. Setup + Foundational → foundation ready.
2. US1 → single preview and existing reorder behavior (MVP).
3. US2 → dwell-swap reorder feedback, placeholder, chains, folder-over-app, folder drag-out swaps.
4. US3 → staggered sway, reduced-motion disabling, upright stop.
5. Polish → full JVM/golden/connected validation, emulator evidence, cleanup and final Pixel release.

---

## Notes

- `[P]` tasks mean different files with no dependency on incomplete tasks.
- `[Story]` labels provide traceability to `spec.md` user stories.
- Tests for each story must be written before its implementation and observed to fail on the relevant assertions.
- Every task ends with `(traces ...)` listing the `FR-###` / `SC-###` IDs it covers.
- All data-model field constraints are cited in implementing tasks (`DragSession.*`, `DwellTarget.*`, `DWELL_MS`, `MIN_OVERLAP`, `DragState.placeholder`, `HomeUiState.layout`, `HomePage.pinnedGaps` pinned-gap rule, sway constants/`SwayClock.progress`/`SwayClock.envelope`/rules).
- No persisted model or snapshot version changes; no widget support is added.
