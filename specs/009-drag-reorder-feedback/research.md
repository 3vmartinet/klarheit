# Research: Icon Drag Reorder Feedback

## R1. Single drag preview and working layout

- **Finding**: today `HomeViewModel.onDragStart` only creates a `DragState`; the committed
  `HomeLayout` still renders the source tile while `DragGhost` draws a second copy. Folder
  drag-out hides its source cell with `alpha = 0` in `FolderGrid`, which is a local hack and
  would hide the wrong tile once a swap places another tile at the source position.
- **Decision**: add a pure `DragSession` (new `layout/DragReorder.kt`) holding:
  - `item: ItemRef` — the lifted tile;
  - `source: SlotLocation` — its initial position (`Page`, `DockSlot`, or `InsideFolder`);
  - `baseLayout: HomeLayout` — the committed layout captured at drag start;
  - `workingLayout: HomeLayout` — the displayed arrangement during the drag;
  - `hole: SlotLocation` — the current empty landing slot (initially `source`);
  - `placeholder: SlotLocation?` — the visible empty space created by swaps (`null` until the
    first completed swap);
  - `swaps: Int` — number of completed dwell swaps in this drag.
- At drag start `workingLayout = DragReorder.lift(baseLayout, item, source)`:
  - **App from a page cell or dock slot**: remove its `ItemRef.App` from that slot; the cell
    becomes empty. Do not remove empty pages while dragging, so page indices and
    `SlotLocation.Page` remain stable.
  - **Folder tile from a page cell or dock slot**: remove its `ItemRef.Folder` reference from
    that slot. Keep the `Folder` object (and its apps) in `folders`; it is cargo for the
    duration of the drag and is put back on commit.
  - **App from inside a folder**: remove the app from its exact cell in the folder's page
    map, leaving the other folder cells and the folder reference/tile in place. The folder
    tile stays at its grid/dock cell. If the folder becomes empty during the drag, it is
    kept in the working layout with an empty page so the tile does not vanish mid-drag;
    commit applies the 006 rule that removes an emptied folder (unless a swap put an app
    into its place).
- The UI renders `workingLayout` while the drag is active (exposed as `HomeUiState.layout`,
  the displayed snapshot) and `state.drag` carries pointer/hover flags and `placeholder` for
  tests and highlighting. `HomeViewModel` keeps the committed layout separately and never
  saves a working layout.
- **Gesture ownership**: the active drag detector must live on a stable per-slot/cell
  gesture-owner node keyed only on stable slot identity (not slot contents), or an equivalent
  composed gesture-only node, and stay composed across working-layout updates for grid, dock
  and folder drag-out. Otherwise removing the lifted tile from the rendered layout disposes
  its `pointerInput` coroutine and fires the cancellation path mid-drag. For a grid-source
  drag, the source `PageGrid` also sits inside a pager with `beyondViewportPageCount = 1`;
  edge-paging two or more pages away would dispose that page and cancel the drag. Keep the
  source page composed for the whole drag (expand the beyond-viewport range to cover at least
  the source page before/while paging, or otherwise keep the owner composed), restoring `1`
  when idle. The lifted tile's visual and `icon_`/`folder_` nodes stay absent, and a displaced
  app swapped into the source cell renders normally without being hidden by the owner (see
  R6). Offscreen source pages kept composed receive no sway clock.
- A working layout is intentionally **not** passed to `HomeLayout.validate()` while a drag is
  active: a lifted folder can be temporarily unreferenced and the lifted item is absent.
  Every committed result is normalised (empty pages dropped/reindexed, emptied source folder
  removed, folder pages packed, pinned gaps updated like the equivalent `LayoutEngine`
  transition per `data-model.md`) and validated before saving.
- **Rationale**:
  - Removing the lifted tile from the displayed layout makes FR-002 hold by construction:
    there is exactly one copy (the preview) at the source slot; after a swap the source slot
    holds the displaced tile and renders normally.
  - Swaps become simple moves into the single hole, so sequences and swap-back are easy to
    reason about and test without Compose.
  - Keeping page indices stable while dragging preserves edge paging and multi-page swaps;
    only the committed result is normalised.
