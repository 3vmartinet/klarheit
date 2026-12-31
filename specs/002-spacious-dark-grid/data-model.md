# Data Model: Spacious Black Home Grid

**Feature**: `002-spacious-dark-grid` | **Date**: 2026-12-10

The runtime and persisted models keep the existing 001 aggregate structure,
updated to **4 × 4 (16 cells per page)** and enriched with category-ordered
initial dock selection. Per the Session 2026-12-10 clarification, the app has
not been released yet, so no legacy 4 × 6 → 4 × 4 snapshot migration is
performed.

---

## 1. Runtime model

### 1.1 `GridShape` (constants in `CellIndex.kt`)

| Constant | Old value | New value | Consumers |
|---|---|---|---|
| `COLUMNS` | 4 | **4** | engine, metrics, move dialog, hit testing |
| `ROWS` | 6 | **4** | engine, metrics, move dialog, hit testing |
| `PAGE_CELLS` | 24 | **16** | page capacity, validation, packing |
| `DOCK_SLOTS` | 4 | **4** (unchanged) | dock, engine, dock resolver |
| `FOLDER_COLUMNS` / `FOLDER_ROWS` | 3 × 3 | **3 × 3** (unchanged) | folder overlay |

`PAGE_CELLS = COLUMNS × ROWS` is the single source of truth; error messages and
bounds interpolate `PAGE_CELLS` rather than repeating `16` or `23`.

### 1.2 `HomePage`

| Field | Type | Rules |
|---|---|---|
| `index` | `Int` | ≥ 0; pages are contiguous from 0 |
| `cells` | `Map<Int, ItemRef>` | every key in `0 until PAGE_CELLS` (`0..15`); sparse; absent key = empty cell |
| `pinnedGaps` | `Set<Int>` | every index in `0 until PAGE_CELLS` (`0..15`); disjoint from `cells` |

`lastOccupied = cells.keys.maxOrNull()`. Pages are ordered left to right; a page
holds at most 16 grid items. Empty pages are removed by transitions except that
at least one page always exists.

### 1.3 `ItemRef`

Unchanged: `App(AppKey)` or `Folder(folderId)`. A folder occupies exactly one
grid cell. `AppKey = (packageName, className, userSerial)`.

### 1.4 `Dock` & `DockCategory`

`Dock` remains four `ItemRef?` slots ordered left to right, shared by all pages
and excluded from `PAGE_CELLS`.

On initial setup (`LayoutEngine.initialise` when no persisted layout exists),
the four dock slots map in order to `DockCategory`:

| Slot | Category | Resolution priority |
|---|---|---|
| `0` | Telephone | 1) user's system default dialer app → 2) installed dialer app → 3) next unused installed app |
| `1` | SMS | 1) user's system default SMS app → 2) installed messaging app → 3) next unused installed app |
| `2` | Web browser | 1) user's system default browser app → 2) installed browser app → 3) next unused installed app |
| `3` | Music player | 1) user's system default music app → 2) installed music/audio app → 3) next unused installed app |

Duplicate apps across dock slots are disallowed (invariant I1): if a resolved
package is already placed in an earlier dock slot, that candidate is skipped.

### 1.5 `Folder`

Unchanged: `id`, `name` (1–40 chars), and a non-empty list of 3 × 3 pages of
`AppKey`. On the home grid, a folder's name follows the two-line, centred, white
label rules; inside `FolderOverlay`, app items keep their existing theme colours
and one-line labels.

### 1.6 `HomeLayout`

`pages`, `dock`, `folders`, `revision`. Validation invariants:

| # | Invariant |
|---|---|
| I1 | An app appears in at most one place (page cell, dock, or folder) |
| I2 | Every folder is referenced exactly once and every reference resolves |
| I3 | A pinned gap never holds an item |
| I4 | At least one page; indices contiguous from 0 |
| I5 | Every cell/gap index is within `0 until PAGE_CELLS` (`0..15`) |
| I6 | A folder page holds at most 9 apps and indices are within `0..8` |
| I7 | Reconciliation (every runtime key is installed) is owned by the engine |

### 1.7 Derived values

