# Data Model: Icon Drag Reorder Feedback

Only changes and new runtime structures are listed; persisted `HomeLayout` /
`LayoutSnapshot` (v3) and everything from features 001–008 otherwise stay as they are.

## Persisted

No schema change.

| Model | Rule |
|-------|------|
| `HomeLayout` (`layout/HomeLayout.kt`) | Unchanged: `pages`, `dock`, `folders`, `revision`, `safe`; I1/I2/I4/I8 validation unchanged. |
| `LayoutSnapshot` (`layout/LayoutSnapshot.kt`) | `CURRENT_VERSION = 3`, unchanged encoding/migrations. |
| `pre_reset_snapshot` | Unchanged. |

A drag's working layout is never persisted. On a successful drop the final layout is
normalised, validated, revision-bumped once and saved user-initiated through the existing
`LayoutRepository`.

## Runtime drag model (`layout/DragReorder.kt`)

### DragSession (new, pure)

| Field | Type | Rule |
|-------|------|------|
| `item` | `ItemRef` | The lifted tile: `App(key)` or `Folder(folderId)`. |
| `source` | `SlotLocation` | Initial location: `Page(pageIndex, cell)`, `DockSlot(index)` or `InsideFolder(folderId, folderPage, cell)`. |
| `baseLayout` | `HomeLayout` | Committed layout captured at drag start; restored on cancel/refusal. |
| `workingLayout` | `HomeLayout` | Displayed arrangement: `lift(baseLayout, item, source)` plus completed swaps. Temporary; not validated until commit. |
| `hole` | `SlotLocation` | Current empty landing slot. Initially `source`; replaced by each swap target. |
| `placeholder` | `SlotLocation?` | Visible empty space created by swaps. `null` before the first swap; equals `hole` after every swap. |
| `swaps` | `Int` | Number of completed dwell swaps in this drag (0 at start). |

**Lift rules** (`DragReorder.lift`):

| Source | Working layout at drag start |
|--------|------------------------------|
| `Page` app | Remove `ItemRef.App` from that cell; cell empty; pages not dropped/reindexed. |
| `DockSlot` app | Set that dock slot to `null`. |
| `Page`/`DockSlot` folder tile | Remove `ItemRef.Folder` reference from the slot; keep the `Folder` in `folders` as cargo. |
| `InsideFolder` app | Remove the app's entry from its exact cell in the folder page; keep other folder cells, the folder reference/tile, and the folder in `folders` (even if it temporarily has 0 apps). |

Invariants of a working layout during a drag:

- **D1** Every app/folder from `baseLayout` appears once in the working layout, except the
  lifted item (for a lifted folder, its apps remain inside the cargo `Folder` object).
- **D2** The source slot/icon shows no copy of the lifted item.
- **D3** `placeholder == null` before any swap; after `swaps > 0`, `placeholder == hole` and
  that slot is empty in `workingLayout`.
- **D4** A lifted folder may be unreferenced in `workingLayout` (cargo); validation is
  deferred to commit.
- **D5** Page indices in `workingLayout` match `baseLayout` for the duration of the drag.

**Pinned-gap rule**: a working layout never puts an item or folder in a pinned gap
(`HomePage.pinnedGaps`; `HomePage.init` forbids a cell in both `cells` and `pinnedGaps`).
Writing an item or folder into a page cell clears that cell's pin. Commit updates pins
exactly as the equivalent existing `LayoutEngine` transition does: landing in a page cell
(including a new folder or filled placeholder) clears its pin; a vacated page source cell is
pinned when moving to another page cell or creating/entering a folder
(`moveWithinPage`, `moveAcrossPages`, `createFolder`, `moveIntoFolder`); a page cell vacated
into an empty dock slot by `moveToDock` is not pinned; `moveFromDock`/`moveOutOfFolder` clear
the destination page pin; occupied-cell swaps clear both cells' pins. A page cell vacated by
a dwell-swap target is pinned when the hole is a page cell or folder cell (like moving
into an empty page cell or into a folder) and is not pinned when the hole is a dock slot
(like `moveToDock`); it is unpinned if the dropped tile or a later swap fills it.
`validate()` must succeed with no cell in both sets.

### DwellTarget and DwellResolver (`ui/home/DwellResolver.kt`)

