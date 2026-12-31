# Implementation Plan: Vendor-First App Order, Reset and Undo Reset

**Branch**: `007-vendor-first-app-order` | **Date**: 2026-12-11 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/007-vendor-first-app-order/spec.md`

## Summary

1. **Sort order** (all stories). A new pure `AppOrder` comparator in `layout/`:
   - vendor apps (`android.`, `com.android.`, `com.google.`) come first;
   - then package name, ignoring case, then the exact package name;
   - then the profile, personal first (lower user serial first).

   It is the single source of truth for the fresh layout, Reset and insertion
   ([R1](./research.md#r1-vendor-classification), [R2](./research.md#r2-sort-key-and-profiles)).
2. **Reset** (P1). The empty-area menu gets **Reset**, which asks for confirmation in an
   `AlertDialog`.
   - `LayoutEngine.reset` is the existing `initialise`, fed with apps sorted by `AppOrder` and
     with the preferred dock.
   - All folders, pinned gaps and dock choices are dropped
     ([R3](./research.md#r3-reset-is-a-fresh-initialise)).
3. **Undo Reset** (P1). Before a Reset, the current layout is saved in the same `layout`
   DataStore under a second key, `pre_reset_snapshot`, in the existing snapshot format.
   - The menu offers **Undo Reset** while that key exists and its fingerprint matches the stored
     layout.
   - Any user-initiated layout change clears the key; system reconciles do not.
   - Undo decodes the saved layout, reconciles it with the installed apps and applies it
   ([R4](./research.md#r4-undo-reset-storage-and-lifetime)).
4. **Sorted insertion** (P2). `LayoutEngine.insertSorted` replaces `appendNewApp` in `reconcile`:
   - It finds the first grid app (in reading order) whose key sorts after the new app.
   - From that cell on, it re-packs the new app and every later grid item into consecutive cells.
     This closes every empty cell after it and clears pinned gaps from that point on.
   - Several new apps are inserted one by one, in sort order
     ([R5](./research.md#r5-sorted-insertion-and-re-packing)).
5. **Fresh layout** (P3). `reconcileIfPossible` calls the same sorted `initialise` path.

## Technical Context

**Language/Version**: Kotlin 2.5.0 (JVM 17 target; tests need JDK 21 for Robolectric SDK 36)

**Primary Dependencies**:

- Jetpack Compose (BOM `2026.12.00`), Material 3 (`DropdownMenu`, `AlertDialog`).
- AndroidX DataStore Preferences 1.3.0, Kotlinx Coroutines 1.11.0.
- No new dependency.

**Storage**:

- DataStore `layout`. `layout_snapshot` is unchanged (v2, no version bump).
- New key `pre_reset_snapshot`, in the same encoding, present only while an undo is possible.

**Testing**:

- JUnit 4.13.2, Truth 1.4.5, Robolectric 4.18.1 (Compose rule), AndroidX Compose UI Test
  (`androidTest`).
- On the Pixel: adb checks, with the data guard.

**Target Platform**: Android (`minSdk 29`, `targetSdk 36`, `compileSdk 37.1`). Reference device:
Pixel 10, Android 17.

**Project Type**: Mobile app (`:app` launcher module plus `:benchmark`)

**Performance Goals**:

- Reset with 150 apps: from confirmation to the sorted grid in under 1 s (SC-005). Sorting and
  packing are O(n log n) on the main thread, well under 1 ms; the DataStore writes are
  asynchronous.
- Insertion stays O(n) per new app.

**Constraints**:

- The 006 grid (5 × 4, 20 cells per page), dock rules and folder model are unchanged.
- No layout-snapshot version bump, so a downgrade keeps working. A stale undo copy after a
  downgrade is detected by the layout fingerprint (research.md R4).
- TalkBack labels "Reset" and "Undo Reset".
- The device is the daily launcher: use the data guard and never `pm clear`. Leave a fresh
  release build installed at the end.

**Scale/Scope**:

- About 6 source files touched, 1 new (`layout/AppOrder.kt`).
- 1 new dialog composable in `EmptyAreaMenu.kt`.
- About 4 JVM test files (1 changed: `ReconciliationTest`) and 1 connected test.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- `.specify/memory/constitution.md` is an unfilled template, so it defines no project gates.
- Repository invariants checked:
  - `LayoutEngine` stays pure (no Android types): `AppOrder` is a plain comparator over `AppKey`.
  - `HomeLayout.validate()` (each app once) holds after reset, insert and undo (FR-010).
  - The persisted snapshot format and version are unchanged.
  - No widget support: untouched.

**Result**: PASS before research. **Re-check after Phase 1**: PASS, because the design adds no
storage version, dependency or Android type to the engine.

## Project Structure

### Documentation (this feature)

```text
specs/007-vendor-first-app-order/
├── plan.md              # This file
├── research.md          # Phase 0
├── data-model.md        # Phase 1
├── quickstart.md        # Phase 1
├── contracts/
│   └── reset-order-contract.md
└── tasks.md             # /speckit-tasks (not created here)
```

### Source Code (repository root)

```text
app/src/main/kotlin/dev/klarheit/launcher/
├── layout/
│   ├── AppOrder.kt              # NEW: isVendor(), comparator (FR-001, FR-002)
│   └── LayoutEngine.kt          # initialise(sorted), reset(), insertSorted(); reconcile uses insertSorted
├── data/
│   └── LayoutRepository.kt      # pre_reset_snapshot + fingerprint: resetTo / readPreReset / undoTo / hasPreReset; save() clears or refreshes
└── ui/home/
    ├── EmptyAreaMenu.kt         # Reset + Undo Reset entries, ResetConfirmDialog
    ├── HomeActions.kt           # onReset, onUndoReset
    ├── HomeScreen.kt            # HomeActions wiring: onReset, onUndoReset
    ├── HomeSurface.kt           # menu gating (drag/folder), confirm dialog via EmptyAreaMenuState.confirmReset
    ├── HomeUiState.kt           # canUndoReset, canReset, resetStartedAtNanos (SC-005 frame timing)
    └── HomeViewModel.kt         # onReset(), onUndoReset(), canReset/canUndoReset, sorted fresh layout

app/src/test/kotlin/dev/klarheit/launcher/
├── layout/AppOrderTest.kt               # NEW
├── layout/LayoutEngineResetTest.kt      # NEW
├── layout/LayoutEngineInsertSortedTest.kt  # NEW
├── layout/ReconciliationTest.kt         # CHANGED: append → sorted insert expectations
├── data/LayoutRepositoryPreResetTest.kt # NEW (Robolectric: Log calls)
└── ui/home/HomeViewModelResetTest.kt    # NEW (Robolectric)

app/src/androidTest/kotlin/dev/klarheit/launcher/
└── ResetFlowTest.kt                     # NEW: menu → confirm → sorted grid → Undo Reset
```

**Structure Decision**: This is the existing single `:app` module. The ordering logic lives in
`layout/`, next to `LayoutEngine`, so it stays pure and covered by JVM tests. The UI changes are
limited to the existing empty-area menu.

## Complexity Tracking

No constitution violations to justify.
