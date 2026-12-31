# Research: Vendor-First App Order, Reset and Undo Reset

All Technical Context items were known from the code (`LayoutEngine.kt`, `HomeViewModel.kt`,
`LayoutRepository.kt`, `EmptyAreaMenu.kt`, `InstalledAppsRepository.kt`). No open questions
were left. The decisions below settle the design choices.

## R1. Vendor classification

**Decision**: `AppOrder.isVendor(pkg)` is true when `pkg.lowercase()` starts with `android.`,
`com.android.` or `com.google.`. GMS (`com.google.android.gms*`) is covered by `com.google.`.

**Rationale**:

- The owner chose Android, Google and GMS package names (spec Clarifications).
- A prefix list that includes the dot is deterministic, works offline and needs no permission.
- It rejects look-alikes such as `com.googlefan.app` or `com.androidx.demo`.

**Alternatives considered**:

- `ApplicationInfo.FLAG_SYSTEM`: rejected by the owner (Q1). It would also need an Android type
  inside the engine.
- Signature checks against the platform certificate: heavy, and not what was asked.

## R2. Sort key and profiles

**Decision**: The comparator orders by, in turn:

- `isVendor` (vendor first);
- `packageName.lowercase(Locale.ROOT)`;
- `packageName`;
- `userSerial` (ascending);
- `className`, as the final tie-breaker.

**Rationale**:

- `Locale.ROOT` keeps the order the same in every phone language (SC-003). Package names are
  ASCII, so this is exact.
- On Android the personal profile's user serial is the lowest (0 on the Pixel). Work and private
  profiles get higher serials, so ascending serial puts personal first without an Android call.
- `className` makes the order total when one package has two launcher activities.

**Alternatives considered**:

- Passing the current user serial in: more plumbing for the same result on every supported
  device. It can be added if a device ever breaks the assumption.
- `Collator`: locale-dependent, which the spec forbids.

## R3. Reset is a fresh initialise

**Decision**:

- `LayoutEngine.reset(previous, installed, preferredDock, order)` returns
  `initialise(installed.sortedWith(order), preferredDock)` with
  `revision = previous.revision + 1`.