- **Alternatives considered**:
  - Hiding the source slot by `SlotLocation`/alpha in the composables: breaks after a swap
    (the displaced tile at the source would be hidden) and leaves working state split across
    UI nodes.
  - Mutating the committed layout directly during drag: cancellation would need a full undo
    copy and interrupted drags could leave partial swaps persisted or visible to
    reconciliation; a separate working layout is cleaner.

## R2. Working layout and swap algebra

- **Decision**: one pure transition `swap(session, target): DragSession` handles every dwell
  swap. Preconditions checked by the resolver/engine:
  - the drag is active;
  - for a folder-source drag, `leftFolder` is true;
  - `target` is a page cell on any page or a dock slot and currently holds an
    `ItemRef.App` in `workingLayout`;
  - the dragged item is an `ItemRef.App` or `ItemRef.Folder` (folder tiles may swap over app
    icons; folder-over-folder and app-over-folder are never swap targets).
- The transition:
  1. Take the target app `T` out of `target` in `workingLayout`.
  2. Put `T` into the current `hole`:
     - if `hole` is a `Page` or `DockSlot`, place `ItemRef.App(T)` there;
     - if `hole` is `InsideFolder(folderId, folderPage, cell)`, put `T` into that exact
       folder cell (the dragged app's original place in the folder), preserving the folder's
       other cells and order. This is the "overlapped app moves into the dragged app's place
       in the folder; the folder tile stays in its grid cell" rule.
  3. Set `hole = target` and `placeholder = target`.
- Consequences:
  - The hole starts at the dragged tile's initial position (or the dragged app's folder cell
    for folder drag-out), so the first swap moves the overlapped app to the dragged tile's
    initial position and makes the overlapped app's former cell/slot the empty placeholder.
  - Every later swap moves the new target app into the current placeholder and makes the
    target's former cell/slot the new placeholder. There is always exactly one placeholder
    after the first swap.
  - Hovering the icon now at the initial position and dwelling calls the same transition:
    the app moves back into the current placeholder, and the initial position becomes the
    placeholder (the swap is undone).
  - Swapping grid↔dock works in both directions because `hole` and `target` are just
    `SlotLocation`s. Swaps across pages work because `target` can be a cell on any page once
    that page is visible.
  - `placeholder` is the visible empty slot; the dragged tile is still absent from the
    working layout until drop, so the only empty slots created by swaps are tracked by the
    single `placeholder`.
  - For folder drag-out, the first swap changes the source folder cell from the lifted app
    to the target app; subsequent swaps only move apps among grid/dock slots, leaving the
    folder content intact.
- **Invariants** (asserted by pure tests):
  - `workingLayout` contains every app/folder from `baseLayout` exactly once except the
    lifted item (for a lifted folder, its apps stay inside the cargo folder);
  - after `k > 0` swaps exactly one `placeholder` exists, it equals `hole`, and it is empty in
    `workingLayout`;
  - a swap chain never loses or duplicates an app and preserves folder references except the
    temporary cargo folder case.
- **Alternatives considered**:
  - Mutating folders by removing and appending apps: would move the displaced app to the end
    of the folder order instead of the dragged app's place (violating FR-005 and folder order
    visible in previews).
  - Recomputing swaps from the pre-drag layout on every dwell: complicates swap-back and
    quick drops after swaps; chaining on the working layout matches the spec's "current empty
    space" model.

## R3. Drop commit rules

- **Decision**: `DragReorder.drop(session, target, folderName, folderIdProvider)` applies
  the existing feature-001/006/007 drop rules to the working layout and lifted item, then
  normalises and validates the result. `target` is the existing
  `HomeDropResolver.dropTarget(...)` (or `null` when released outside any slot).
