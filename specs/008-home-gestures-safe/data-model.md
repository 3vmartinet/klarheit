# Data Model: Home Gestures, Safe and Ordering Fixes

Only changes are listed; everything else is as in features 006/007.

## HomeLayout (runtime, `layout/HomeLayout.kt`)

| Field | Type | Rule |
|-------|------|------|
| `pages`, `dock`, `folders`, `revision` | unchanged | — |
| `safe` | `List<AppKey>` | **new**. Order = the order the apps were put to the Safe, oldest first. No duplicates. Default empty. |

`validate()` adds:

- **I8**: every app appears at most once across the grid cells, dock slots, folder apps and
  `safe`. This extends I1.
- `safe` is never referenced from a page or the dock. It is a plain list with no `ItemRef`, so
  this holds by construction.

`HomeLayout` is a data class, so `revision` takes part in `==`. Tests compare content
(`pages`, `dock`, `folders`, `safe`), as the 007 tests' `content()` helper does. Undo validity
uses the stored fingerprint (007), not equality.

## LayoutSnapshot (persisted, `layout/LayoutSnapshot.kt`)

| Field | Type | Rule |
|-------|------|------|
| `version` | `Int` | `CURRENT_VERSION = 3`. |
| `safe` | `List<AppKeyRecord>` | **new**, default `[]`. |

Migration (`LayoutMigration.decode`):

- v1, v2: decode, `safe = []`, `migrated = true`. They are saved back as v3 on the next save.
- v3: as is.
- above v3: `NewerVersion`, read-only (unchanged 006/007 rule).

`pre_reset_snapshot` (007) uses the same encoding, so it carries `safe`.

## Folder (`layout/HomeLayout.kt`, unchanged structure)

- `apps` order is the order the apps were added (research R8). It must stay that way:
  - **F-A1**: `moveIntoFolder` appends.
  - **F-A2**: `createFolder` stores the target app, then the dropped app.
  - **F-A3**: removals pack the remaining apps without reordering them.
  - **F-A4**: drops inside a folder do not reorder.
- `previewApps = apps.take(9)`.
- **Preview grid**: `size <= 4` → 2 × 2 (slots 0..3), otherwise 3 × 3 (slots 0..8), filled
  row-major in `apps` order.

## InstalledApp (`model/InstalledApp.kt`)

| Field | Type | Rule |
|-------|------|------|
| `canUninstall` | `Boolean` | **new**. `false` when `ApplicationInfo.FLAG_SYSTEM` is set (this includes updated system apps); default `true` for fakes. |

## AppOrder (`layout/AppOrder.kt`)

`fun comparator(labelOf: (AppKey) -> String?, locale: Locale): Comparator<AppKey>` compares on
these ranks, in order:

1. `isVendor` (vendor first). Unchanged from 007.
2. For vendor apps: `packageName.lowercase(Locale.ROOT)`, then `packageName`.
3. For non-vendor apps: `Collator(locale, SECONDARY)` on `labelOf(key) ?: packageName`, then
   `packageName.lowercase(Locale.ROOT)`, then `packageName`.
4. `userSerial` ascending.
5. `className`.

`AppOrder.byPackage` is the 007 comparator, kept for engine defaults and tests.

## DockCategory (`platform/DockAppResolver.kt`)

`TELEPHONE, SMS, WEB_BROWSER, CAMERA` (slot order). `MUSIC_PLAYER` is removed.

## UI state (`ui/home/HomeUiState.kt`)

| Field | Type | Rule |
|-------|------|------|
| `safeOpen` | `Boolean` | **new**. True only between a granted unlock (or `NoLock`) and the next close trigger (FR-014a). |
| `safeUnlocking` | `Boolean` | **new**. True while the prompt is showing, so a second triple tap is ignored. |
| `returnAnimation` | `ReturnAnimation` | `None` or `Bounce(origin: LaunchOrigin, app: AppKey)`. `Shrink` and `Fade` are removed. |

`LaunchOrigin` gets `InSafe`, which always gives `None` on return.

## State transitions: the Safe

```text
Closed ──triple tap──▶ Unlocking ──onSafeAuthResult(Granted / NoLock)──▶ Open
   ▲                      │ onSafeAuthResult(Denied) (cancel, failure, screen off, app switch,
   │◀─────────────────────┘                          activity destroyed)
Open ──app launched / closed / ON_STOP / Reset──▶ Closed
```

- The unlock is requested only from Closed, when nothing else is open and not in edit mode
  (FR-003).
- `ON_STOP` does not leave Unlocking (research.md R2).
- `onSafeAuthResult` outside Unlocking is ignored.

## Layout transitions (`layout/LayoutEngine.kt`)

| Function | Result |
|----------|--------|
| `putToSafe(layout, app)` | `removeApp(layout, app)` with the same cell, dock and folder rules as an uninstall, then `safe + app`. One revision bump. No-op if the app is absent or already in the Safe. |
| `removeFromSafe(layout, app, order)` | `safe - app`, then `insertSorted(…, app, order)`. No-op if the app is not in the Safe. |
| `removeApp` | also removes the app from `safe`. |
| `reset` / `initialise` | the result has `safe = []`. All installed apps, Safe apps included, are laid out. |
| `reconcile` | Safe apps count as placed (they are in `allApps`). Uninstalled Safe apps are removed. |
