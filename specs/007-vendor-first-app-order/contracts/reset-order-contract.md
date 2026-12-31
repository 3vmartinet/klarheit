# Contract: App Order, Reset, Undo Reset and Sorted Insertion

This contract covers the person-facing behaviour and the engine API that the tests check.
"Reading order" means page by page, then cell 0 to 19 within a page (row by row, 4 per row).
This contract counts pages and cells from 0; the spec counts from 1 (spec cell 9 = cell 8 here).

## Order (O)

| ID | Rule | Spec |
|---|---|---|
| O1 | `isVendor` is true when the package, in lowercase, starts with `android.`, `com.android.` or `com.google.` | FR-001 |
| O2 | Order is: vendor first, then `packageName` ignoring case, then exact `packageName`, then `userSerial` ascending, then `className` | FR-002 |
| O3 | Labels and the phone locale never affect the order, nor the dock chosen by Reset or a fresh layout | FR-002, SC-003 |

Examples that must hold:

- `com.google.android.calendar` < `com.google.android.GoogleCamera` < `com.brave.browser` <
  `com.tpcstld.twozerogame`.
- `com.googlefan.app` is not a vendor app.
- `android.autoinstalls.config.google.nexus` is a vendor app.

## Menu (M)

| ID | Rule | Spec |
|---|---|---|
| M1 | A long-press on an empty area shows Edit Home Screen, Background, **Reset** (`menu_reset`, announced as "Reset") | FR-003 |
| M2 | **Undo Reset** (`menu_undo_reset`, announced as "Undo Reset") is shown only while `canUndoReset` | FR-011 |
| M3 | Reset opens a confirmation dialog titled "Reset Home Screen?" with the buttons `reset_confirm` ("Reset") and `reset_cancel` ("Cancel") | FR-004 |
| M4 | Cancel or dismiss changes nothing (the layout revision is unchanged) | FR-004 |
| M5 | While the stored layout is read-only (newer version), Reset is not shown and `onReset` changes nothing | Edge cases |
| M6 | The menu does not open, and Reset does nothing, during a drag or with a folder open | Edge cases |
| M7 | `canUndoReset` is `hasPreReset && canReset`; `canReset` follows every stored-layout load (`Ready`: not read-only; `Missing`: true); Reset and Undo Reset do nothing before the layout and apps have loaded | FR-011 |

## Reset (R)

| ID | Rule | Spec |
|---|---|---|
| R1 | After confirmation: 0 folders, 0 pinned gaps; the dock equals `resolvePreferredDock(installed)` with the fresh-install fallback | FR-005, SC-002 |
| R2 | Grid = all installed apps not in the dock, sorted by O2, packed from page 0, cell 0, with no gaps; `ceil(n/20)` pages | FR-005, FR-006, SC-001 |
| R3 | The result equals the fresh layout for the same installed apps (US3) | FR-008 |
| R4 | The pre-reset layout is saved before the new layout, in the same storage write | FR-011 |
| R5 | With 150 apps, the time from confirmation to the sorted grid on screen is under 1 s: measured on the device from `onReset()` to the first frame of the reset layout (`RESET elapsedMs=`), with the engine part (≤ 200 ms for 150 apps) checked on the JVM | SC-005 |

## Undo Reset (U)

| ID | Rule | Spec |
|---|---|---|
| U1 | Undo restores the pre-reset pages, cells, pinned gaps, folders (ids, names, contents) and dock exactly, when no app changed in between | FR-011, SC-007 |
| U2 | Apps uninstalled in between are dropped; apps installed in between are inserted by I1–I4 | FR-011 |
| U3 | It is still offered after the launcher restarts or the phone reboots | FR-011 |
| U4 | Any user-initiated layout change (move, folder change, removal from a folder, rename, Reset, Undo Reset itself) ends it; uninstalls, even from the launcher's icon menu, do not | FR-011 |
| U5 | System reconciles (install or uninstall) do not end it | FR-011 |
| U6 | If another (older) build saved the layout after the Reset, the copy is dropped and Undo Reset is not offered | FR-011 |

## Sorted insertion (I)

| ID | Rule | Spec |
|---|---|---|
| I1 | The insertion point is the cell of the first grid **app**, in reading order, that sorts after the new app; with none, the cell right after the last grid item | FR-007 |
| I2 | Cells before the insertion point are unchanged (including empty cells and pinned gaps) | FR-007, SC-004 |
| I3 | The new app plus every later grid item (apps and folders, in existing order) fill consecutive cells from the insertion point; empty cells and pinned gaps after it are gone; a page is added only on overflow; empty pages are removed | FR-007, SC-004 |
| I4 | Several apps added in one reconcile are inserted one by one in O2 order | FR-007 |
| I5 | A new app never goes into the dock or into a folder | Edge cases |

## Invariant (V)

| ID | Rule | Spec |
|---|---|---|
| V1 | After any R, U or I transition, and after a restart, every installed app appears exactly once across pages, dock and folders | FR-010, SC-006 |
| V2 | "Equals" and "restores exactly" compare `pages`, `dock` and `folders`; `revision` is in-memory only and ignored | FR-011 |
