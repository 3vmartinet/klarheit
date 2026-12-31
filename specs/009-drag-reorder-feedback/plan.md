# Implementation Plan: Icon Drag Reorder Feedback

**Branch**: `009-drag-reorder-feedback` | **Date**: 2026-12-18 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/009-drag-reorder-feedback/spec.md`

## Summary

1. **One drag preview and a working layout** (US1, P1). A drag session owns the pre-drag
   layout and a **working layout** that has the lifted tile removed from its source slot
   (or the dragged app removed from its folder cell). The home screen renders the working
   layout while the drag is active, so the original place is empty and the drag preview is
   the only copy. The active drag detector stays on a stable per-slot gesture-owner node that
   is kept composed across working-layout updates, and a grid-source page's owner stays
   composed across edge-page turns of any distance (expanded pager beyond-viewport range or
   equivalent), so neither removing the lifted tile nor paging two or more pages away
   disposes the gesture or self-cancels the drag. Cancelling discards
   the working layout; dropping commits it through the existing `LayoutEngine` rules
   ([R1](./research.md#r1-single-drag-preview-and-working-layout),
   [R3](./research.md#r3-drop-commit-rules)).
2. **Hover-dwell swap** (US2, P1). A pure geometry resolver finds the visible grid or dock
   app icon overlapped by at least 50% of its area; a 600 ms continuous-overlap timer applies
   a swap. The overlapped app moves into the drag's current **hole** (initially the source
   slot). Its former slot becomes the single visible empty space (placeholder) and the next
   target. This works grid↔grid, grid↔dock, across pages, for folder tiles over app icons,
   and for apps dragged out of an open folder; app-over-folder and folder-over-folder never
   swap. Hovering the occupied source slot after a swap swaps back
   ([R2](./research.md#r2-working-layout-and-swap-algebra),
   [R4](./research.md#r4-overlap-detection-and-dwell-timer)).
3. **Swap persistence and cancellation**. Completed swaps stay when the drag is dropped
   elsewhere (for example quick drop on another app creates a folder there while earlier
   swaps stay). Back, rotation, `ON_STOP`/screen off, gesture cancellation, entering edit mode
   and refused drops discard the active session/swaps and restore the pre-drag layout. Only a
   successful drop saves, once, through the existing v3 layout store; no schema change is
   needed
   ([R6](./research.md#r6-drop-cancel-and-interruption-lifecycle),
   [R7](./research.md#r7-persistence-and-reconciliation)).
4. **Sway while dragging** (US3, P2). While a drag is active (after leaving an open folder for
   folder-source drags), every visible home-grid and dock app/folder tile sways around its
   centre: ±2° sinusoidal rotation, 600 ms period (≈1.67 cycles/s), deterministic per-slot
   phase offsets, driven by one shared clock read only in `graphicsLayer`. The drag preview,
   empty space, and open-folder tiles stay still. Sway ends upright within 150 ms (≤0.3 s) on
   drop/cancel, and is disabled under reduced motion
   ([R5](./research.md#r5-sway-animation)).

## Technical Context

**Language/Version**: Kotlin 2.5.0 (JVM 17 target; tests need JDK 21 for Robolectric SDK 36)

**Primary Dependencies**:

- Jetpack Compose (BOM `2026.12.00`), Material 3, Compose animation core and pointer input.
- `kotlinx.coroutines` (`delay`, `LaunchedEffect`, `Animatable`/infinite transition for the
  shared sway clock).
- Existing `HomeDropResolver`, `IosGridMetrics`, `LayoutEngine`, `HomeViewModel`.
- No new library.

**Storage**:

- DataStore `layout_snapshot` stays at **v3** (unchanged, no migration).
- A drag's working layout, swaps, hole and placeholder are runtime-only; nothing is written
  until the drag is dropped successfully. The final layout is validated and saved once
  (user-initiated, ending the Undo Reset window as an existing move does).

**Testing**:

- JUnit 4.13.2, Truth 1.4.5, Robolectric 4.18.1, Roborazzi, AndroidX Compose UI Test,
  `kotlinx-coroutines-test`.
- New pure JVM tests for lift/swap/commit/cancel, overlap/tie-break, and sway math; Compose
  Robolectric/connected tests for preview uniqueness, dwell timing and reset, cancellation,
  folder drag-out swaps, reduced motion, and test-tagged sway angles.
- Emulator checks on `emulator-5554` (AVD `Medium_Phone_API_37.0`) with screen recordings for
  the visual sway and duplicate-preview criteria.

**Target Platform**: Android (`minSdk 29`, `targetSdk 36`, `compileSdk 37.1`).

- Device checks run on the emulator.
- The Pixel 10 gets only the final release install.

**Project Type**: single-module Android app (`:app`); existing `benchmark` module untouched.

**Performance Goals**:

- Sustained 60 fps while dragging on the home screen (up to 24 visible grid/dock tiles
  swaying plus the drag preview), with rotation applied in `graphicsLayer` without layout
  remeasure or per-frame recomposition of the grids.
- Dwell swap applies at 600 ms from continuous 50% overlap (within one frame); overlap
  resolution scans at most the visible page's 20 cells plus 4 dock slots.
- Sway stops and tiles are upright within 0.3 s of drop or cancel.

**Constraints**:

- Sway is purely visual: cell geometry, hit-testing, drop targets and saved layouts do not
  change.
- No home-screen widget support is added (`:app:checkNoWidgetSupport` must keep passing).
- Existing behaviour from features 001–008 remains in force: tap launch, paging, menus,
  edge paging, folder drag-out, Move icon dialog, Safe, Reset/Undo, reconciliation.
- Reduced motion uses the existing `rememberReducedMotion()` / `MotionSettings` rule; no new
  setting.

**Scale/Scope**: about 150 installed apps, up to 5 × 4 grid cells per page plus 4 dock slots;
about 24 visible swaying tiles during a drag; one drag session at a time; one Safe.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is still the unfilled template, so it sets no gates. The
owner's standing rules and the product constraints act as gates instead:

| Gate | How this plan meets it |
|------|------------------------|
| Tests have hard timeouts, progress markers and a watchdog | JVM runs are capped at 9 min and connected runs at 20 min; new tests log `DREORDER step=`, `DWELL step=` and `SWAY step=` markers. |
| Verify with automation, not manual taps | JVM tests cover pure drag/swap/dwell/sway logic; connected Compose tests drive real gestures, timing, cancellation and reduced motion on the emulator; recordings only confirm the visual criteria. |
| Device testing on the emulator | All connected and adb checks target `emulator-5554`. |
| Pixel is the owner's daily launcher | The Pixel is only touched for the final release install. |
| No widget capability | No widget/AppWidget/Glance APIs or terms are introduced; the dragged "widget" is only the existing Compose `DragGhost` preview; `:app:checkNoWidgetSupport` is run. |

Post-design re-check: pass. Nothing needs justifying.

## Project Structure

### Documentation (this feature)

```text
specs/009-drag-reorder-feedback/
├── plan.md              # This file
├── research.md          # Phase 0 output
├── data-model.md        # Phase 1 output
├── quickstart.md        # Phase 1 output
├── contracts/
│   └── home-009-contract.md
├── checklists/requirements.md
└── tasks.md             # Phase 2 output (/speckit-tasks - not created by /speckit-plan)
```

### Source Code (repository root)

```text
app/src/main/kotlin/dev/klarheit/launcher/
├── layout/
│   ├── DragReorder.kt          # new: pure DragSession + start/swap/drop/cancel helpers
│   ├── LayoutEngine.kt         # existing rules reused/normalised on commit (no schema change)
│   └── HomeLayout.kt           # unchanged model; working layouts are temporary and unvalidated
├── ui/home/
│   ├── DragState.kt            # + placeholder / working-state metadata for UI and tests
│   ├── DwellResolver.kt        # new: 50% overlap, greater-overlap/tie-break, eligible targets
│   ├── HomeActions.kt          # + onDwellSwap(DwellTarget)
│   ├── HomeSurface.kt          # dwell timer, sway clock, working layout, source page kept composed across edge paging, Back only when idle
│   ├── HomeScreen.kt           # unified Back drag cancel; folder drag-out working layout/ghost; no folder sway
│   ├── PageGrid.kt             # stable per-slot gesture owners; sway clock/phase for grid and dock tiles
│   ├── HomeViewModel.kt        # active DragSession, onDwellSwap, commit/cancel, edit-mode/ON_STOP/config hooks
│   └── HomeUiState.kt          # layout is the displayed (working while dragging) layout
├── ui/folder/
│   ├── FolderOverlay.kt        # folder drag-out uses working folder; onDragCancel threaded; no sway inside folder
│   └── FolderGrid.kt           # onDragCancel threaded; stable gesture-owner cell; working cells, no duplicate
├── ui/components/
│   ├── Gestures.kt             # distinguish finger-up drop from gesture cancellation
│   ├── TileSway.kt             # new: shared sway clock, phase, 150 ms stop, test semantics
│   ├── AppIcon.kt              # stable gesture-owner support; optional sway; edit jiggle kept outside drags
│   └── FolderIcon.kt           # stable gesture-owner support; optional sway; edit jiggle kept outside drags
├── MainActivity.kt             # unchanged; ON_STOP already reaches onHomeHidden
└── ...

app/src/test/kotlin/dev/klarheit/launcher/
├── layout/DragReorderTest.kt   # lift/swap chains/drop/cancel/refusals/folder drag-out
├── ui/home/DwellResolverTest.kt
├── ui/home/HomeViewModelDragTest.kt
└── ui/components/SwayTest.kt

app/src/androidTest/kotlin/dev/klarheit/launcher/
├── DragReorderFeedbackTest.kt  # gestures, 600 ms dwell, swaps, cancel, reduced motion, sway tags
├── DragInteractionTest.kt      # extended for edit-mode/sway interplay
└── FolderDragOutTest.kt        # extended for folder drag-out dwell swaps/cancel
```

**Structure Decision**: the existing single `:app` module. The drag/swap engine and dwell/sway
math live in pure Kotlin files without Android types so the JVM test suite can cover every
state transition and edge case; Compose files only provide geometry, pointers, the shared
sway clock, and rendering.

## Complexity Tracking

No violations.