- **Successful drops**:
  - **Target is an empty page cell, an empty dock slot from a page cell or inside a folder,
    or the active placeholder (any source)** (includes the placeholder and dropping back at
    the original position): place the lifted item there (`ItemRef.App` or `ItemRef.Folder`).
    If a folder-source app was lifted and its folder is now empty, remove the folder and its
    tile reference (006 rule). This covers FR-003, FR-008, FR-005 dock/grid landing after
    swaps, and dropping back at the original position.
  - **Dock→dock quick drops** keep existing rules: a `DockSlot`→`DockSlot` folder quick drop
    off the active placeholder and an app quick drop on an empty non-placeholder dock slot
    are no-ops/refusals; app-on-docked-app/folder still takes the folder rows below.
    Dropping on the active placeholder is always allowed (for example a dock-slot
    placeholder after a dock→dock dwell swap).
  - **App over app** (quick release before dwell, whether or not earlier swaps completed):
    create a new folder at the target place (page cell or dock slot, including on a full
    dock) containing the target app first and the dragged app second (the existing
    `createFolder` order/name rule). The
    folder name is derived from the dragged app and the working-layout target app via
    `LayoutEngine.folderNameFrom`, not from committed-layout occupants (which are stale after
    a swap). Previous swaps remain: the displaced apps stay where the swaps put them and the
    previous placeholder stays an ordinary empty slot (FR-009 scenario 9); the displaced app
    now at the pre-drag source is not removed. For a
    folder-source app, remove the source folder if it becomes empty.
  - **App over folder**: append the dragged app to the target folder (existing
    `moveIntoFolder`; including a docked folder on a full dock; refused when the target is
    the source folder itself). Previous swaps remain and the placeholder stays empty; the
    displaced app now at the pre-drag source is not removed.
  - **Folder tile over app or folder**: existing folder-over-X swaps positions. In the
    working model, move the target item into the current `hole` and place the lifted folder
    at `target` for page-grid cells and page↔dock targets where the existing rule allows
    (page→dock swaps remain subject to full-dock refusal). With no prior swap, `hole` is the
    folder's initial position, reproducing existing swap behaviour exactly. With prior swaps,
    the target lands in the current placeholder, so no item is lost and no stale empty space
    remains. The cargo folder is put back at `target` with its contents unchanged.
    DockSlot→DockSlot folder drops keep the existing no-op/refusal.
  - **Dock full**: preserve existing refusal for `moveToDock` only (for example a page item
    or page folder tile moved onto a full dock where no folder outcome applies). App over
    docked app/folder still creates/appends even when the dock is full. `onDragEnd` shows
    "The dock is full" when the target is a dock slot, the pre-drag dock is full and no
    change was committed.
- **Refused / no-target drops**: `target == null`, a drag-out app released on its own folder
  tile, an existing-rule refusal (including a full-dock refusal where no folder outcome
  applies), or any rule that changes nothing (`moved == baseLayout` content)
  produces **no layout change**. If swaps had completed during such a drag, the drag is
  discarded and the pre-drag layout restored (same outcome as cancellation). This keeps
  "refused move leaves layout unchanged" true and never loses the lifted item.
- **Commit normalisation**:
  - Put the lifted item into the final layout (not into the working layout before
    validation);
  - remove an emptied source folder and its reference;
  - pack folder pages in the preserved order;
  - apply the pinned-gap updates from `data-model.md` as the equivalent existing
    `LayoutEngine` transition would;
  - drop empty pages and reindex pages like existing moves (only on commit, not during
    drag);
  - `validate()` (I1/I2/I4/I8), bump revision once, and persist once via `applyUserLayout`.
- **Rationale**:
  - Reusing existing rules means quick drops keep exact pre-009 behaviour while swaps remain
    in the working layout; the hole gives a well-defined destination for any target
    displaced by existing folder-over-X swap rules after earlier swaps.
  - Putting the lifted item back only at commit keeps the working layout simple and avoids
    temporarily creating folders/pages that would have to be undone on cancel.
- **Alternatives considered**:
  - Calling `LayoutEngine.move` directly on the working layout with the lifted item still
    hidden: `move` looks up the source item and fails because the lifted item is absent from
    its source slot; reconstructing a full layout with the lifted item temporarily at a
    synthetic slot would risk duplicate apps and validation failures.

## R4. Overlap detection and dwell timer

