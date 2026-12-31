# Phase 1 Data Model: iOS-Style App Grid Launcher

**Feature**: `001-ios-style-launcher` | **Date**: 2026-12-09
**Input**: [spec.md](./spec.md) Key Entities, [research.md](./research.md) R3/R7/R8

Two distinct models exist and must not be conflated:

1. **Runtime model** — immutable domain objects produced by the layout engine and
   rendered by Compose. Never persisted directly.
2. **Persisted model** — the versioned JSON layout snapshot written to DataStore
   ([contracts/layout-snapshot.schema.json](./contracts/layout-snapshot.schema.json)).
   It stores *decisions* (positions, gaps, folders), never derived data.

Constants: `COLUMNS = 4`, `ROWS = 6`, `PAGE_CELLS = 24`, `DOCK_SLOTS = 4`,
`FOLDER_COLUMNS = 3`, `FOLDER_ROWS = 3`, `FOLDER_CELLS = 9`.

---

## 1. Value types

### AppKey (identity, not an entity)

Uniquely identifies one launchable activity in one profile. This is the join key
between the installed-app world and the layout world.

| Field | Type | Rules |
|---|---|---|
| `packageName` | `String` | non-blank; from `ComponentName.getPackageName()` |
| `className` | `String` | non-blank; the `LauncherActivityInfo` component class |
| `userSerial` | `Long` | profile identity; `UserHandle` is not serialisable and is resolved from this at runtime |

Derived helpers: `stableId` = `"$packageName/$className#$userSerial"`.

Invariant: `AppKey` alone never proves the app is installed — existence must be
checked against the current installed-app set on every reconciliation.

### ItemRef

A slot can hold either an app or a folder.

```
ItemRef = App(AppKey) | Folder(folderId: String)
```

`folderId` is a UUID string assigned at creation and stable for the folder's life.

### CellIndex

`0..23`, row-major: `index = row * 4 + column`. Rendering and hit-testing both use
this single ordering, so fill order (FR-003) is `0,1,2,…` and there is no second
"visual order" to drift.

---

## 2. Runtime entities

> **Name aliases**: the spec's "App Entry" is split into `AppKey` (identity) and
> `InstalledApp` (system-resolved label, icon, profile flags); the spec's "Layout
> Snapshot" is `LayoutSnapshot` in the persisted model. No other synonyms are used.

### InstalledApp

| Field | Type | Source / rule |
|---|---|---|
| `key` | `AppKey` | `LauncherActivityInfo` |
| `label` | `String` | `getLabel()`; empty → package name |
| `badgedIcon` | loadable | `getBadgedIcon(density)`, loaded lazily via `IconLoader` |
| `isWorkProfile` | `Boolean` | profile `UserManager.isManagedProfile` (FR-018) |
| `isSuspended` | `Boolean` | `PackageManager.isPackageSuspended` / callback state |
| `lastUpdateTime` | `Long` | icon cache invalidation key |
| `isEnabled` | `Boolean` | disabled apps stay visible but tap shows a message (edge case) |

Lifecycle: emitted by `InstalledAppsRepository` as `Flow<Set<InstalledApp>>`,
refreshed by `LauncherApps.Callback` and on process start.

### HomePage

| Field | Type | Rules |
|---|---|---|
| `index` | `Int` | `0..n-1`, contiguous, always at least one page |
| `cells` | `Map<CellIndex, ItemRef>` | sparse; absent key = empty cell |
| `pinnedGaps` | `Set<CellIndex>` | empty cells the user deliberately created (FR-009) |

Derived (not stored): `occupiedIndices = cells.keys`, `isEmpty`, `lastOccupied`.

### Dock

| Field | Type | Rules |
|---|---|---|
| `slots` | `List<ItemRef?>` | exactly `4` entries; `null` = empty slot (FR-007) |

The dock is shared by all pages and has no labels; it is not a `HomePage`.

### Folder