| Quantity | Rule |
|---|---|
| `pageCount` | `max(1, layout.pages.size)` |
| Pages needed for a fresh `initialise` of `n` installed apps (4 dock apps excluded) | `max(1, ceil((n − 4) / 16))` for `n > 4`, else 1 |
| Cell hit order | row-major `0..15`: `row = index / 4`, `column = index % 4` |
| RTL mirror | `column → 3 − column` (derived from `COLUMNS`) |
| Move-dialog positions | 4 rows × 4 columns per page, driven by `ROWS`/`COLUMNS` |

Examples:
- `20` installed apps = `4` dock + `16` grid = **1 page** (`16` grid apps).
- `21` installed apps = `4` dock + `17` grid = **2 pages** (`16 + 1`).
- `30` installed apps = `4` dock + `26` grid = **2 pages** (`16 + 10`).
- `100` installed apps = `4` dock + `96` grid = **6 pages** (`6 × 16`).

---

## 2. Persisted model (schema v1, 16-cell pages)

`LayoutSnapshot` keeps `CURRENT_VERSION = 1` (unreleased app, no v1 → v2
migration). `HomePage` validation enforces cell keys `"0".."15"` and
`pinnedGaps` in `0..15`; any out-of-range cell index (`>= 16`) causes decode to
return `LayoutDecodeResult.Corrupt` and re-initialise safely.

```text
LayoutSnapshot
├── version: Int = 1                     # <= CURRENT_VERSION (1); > 1 returns NewerVersion
├── pages: List<PageRecord>          # ≥ 1, contiguous indices
│   ├── index: Int
│   ├── cells: Map<String, SlotRecord>   # keys "0".."15"
│   └── pinnedGaps: List<Int>            # 0..15
├── dock: List<SlotRecord?>          # exactly 4
├── folders: List<FolderRecord>      # 3 × 3 pages, keys "0".."8"
└── meta: MetaRecord
    ├── savedAtEpochMillis: Long
    └── appVersion: String
```

---

## 3. State transitions (`LayoutEngine`)

| Transition | Rule with 16-cell pages |
|---|---|
| `initialise(installed, preferredDock)` | place valid distinct `preferredDock[0..3]` into dock slots, fill remaining null dock slots from next unused `installed`, then chunk remaining grid apps by 16 into pages |
| `appendNewApp` | first free cell after `lastOccupied` on the last page (`0..15`), skipping pinned gaps; else a new page at cell 0 |
| `removeApp` | vacated cell closes upward, stopping at the next pinned gap or page end; trailing empty pages removed (keeping at least page 0) |
| `moveWithinPage` / `swap` | indices in `0..15`; moving to an empty cell pins the source |
| `moveAcrossPages` | source becomes a pinned gap; target cell receives the item |
| `moveToDock` / `moveFromDock` | unchanged; dock always 4 slots |
| `createFolder` / `moveIntoFolder` / `moveOutOfFolder` | unchanged; a folder is one grid cell |
| `reconcile` | remove missing apps, append new ones; idempotent |

---

## 4. Visual entities (not persisted)

| Entity | Attributes derived from `IosGridMetrics` |
|---|---|
| Grid cell | top-left `(cellLeft, cellTop)`, width = `columnPitch` (`84.9 pt` at ref), height = `rowPitch` (`159.5 pt` at ref) |
| Icon | `iconEdge` (`60.3 pt` at ref), squircle mask, horizontally centred in cell, top-aligned |
| Icon label | up to 2 centred lines, `#FFFFFF`, `14.0 pt` at ref, `4 dp` gap, reserved 2-line height (`2 × lineHeight × fontScale`), ellipsis on line 2; `sp = px / density`; `includeFontPadding = false` |
| Row clearance | `rowPitch − iconEdge − labelGap − 2 × lineHeight × fontScale` ≥ `4 × density` (`62.2 pt` at reference, `fontScale = 1`) |
| Page dots | diameter `0.018 W`, active `#FFFFFF` / inactive `#FFFFFF` at 35%, spacing compacts down to `2 × density` to stay inside `W` |
| Home surface | pure black `#000000`, edge to edge, forced light system-bar icons |