- **Decision**: add `ui/home/DwellResolver.kt` (pure geometry, analogous to
  `HomeDropResolver`):
  - Preview footprint is a square of side `metrics.iconEdge` centred on the pointer in root
    coordinates (the same footprint as the drag preview before its visual lift, so normal
    and reduced-motion modes share identical dwell targets and hit geometry). The visual
    1.12× lift in `DragGhost` is presentation only and does not change the overlap area.
  - Target icon rectangles come from `IosGridMetrics`: `cellRect(cell, rtl)`/icon rect on the
    currently visible page, and `dockIconLeft(slot, rtl)`/`dockIconTop` with `iconEdge` for
    dock slots. Only the visible page and the dock are considered (other pages are not
    on screen).
  - Overlap fraction = intersection area / target icon area (`iconEdge²`), using the target
    icon square. Eligible targets are occupied `ItemRef.App` slots; `ItemRef.Folder` slots
    are skipped (app-over-folder never swaps); empty slots are skipped.
  - A target qualifies when overlap fraction ≥ 0.50. If several qualify, pick the greatest
    overlap; on an exact tie, pick the one whose icon rect contains the preview centre
    (the pointer); if still tied, deterministic order: grid page cell before dock slot,
    lower slot index first.
  - For a folder-source drag, no candidate is returned while `!leftFolder`; eligibility
    starts as soon as the pointer leaves the folder panel (existing feature-006 rule).
  - Candidate identity is `DwellTarget(location: SlotLocation, app: AppKey)` so a timer
    resets if a different app occupies the same slot.
- **Timer**: `HomeSurface` recomputes the candidate from `state.drag`, working layout,
  visible page, pointer and `HomeDropResolver` metrics, and owns a `LaunchedEffect(candidate)`
  with `delay(600)` (constant `DWELL_MS = 600L`) calling `actions.onDwellSwap(candidate)`.
  - Moving off the icon, below 50%, onto another slot/app, paging to a page where the target
    is not visible, or a completed swap changes the candidate key and cancels/restarts the
    effect, so only continuous overlap with one target reaches 600 ms (FR-005/FR-006).
  - Before swapping, the ViewModel verifies the drag is active, folder left rules hold, and
    the target slot still holds the expected `ItemRef.App` (guards recomposition/event races).
  - The timer is UI-driven like edge-dwell paging (450 ms), with `mainClock.advanceTimeBy`
    testability; `DwellResolver` itself is pure and JVM-tested.
  - No swap occurs when the drag is over an empty slot, over a folder tile, or over a
    folder-source drag still inside the panel.
- **Rationale**:
  - 600 ms sits inside the requested 0.5–1 s range and gives a deliberate but responsive
    dwell.
  - Using the unscaled icon footprint avoids dwell geometry changing with the lift animation
    or reduced motion.
  - Keying a single `LaunchedEffect` on candidate identity automatically implements the
    reset rules without background timers or missed pointer moves.
- **Alternatives considered**:
  - Hit-testing by cell/slot only (`HomeDropResolver.hover`): the pointer can be in a cell
    while the preview overlaps the icon less than 50%, and pointer-centre hit would ignore
    the requested overlap threshold and tie-break.
  - Timer in the ViewModel using pointer timestamps: would require passing geometry into
    the ViewModel and duplicating Compose frame timing; existing drag timers (`edge-dwell`,
  folder exit) live in the Compose layer.

## R5. Sway animation

- **Decision**: new `ui/components/TileSway.kt`:
  - A shared `SwayClock` is created once per `HomeSurface` via
    `rememberSwayClock(active: Boolean, reducedMotion: Boolean)`. While active it runs one
    frame/infinite transition producing `progress` in `0..1` over `SWAY_PERIOD_MS = 600`
    (≈1.67 left-right cycles/s, inside the 1.5–2 requirement). A `graphicsLayer` read only
    touches the layer, avoiding grid recomposition per frame.
  - Each tile gets a deterministic phase offset in `[0, 1)`: grid phases from
    `(pageIndex * 20 + cell) * 0.173f mod 1` and dock phases offset separately (for example
    `(slot * 0.137f + 0.41f) mod 1`), so visible tiles are out of step and the pattern is
    stable across recompositions and tests. Adjacent grid/dock tiles have distinct phases.
  - Angle: `swayAngleDegrees(progress, phase, envelope) = envelope * 2f * sin(2π(progress + phase))`.
    Maximum amplitude is ±2° from upright (within the spec's about 2–3° limit and SC-007's
    0.5–3° measurable range). Because a full sine cycle lasts 600 ms, each tile achieves
    1.67 left-right cycles per second.
  - Stop: on drop/cancel/non-active (or leaving active folder-drag state) the clock's
    `envelope` animates from 1 to 0 over `SWAY_STOP_MS = 150` ms with
    `FastOutSlowInEasing`, then rotation is exactly 0 and stays still — within 0.3 s.
  - Reduced motion (`reducedMotion == true`): no clock runs; angle is always 0 (FR-013).
  - Sway is applied through a new optional `swayClock`/`swayPhase` (or `TileSway`) parameter
    on `AppIcon` and `FolderIcon`, combined with existing rotation sources:
    - while a drag sway is active it overrides the edit-mode jiggle;
    - outside a drag the existing edit-mode `rememberJiggle` remains unchanged;
    - `bounce` scaling is composed independently and still works.
  - Activation:
    - grid/dock drags: active immediately on `onDragStart` (as tile picked up);
    - folder-source drags: active once `leftFolder == true` (the icon is over the home
      screen; while inside the folder panel the existing drag-out sheet is still shown);
    - `PageGrid` and `DockRow` pass the clock only to app/folder tiles on the visible page
      (including pages shown by edge paging) and dock; `FolderGrid` inside the open
      FolderOverlay/Safe never receives it; `DragGhost` never receives it; an empty
      placeholder has no tile to sway.
  - Sway is purely visual: it only sets `graphicsLayer.rotationZ` around each tile's centre;
    no layout positions, hit bounds, `SlotLocation`s, saved layout or accessible "Move icon"
    paths change.
  - Test seam: a `SemanticsPropertyKey<Float>("TileSwayAngle")` (like 008's
    `PreviewAppKey`) exposes the current rotation angle for connected/Compose tests to
    assert amplitude, non-synchronised phases, upright/stopped state and zero rotation under
    reduced motion; the pure angle/phase functions are JVM-tested.