| Field | Type | Rules |
|---|---|---|
| `id` | `String` | UUID, stable |
| `name` | `String` | generated from containing apps; user-editable; never blank (fallback "Folder") |
| `pages` | `List<Map<Int, AppKey>>` | each page ≤ 9 entries, row-major; at least one page |
| `previewApps` | `List<AppKey>` | first ≤ 9 in folder order, derived |

Lifecycle: created when an app is dropped on an app (FR-010); when a removal
leaves exactly one member, the folder is dissolved on that removal and the
surviving app takes the folder's home-screen cell; the folder is dissolved
immediately if it ever reaches zero members. A folder created from two apps is
never dissolved by creation itself.

### HomeLayout (aggregate root of the runtime model)

```
HomeLayout(
  pages: List<HomePage>,      // ≥ 1, contiguous indices
  dock: Dock,
  folders: Map<String, Folder>,
  revision: Long              // monotonically increasing, for effects
)
```

**Global invariants** (asserted in unit tests and in `debug` builds):

| ID | Invariant | Requirement |
|---|---|---|
| I1 | Every `AppKey` appears in at most one place across all pages, the dock and all folders | SC-003 |
| I2 | Every `Folder` referenced by an `ItemRef` exists in `folders`; every folder is referenced exactly once | — |
| I3 | `dock.slots.size == 4` | FR-007 |
| I4 | Page indices are contiguous from 0; `pages` is never empty | FR-006 |
| I5 | `pinnedGaps` never intersects `cells.keys` | FR-009 |
| I6 | All `CellIndex` values are in `0..23`; folder cell indices in `0..8` per folder page | FR-002 |
| I7 | Every `AppKey` in the layout refers to an installed app after reconciliation | SC-003 |

### HomeUiState (what Compose renders)

| Field | Type | Notes |
|---|---|---|
| `layout` | `HomeLayout` | @Immutable snapshot |
| `apps` | `Map<AppKey, InstalledApp>` | labels, icons, flags |
| `currentPage` | `Int` | persisted in `SavedStateHandle` |
| `openFolderId` | `String?` | overlay; `null` = closed |
| `editMode` | `Boolean` | after "Edit Home Screen" |
| `drag` | `DragState?` | UI-only, never persisted |
| `pageCount` | `Int` | derived `max(1, pages.size)` |
| `isDefaultLauncher` | `Boolean` | drives the role prompt |

---

## 3. Persisted model

Serialised as a single JSON document (schema in `contracts/`). Field names are
stable; the document carries `version`.

```
LayoutSnapshot
├── version: Int                     // currently 1
├── pages: List<PageRecord>
│   ├── index: Int
│   ├── cells: Map<String, SlotRecord>   // key = cell index as string
│   └── pinnedGaps: List<Int>
├── dock: List<SlotRecord?>          // exactly 4, null = empty
├── folders: List<FolderRecord>
│   ├── id: String
│   ├── name: String
│   └── pages: List<Map<String, AppKeyRecord>>
└── meta: { savedAtEpochMillis: Long, appVersion: String }
```

`SlotRecord = { "type": "app", "app": AppKeyRecord } | { "type": "folder", "folderId": String }`

**Deliberate omissions**: labels (resolved from the system), icons (never
persisted — they belong to the app), page order beyond `index`, and any derived
value. Persisting decisions only means an app label change or icon update needs
no migration.

**Migration rules**

| Situation | Behaviour |
|---|---|
| Missing document | Build a default layout: pages packed in install order, dock filled with first 4 apps, one page minimum |
| `version < 1` | `UnknownFieldException`-free defaults; upgrade chain runs, result re-written |
| `version > supported` | Keep the raw document untouched, render a freshly built default layout, emit one diagnostic log; do not overwrite on the next write until the user moves something (prevents data loss on downgrade) |
| Corrupt JSON | Log once with a stable tag, fall back to default layout; retain corrupt payload under a `layout_backup_corrupt` key for diagnostics |
| Unknown keys | Ignored (`ignoreUnknownKeys = true`) for forward compatibility |

---

## 4. State transitions

All mutations go through pure functions in `LayoutEngine`; each returns a new
`HomeLayout` and is applied in one DataStore write.