- The view model calls `dockAppResolver.resolvePreferredDock` exactly as on first start, with the
  installed keys sorted by `AppOrder` (amended 2026-12-11: the resolver takes the first matching
  candidate, so the repository's label order would make the dock depend on labels).

**Rationale**:

- FR-005 says Reset equals a fresh home screen. Reusing `initialise` makes the two identical by
  construction.
- Folders, pinned gaps and dock choices disappear because `initialise` creates none.
- The empty-dock-slot fallback in `initialise` takes the first apps of the sorted list. That is
  the same as on a fresh install.

**Alternatives considered**: a separate re-pack that keeps the page structure. Rejected because
the owner chose a full reset of folders and dock.

## R4. Undo Reset storage and lifetime

**Decision**:

- `LayoutRepository` gains a second key, `pre_reset_snapshot`, encoded with
  `LayoutMigration.encode`, and `val hasPreReset: Flow<Boolean>`.
- **Reset** writes the pre-reset copy first, then the new layout, in one `dataStore.edit`, so
  they cannot get out of step.
- **Undo** decodes the copy, runs `LayoutEngine.reconcile` against the installed apps, saves the
  result as the layout and removes the key, again in one edit.
- **Clearing the copy**:
  - `persist(userInitiated = true)` removes the key in the same edit, so any person-made change
    ends the undo window (FR-011).
  - `persist(userInitiated = false)` (reconcile after installs or removals) keeps it.
- If the copy can't be decoded, or is a newer version, the key is dropped and Undo Reset is not
  offered.
- **Amended 2026-12-11 (analysis)**:
  - Undo reads the copy with `readPreReset()` and writes the restored layout and removes the
    copy in one edit with `undoTo()`.
  - A third key, `pre_reset_layout_fingerprint`, holds the SHA-256 of the layout string written
    by this build. Every save by this build keeps it current while a copy exists. An older build
    saves the layout without it, so on the next start the mismatch drops the copy (FR-011:
    the window ends at the next change).
  - While the stored layout is a newer version (`writesLocked`, read-only), Reset is hidden and
    `resetTo` is a no-op, so the newer home screen is never overwritten or captured as a
    placeholder.
  - Reading never writes to a read-only (newer-version) store: `hasPreReset` emits false and
    removes nothing there, and read errors emit false without cleanup.
  - `HomeLayout.revision` is not persisted, so "restores exactly" and "equals" compare
    `pages`, `dock` and `folders`.

**Rationale**:

- It survives restarts (FR-011) with no new store and no snapshot version change.
- The single-edit writes keep "layout" and "undo copy" consistent if the process dies.

**Alternatives considered**:

- In-memory copy: lost on restart, which FR-011 forbids.
- A separate DataStore file: more lifecycle code for no gain.

## R5. Sorted insertion and re-packing

**Decision**: `LayoutEngine.insertSorted(layout, app, order)`:

1. Flatten the grid in reading order into a list of `(page, cell, item)` and skip empty cells.
2. Find the first entry that is an `ItemRef.App` whose key sorts after `app`; call it `target`.
   Folders are passed over when comparing, but they still move. With no target, the insertion
   point is right after the last grid item.
3. Keep every cell before the insertion point unchanged, including empty cells and pinned gaps.
4. From the insertion cell on, place `[app] + all later items` (apps and folders, in their
   existing order) into consecutive cells, page by page. Pinned gaps from the insertion cell on
   are cleared. Pages are added as needed.
5. Remove empty pages, re-index, `validate()`, `bump()`.

`reconcile` removes missing apps as today. It then inserts the new apps one by one, in `order`
order, so several new apps end up sorted among themselves.

**Rationale**:

- This matches the owner's answer (Q3 = C: close every empty cell after the insertion point).
- Skipping folders when comparing keeps the rule well defined, because a folder has no package
  name.
- It is O(n) per app.

**Consequences, accepted by the owner's choice**:

- On an existing, unsorted home screen, a new install re-packs everything after its insertion
  point. Nothing before it moves.
- At startup, `reconcile` treats any app missing from the saved layout as a new install. That
  matches today's behaviour, now with sorted placement.

**Alternatives considered**:

- Shift up to the next empty cell (Q3 option A).
- Shift everything by one (Q3 option B).

The owner rejected both.

## R6. Confirmation and menu UX

**Decision**:

- `EmptyAreaMenu` adds **Reset** (tag `menu_reset`) and, when `canUndoReset`, **Undo Reset**
  (tag `menu_undo_reset`), each with a matching `contentDescription`.
- Reset opens a Material 3 `AlertDialog`:
  - Title: "Reset Home Screen?"
  - Text: "All folders are deleted, the dock returns to its default apps, and apps are sorted
    with Google and Android apps first."
  - Buttons: "Reset" and "Cancel" (tags `reset_confirm` and `reset_cancel`).
- Undo Reset runs straight away, with no dialog, because it is itself the undo.
- The menu is only reachable outside a drag or an open folder (FR edge case). **Amended
  2026-12-11**: the existing check only tests edit mode, so `openEmptyAreaMenu` also requires
  `drag == null && openFolderId == null`, and `onReset` returns early during a drag.
- The confirmation state is `EmptyAreaMenuState.confirmReset`; `HomeSurface` renders the dialog,
  as it does `BackgroundPicker`, because `EmptyAreaMenu` draws nothing without an anchor.

**Rationale**: It reuses the existing menu and the platform dialog, so it brings TalkBack and
font scaling with no new code.

## R7. Fresh layout path

**Decision**: In `HomeViewModel.reconcileIfPossible`, the missing-document branch calls
`LayoutEngine.reset`, the same path as Reset, so a fresh home screen and a reset are identical
(US3). `InstalledAppsRepository` keeps its label order for other consumers. The engine always
sorts its own input.

**Rationale**: The order is then independent of the label sort in the repository (SC-003).