- **Rationale**:
  - One shared clock is lighter than 24 independent infinite transitions and keeps phases
    deterministic.
  - A 600 ms sine gives the requested 1.5–2 cycles/s; ±2° is gentle and measurable.
  - A 150 ms envelope return visibly settles within the 300 ms requirement; reduced motion
    snaps immediately.
- **Alternatives considered**:
  - Reusing the existing `rememberJiggle` (±1.1°, 160 ms half-period = 3.1 cycles/s): too
    fast and too small for the spec's 1.5–2 cycles/s / up to 2–3°; also runs independently
    per icon.
  - Rotating the whole cell/`Box` including label layout: could change label history/layout
    and is less clearly centred on the icon; existing jiggle rotates the icon layer around
    its centre, so apply sway at the same layer.

## R6. Drop, cancel and interruption lifecycle

- **Decision**:
  - **Normal drop**: `slotGestures` reports `onDragEnd` only when the primary pointer goes up
    while in `Dragging`. `HomeSurface`/`HomeScreen` call
    `viewModel.onDragEnd(dropResolver.dropTarget(liveDrag, visiblePage))`. The ViewModel
    computes the final layout from `DragSession` (`DragReorder.drop`), clears the drag and
    publishes the committed layout; success persists once via `applyUserLayout` (existing
    user-initiated save). A same-content/refused drop clears the drag and publishes the
    pre-drag layout without saving.
  - **Cancel**: `viewModel.onDragCancel()` clears the session and publishes `baseLayout`
    unchanged, with no save. It is invoked by:
    - Back during any drag: `HomeScreen`'s `BackHandler(enabled = state.drag != null)` calls
      `onDragCancel` (replacing the folder-source-only handler); `HomeSurface`'s handler
      handles edit mode/page when idle;
    - screen rotation/configuration change: `HomeViewModel.onConfigurationChanged()` cancels
      an active drag (in addition to the existing Compose configuration-change guard);
    - leaving foreground/screen off: `HomeViewModel.onHomeHidden()` (called by
      `SafeUnlockDriver` on `ON_STOP`) calls `onDragCancel()` before/alongside closing the
      Safe;
    - pointer-gesture cancellation: extend `slotGestures` with an `onDragCancel` callback
      (wired to `onDragCancel` everywhere) and make its cancellation path (pointer cancel,
      consumed/aborted gesture, or actual host teardown — not working-layout recomposition,
      because of R1's stable gesture owner) call it instead of `onDragEnd`. `onDragEnd`
      remains exclusively for a real up event.
  - **Reconciliation during a drag**: if installed apps reconcile/change while a session is
    active, cancel the drag first (discarding swaps and restoring `baseLayout`) and then run
    the existing reconciliation on the committed layout; no working-layout references can
    go stale.
  - **Safe/Reset/edit mode**: existing guards remain; Reset is already blocked while
    `drag != null`; Safe cannot start drags; entering edit mode cancels any active session
    (discarding swaps, publishing the committed layout with no save) as well as clearing
    `DragState`.
- **Rationale**:
  - The spec distinguishes successful drops (commit swaps) from cancellations (discard all
    swaps); routing every interruption to `onDragCancel` gives that exactly and avoids
    persisting a half-finished swap chain on an interrupted gesture.
  - Handling cancellation in the ViewModel keeps behavior identical across grid, dock and
    folder gestures.

## R7. Persistence and reconciliation

- **Decision**: no persisted model or snapshot version change.
  - `LayoutSnapshot` remains `CURRENT_VERSION = 3`; `HomeLayout` fields unchanged.
  - During a drag, `HomeViewModel` holds `layout` (committed) and `DragSession` separately;
    `HomeUiState.layout` is the displayed snapshot (`session.workingLayout` when dragging,
    else committed). No repository write happens for swaps.
  - On successful drop the final validated `HomeLayout` goes through the existing
    `applyUserLayout()` path: one `revision` bump, `unlockWrites()` and
    `layoutRepository.save(..., userInitiated = true)`, so restart/app-update keeps the
    result and existing Undo Reset/read-only rules continue.
  - Cancel/refusal writes nothing; the repository still holds the pre-drag snapshot.
  - `LayoutEngine.reconcile` continues to operate on committed layouts only; drags are
    canceled before reconciliation if they overlap.
- **Rationale**: the saved arrangement model already supports any drop result; swaps are
  just moves in a `HomeLayout`. Keeping v3 avoids migration risk and older 008 builds remain
  compatible.

## R8. Testing strategy

- **Pure JVM tests**:
  - `DragReorderTest`: lift from page/dock/folder/folder-tile, single-preview invariant
    (source absent in working layout), pinned-gap updates/validation, swap moves target into
    hole and tracks placeholder,
    swap chains (grid↔grid, grid↔dock, dock↔dock, across pages, 5 swaps), swap-back,
    folder-over-app dwell swap, folder drag-out swap (target goes into exact folder place,
    folder tile stays), cancel restores base, quick drops after swaps (app-on-app creates
    folder with prior swaps kept, app-on-folder adds, folder-on-app swaps target into
    current hole), dock→dock quick drops stay no-ops (except the active placeholder),
    app-on-dock-app/folder succeeds on a full dock, refused/full-dock-where-refused/
    own-folder drops restore base, folder emptied on drag-out removed on commit,
    normalisation/validation/revision/persistence delegation.
  - `DwellResolverTest`: 50% threshold boundary, greater-overlap winner, exact-tie pointer
    centre rule, folder tiles and empty slots not eligible, only visible page+dock,
    folder-source `leftFolder` gate, candidate identity changes reset timer.
  - `SwayTest`: angle formula bounds (≤2°), period/cycles, phase distinctness per slot,
    envelope stop within 150 ms, reduced motion zero.
  - `HomeViewModelDragTest`: active session lifecycle, `onDragUpdate` does not mutate
    committed layout until drop, `onDwellSwap` guards, `onDragEnd` persists once or restores
    on refusal, `onDragCancel`/onConfigurationChanged/onHomeHidden discard swaps, reconcile
    cancels active drag first, `HomeUiState.layout` working-vs-committed.
- **Compose/connected tests**:
  - `DragInteractionTest` / `DragReorderFeedbackTest`: using the real `HomeScreen`/`HomeSurface` and `HomeViewModel`:
    original icon node absent during drag, `drag_ghost` exists; dwell timer at 590 ms vs
    610 ms; reset when moving below threshold/away/changing target; swap visual state and
    placeholder; release; Back/rotation cancel; folder drag-out dwell and cancel; grid-source
    drag edge-paged two or more pages away stays active and can swap/drop while the new page
    sways and the dock keeps swaying; reduced motion; sway semantics angle/time checks and
    stop ≤300 ms.
  - `FolderDragOutTest`: extended with dwell-over-grid/dock app and cancel restoring the
    folder contents, plus existing 50-drag-out invariants with new rules.
  - Existing `verifyRoborazziDebug` goldens should remain unchanged (sway only during drag;
    idle/golden states unaffected). If a drag-state golden is added, run with reduced motion
    or explicit clock so rotation is deterministic.