| Transition | Trigger | Rule |
|---|---|---|
| `initialise(installed)` | no snapshot / first run | Pack apps in `LauncherApps` order into pages of 24; first 4 into dock; ensure ≥ 1 page |
| `appendNewApp(layout, app)` | install callback | Place in the first free cell strictly after `lastOccupied` on the **last page**; if the cell is a `pinnedGap`, it stays empty and the next index is used; create a page if the last page is full (FR-013) |
| `removeApp(layout, app)` | uninstall / package removed | Remove from pages, dock and folders; then compact subsequent icons upward **up to the next `pinnedGap`**; drop empty pages; dissolve a folder left with exactly one member and place the survivor in the folder's cell (immediate dissolution at zero members); delete page if it becomes empty and is not the only page (FR-011) |
| `moveWithinPage(layout, from, to)` | drop on empty cell | Move item; `to` leaves a gap only if `from` is now empty — `from` becomes a `pinnedGap` only when the **destination was already empty before the move** (FR-009: user-made gap persists) |
| `swap(layout, from, to)` | drop on occupied cell | Items exchange cells; no gap created (iOS behaviour) |
| `moveAcrossPages(layout, from, to)` | drop on another page | Same as above across page boundaries; empty source page is deleted |
| `moveToDock / moveFromDock` | drop in/out of dock | Swaps with an occupied dock slot, or uses an empty one; a full dock rejects a 5th icon with a snackbar (edge case, FR-007) |
| `createFolder(layout, appOnApp)` | drop app on app | New folder at the target cell; both apps move into folder cells 0 and 1; folder gets a name from its members; source cell becomes a gap only if the source was elsewhere and is now empty |
| `moveIntoFolder / moveOutOfFolder` | drop in/out of folder overlay | Folder page packed; empty closing; folder dissolved at 0 members |
| `renameFolder` | long-press folder → rename | Non-blank, ≤ 40 chars, trimmed; fallback "Folder" |

Ordering guarantees: every transition is total (defined for any valid layout) and
idempotent for the same input, so replaying a sequence on a snapshot always
produces the same layout (needed for SC-004).

---

## 5. Derived UI projections

| Projection | Input | Rule |
|---|---|---|
| `PageSlots(page)` | page + apps | `List<Slot?>` of 24 entries in `CellIndex` order; each slot resolves label/icon/flags from `apps`; folder slots use `previewApps` (≤ 9, 3 × 3) |
| `DockSlots` | dock + apps | 4 entries, no labels |
| `PageIndicator` | `pageCount`, `currentPage` | dots; hide when `pageCount == 1` |
| `FolderGrid(folder)` | folder + apps | 9 cells per folder page + folder dots |
| `FolderNameSuggestion` | member labels | Most common shared word, else first app label, else "Folder" |

Missing app handling: a layout `AppKey` with no matching `InstalledApp` renders a
neutral placeholder for at most one reconciliation cycle; reconciliation removes
it, so placeholders never persist across a restart.

---

## 6. Validation rules mapped to requirements

| Requirement | Enforced by |
|---|---|
| FR-002 fixed 4 × 6 + dock 4 | `PAGE_CELLS`, `ROWS`, `COLUMNS`, `DOCK_SLOTS` constants; I3/I6 |
| FR-003 left→right, top→bottom, top-left anchored | `CellIndex` row-major ordering; `PageSlots` projection; renderer has no other ordering |
| FR-006 pages + indicator | I4; `pageCount` |
| FR-007 dock fixed, ≤ 4, no labels | I3; `DockSlots` has no label field |
| FR-009 gaps persist | `pinnedGaps`; I5; `moveWithinPage` rule |
| FR-010 folders | I2; `createFolder`; 3 × 3 projection |
| FR-011 uninstall compaction | `removeApp` rule |
| FR-012 persistence | versioned snapshot + migrations; round-trip tests |
| FR-013 install placement | `appendNewApp` rule |
| FR-018 work profile marker | `InstalledApp.isWorkProfile` rendered as badge |