| Type/Field | Rule |
|------------|------|
| `DwellTarget(location: SlotLocation, app: AppKey)` | Candidate target identity. `location` is a `Page` cell on the visible page or a `DockSlot`. `app` is the occupant. |
| `DWELL_MS = 600L` | Continuous overlap time before a swap. |
| `MIN_OVERLAP = 0.50f` | Minimum overlap fraction of the target app icon area. |

Resolver inputs: pointer (root coords), `gridOrigin`, visible page, working layout,
`IosGridMetrics`, `rtl`, `item`, folder-drag `leftFolder`.
Eligibility/selection:

- Target must be an occupied `ItemRef.App` on the visible page or dock; folders and empty
  slots are skipped.
- Folder-source drags return `null` while `leftFolder == false`.
- Preview footprint is a square of side `metrics.iconEdge` centred on the pointer.
- Overlap = intersection area with the target icon square / `iconEdge²`; qualifies at
  ≥ 0.50.
- Winner: greatest overlap; exact tie → target whose icon rect contains the pointer
  (preview centre); final deterministic fallback → grid before dock, lower index.
- Moving away, dropping below 0.50, changing target app/slot, or paging the target off
  screen changes/clears the candidate → dwell timer restarts.

### DragState (`ui/home/DragState.kt`, changed)

| Field | Type | Rule |
|-------|------|------|
| `item`, `source`, `pointer`, `grabOffset`, `hoveredPage`, `hoveredCell`, `hoveredDockSlot`, `isOverDock`, `leftFolder` | unchanged | Existing gesture/UI fields. |
| `placeholder` | `SlotLocation?` | **new**, default `null`. Mirrors `DragSession.placeholder` for UI/tests. |

`DragSession` itself stays private in `HomeViewModel`; `HomeUiState.layout` is the displayed
layout: `session.workingLayout` while a drag is active, otherwise the committed layout.

### HomeUiState (`ui/home/HomeUiState.kt`, changed semantics)

| Field | Rule |
|-------|------|
| `layout` | **Displayed** snapshot. During a drag it is the working layout; otherwise the committed layout. Persisted layout in the ViewModel is unchanged until successful drop. |
| `drag` | `DragState?`, now carries `placeholder`. |

## Engine transitions (`DragReorder`)

| Operation | Input | Result |
|-----------|-------|--------|
| `start` / `lift` | `baseLayout`, `item`, `source` | `DragSession` with `workingLayout` lifted, `hole = source`, `placeholder = null`, `swaps = 0`. |
| `swap` | `session`, `target: SlotLocation` with `ItemRef.App` | Remove target app from `target`; put it in `session.hole` (or into the exact folder cell when `hole` is `InsideFolder`); `hole = target`, `placeholder = target`, `swaps + 1`. Returns null/no-op if preconditions fail. |
| `drop` | `session`, `target: SlotLocation?`, folder name (derived from the dragged app and the working-layout target app via `LayoutEngine.folderNameFrom`), `folderIdProvider` | Final normalised `HomeLayout` applying existing drop rules to `workingLayout` + lifted item (see below), or refusal. |
| `cancel` | `session` | `session.baseLayout` unchanged. |

### Drop outcomes

