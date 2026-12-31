# Data Model: Home Grid Polish, Zoom Launch and Folder Drag-Out

**Feature**: [spec.md](./spec.md) | **Research**: [research.md](./research.md)

## Persisted

### HomePage (changed)

| Field | Type | Rule |
|---|---|---|
| `index` | Int ≥ 0 | unchanged |
| `cells` | Map<Int, ItemRef> | keys in `0 until PAGE_CELLS`, where **`PAGE_CELLS = 20`** (`ROWS = 5`, `COLUMNS = 4`) |
| `pinnedGaps` | Set<Int> | same range as `cells` |

A cell index is `row × 4 + column`. Index meaning is unchanged for rows 0–3 (FR-018).

### LayoutSnapshot (changed)

| Field | Change |
|---|---|
| `version` | `CURRENT_VERSION` 1 → **2** |

Migrations:

- v1 → v2: identity. The layout is decoded as is, then re-saved as v2.
- v2 read by a v1 build: `NewerVersion`, so the layout is kept read-only (research R6).

### Folder (rule change)

| Rule | Before | After |
|---|---|---|
| Removing an app (drag-out, Remove from Folder, uninstall) leaves 1 app | Folder replaced by that app | **Folder kept** |
| Leaves 0 apps | Folder removed | Folder removed (FR-005) |

## Runtime (not persisted to the layout store)

### LaunchOrigin (new, sealed)

| Variant | Fields |
|---|---|
| `Page` | `pageIndex`, `cell` |
| `Dock` | `slot` |
| `InFolder` | `folderId`, `folderPage`, `folderCell` |

### LaunchRecord (new)

| Field | Type | Notes |
|---|---|---|
| `app` | AppKey | launched app |
| `origin` | LaunchOrigin | where the icon was |
| `iconBoundsInWindow` | Rect (px) | tile bounds at tap time, the shrink target |
| `iconColor` | ARGB Int | average colour of the tapped tile's icon bitmap, sampled in the UI at tap time and passed to `onAppTap` (the ViewModel has no icon cache); the return card fill. If the bitmap is not loaded yet (null), the ViewModel stores `placeholderColor(app.packageName)`, the same colour the placeholder tile shows |
| `launchedAtElapsedMs` | Long | stale after 30 min |
| `windowSizePx` | IntSize | launcher root-view size at tap time (`LaunchSource.view`); `onLauncherVisible` passes the current decor-view size, and a difference → Fade |
| `boundsStale` | Boolean | false at creation; set by `onConfigurationChanged()` |

Lifecycle:

1. Created by `HomeViewModel.onAppTap` on `LaunchResult.Success`.
2. Consumed exactly once when the launcher window regains focus: it resolves to `Shrink(bounds)`
   or `Fade` (research R2 validity rule), and is cleared afterwards.
3. A configuration change downgrades it by setting `boundsStale`, so `decideReturn` resolves it to `Fade`.
   `MainActivity` handles rotation, font scale and similar itself (`configChanges` in the
   manifest), so it forwards `onConfigurationChanged` to the ViewModel.

### ReturnAnimation (new, UI state)

`None` → `Shrink(targetBounds, color, app)` | `Fade(color, app)` → `None` after 300 or 200 ms
(instant with reduced motion or animator scale 0).

### DragState (changed)

| Field | Change |
|---|---|
| `source` | may now be `SlotLocation.InsideFolder(folderId, folderPage, cell)` for live drags (`folderPage` is new) |
| `leftFolder` | **new** Boolean: true once the pointer exits the inflated folder panel bounds. This hides the overlay (research R4) |

### HomeUiState (changed)

| Field | Change |
|---|---|
| `openFolderId` | also saved in `SavedStateHandle["open_folder"]`, survives launches (FR-011c) |
| `openFolderPage` | new Int, the folder page shown. Saved in `SavedStateHandle["open_folder_page"]`; used by the return rule |
| `returnAnimation` | new `ReturnAnimation` |

### IconPressState (new, per icon, UI only)

`Raised` ⇄ `Pressed`. Drives shadow offset, blur and alpha, rim alpha and gloss alpha
(contract IC1–IC6).

## Engine operations (pure, `LayoutEngine`)

| Operation | From → To | Result |
|---|---|---|
| `moveOutOfFolder` (fixed) | InsideFolder → empty Page cell | App placed. The folder is kept if ≥ 1 app remains |
| `moveFromFolderToDock` (new) | InsideFolder → empty DockSlot | App docked |
| `createFolder` (extended) | InsideFolder → Page or DockSlot holding an app | A new folder with both apps replaces the target app |
| `moveBetweenFolders` (new) | InsideFolder → Page or Dock cell holding another folder | Appended to the target folder |
| `removeFromFolder` (new) | InsideFolder → first free cell (scanning pages in order; new page if none) | FR-006 |
| any refused move | — | layout unchanged, so the app stays in its folder (FR-004) |
