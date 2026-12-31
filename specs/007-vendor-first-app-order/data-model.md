# Data Model: Vendor-First App Order, Reset and Undo Reset

The existing entities (`AppKey`, `ItemRef`, `HomePage`, `Dock`, `Folder`, `HomeLayout`,
`LayoutSnapshot` v2) are unchanged. This feature adds one derived value, one ordering and one
stored copy.

## AppClass (derived, not stored)

| Field | Type | Rule |
|---|---|---|
| `isVendor` | Boolean | `packageName.lowercase(Locale.ROOT)` starts with `android.`, `com.android.` or `com.google.` (FR-001) |

## AppOrder (comparator over `AppKey`)

| Rank | Key | Direction |
|---|---|---|
| 1 | `isVendor` | vendor (true) first |
| 2 | `packageName.lowercase(Locale.ROOT)` | ascending |
| 3 | `packageName` | ascending (exact tie-break) |
| 4 | `userSerial` | ascending (personal profile first) |
| 5 | `className` | ascending (total order) |

**Validation**:

- The order is total and consistent with `equals` on `AppKey`.
- It never uses `InstalledApp.label` (FR-002, SC-003).

## PreResetSnapshot (stored)

| Field | Type | Rule |
|---|---|---|
| key | DataStore `layout` / `pre_reset_snapshot` | string, `LayoutMigration.encode(layout, versionName)` |
| content | `HomeLayout` | the layout exactly as it was before the last Reset (`pages`, `dock`, `folders`; `revision` is not persisted) |
| fingerprint | DataStore `layout` / `pre_reset_layout_fingerprint` | SHA-256 (hex, UTF-8 bytes) of the exact `layout_snapshot` string written, never a re-encode (`encode` embeds a timestamp); a missing layout is a mismatch; checked inside every edit before it is refreshed; refreshed by every save from this build while the copy exists; a mismatch means another build changed the layout |

**Lifecycle**:

```text
           Reset confirmed                       Undo Reset
 (none) ─────────────────────▶ (present) ───────────────────▶ (none)  layout := reconcile(copy)
                                  │
                                  ├─ user-initiated layout change ──▶ (none)
                                  ├─ another Reset ──▶ (present, replaced by the current layout)
                                  ├─ install/uninstall (system reconcile) ──▶ (present, unchanged)
                                  ├─ undecodable / newer version on read ──▶ (none)
                                  └─ fingerprint mismatch on read (older build saved) ──▶ (none)
```

`canUndoReset` (in `HomeUiState`) is true exactly while the snapshot is present, decodes and its
fingerprint matches. `canReset` is false while the stored layout is read-only (newer version).

## Layout transitions (in `LayoutEngine`)

| Function | Input | Output rule |
|---|---|---|
| `reset(previous, installed, preferredDock, order)` | previous layout, installed keys, preferred dock | `initialise(installed.sortedWith(order), preferredDock)`: no folders, no pinned gaps, preferred dock, grid packed from page 0, cell 0 (FR-005, FR-006, FR-008) |
| `insertSorted(layout, app, order)` | layout, new app | cells before the insertion point unchanged; `[app] + later items` packed consecutively from it; pinned gaps from it cleared; empty pages removed (FR-007) |
| `reconcile(layout, installed, order)` | layout, installed keys | remove missing apps (unchanged rule), then `insertSorted` each new app in `order` (FR-007, FR-011) |

**Equality**: "equals" and "restores exactly" compare `pages`, `dock` and `folders`; `revision`
is in-memory only.

**Invariants after every transition**: `validate()` passes, meaning each app appears exactly once
across pages, the dock and folders, and the page indices are contiguous (FR-010).