| Dragged item | Target in working layout | Commit result |
|--------------|--------------------------|---------------|
| App or Folder | Empty `Page` cell, empty `DockSlot` from a `Page` cell or folder, or the active placeholder (any source) | Place lifted item there; remove emptied source folder (folder drag-out); previous swaps stay; placeholder gone if filled, otherwise ordinary empty cell. |
| App | Occupied `App` (before that target's dwell) | New folder at target place (page cell or dock slot, including on a full dock) with page `{0: targetApp, 1: draggedApp}` (existing order; folder name from the dragged app and the working-layout target app via `LayoutEngine.folderNameFrom`, never committed-layout occupants); earlier swaps stay; previous placeholder stays empty; source folder removed if emptied. |
| App | `Folder` (not own source folder) | Append dragged app to target folder (including a docked folder on a full dock); earlier swaps stay; placeholder stays empty. Own source folder → refusal. |
| Folder | Occupied `App` or `Folder` | Where existing folder-over-X rules swap (page-grid cells and page↔dock, subject to the existing full-dock refusal on page→dock), move target item into current `hole`; place lifted folder at target; folder contents unchanged. With no prior swap this reproduces existing swap positions. |
| Any | `null`, own source folder, existing-rule refusal (for example a page item or page folder tile move onto a full dock where no folder outcome applies), or rule that changes nothing | Refusal: discard session and restore `baseLayout`; no save (existing "dock is full" snackbar preserved when applicable). |

Dock→dock rules are unchanged: `DockSlot`→`DockSlot` folder quick drops off the active
placeholder and quick app drops on an empty `DockSlot` that is not the active placeholder
are existing no-ops/refusals (restore `baseLayout`). Dropping on the active placeholder
always places the lifted item there, including a dock-slot placeholder after a dock→dock
dwell swap. App on docked
app/folder still follows the folder rows even when the dock is full; only drops the
existing rules refuse (such as `moveToDock` on a full dock) are refused. After swaps, a
quick drop of the lifted app onto an app/folder acts on the working-layout target without
removing the displaced app now at the pre-drag source.

Commit normalisation: remove emptied source folder + reference; pack folder pages; apply the
pinned-gap updates above; drop empty pages and reindex; `validate()`; bump `revision` once;
`applyUserLayout` persists once.

## Sway model (`ui/components/TileSway.kt`, runtime only)

| Item | Rule |
|------|------|
| `SWAY_PERIOD_MS` | `600` (≈1.67 full left-right cycles per second). |
| `SWAY_AMPLITUDE_DEG` | `2.0` (±2° from upright; max magnitude within 0.5–3°). |
| `SWAY_STOP_MS` | `150` (envelope to 0, ≤0.3 s). |
| `SwayClock` | One shared clock per home surface with snapshot `progress` (0..1) and `envelope` (0..1); read only inside `graphicsLayer`/semantics lambdas. |
| Phase | Deterministic per slot: grid `(pageIndex * 20 + cell) * 0.173 mod 1`; dock `(slot * 0.137 + 0.41) mod 1`. |
| Angle | `envelope * 2 * sin(2π * (progress + phase))` degrees. |
| Active | `drag != null && !reducedMotion && (source !is InsideFolder || leftFolder)`. |
| Scope | Visible `PageGrid` cells and `DockRow` slots only; not drag preview, not placeholder, not `FolderGrid`/Safe overlay. |
| Reduced motion | No clock; angle always 0. |
| Stop | Drop/cancel/non-active animates envelope 1→0 over 150 ms, then 0. |
| Independence | Purely `graphicsLayer.rotationZ`; cells, hit testing, drop resolver, saved layout unchanged. |

## UI state transitions: drag lifecycle

```text
Idle
 └─ pointer hold+drag on tile ──▶ Dragging (DragSession created; preview; sway on for grid/dock)
Dragging
 ├─ dwell candidate continuous ≥600 ms (eligible app target) ──▶ swap applied to working layout
 ├─ pointer up ──▶ Drop: commit final layout (persist once) ──▶ Idle
 ├─ Back / rotation / ON_STOP / gesture cancel / enter edit mode ──▶ Cancel: discard session/swaps, restore base (no save) ──▶ Idle
 ├─ refused/null drop ──▶ discard swaps, restore base (snackbar if target is a full dock) ──▶ Idle
 └─ installed-app reconcile ──▶ cancel drag first, then reconcile committed layout
Folder-source extra:
 Dragging (leftFolder=false, no drop target/dwell/sway)
 └─ pointer leaves folder panel ──▶ leftFolder=true (folder overlay hidden, sway on, dwell eligible)
```

## Existing rules that remain unchanged

- `LayoutEngine.move`, `createFolder`, `moveIntoFolder`, `moveOutOfFolder`,
  `moveFromFolderToDock`, `moveBetweenFolders`, `removeApp`, `reconcile`, `reset`,
  `putToSafe`, `removeFromSafe`, `validate` rules and persistence.
- Tap launch, paging, edge paging (450 ms), long-press menus, folder open/close,
  Move icon dialog, Safe unlock/panel, Reset/Undo Reset.
- Folder app order (added order; pack on removal), folder 2×2 / 3×3 preview, folder kept
  while ≥1 app and removed at 0.
