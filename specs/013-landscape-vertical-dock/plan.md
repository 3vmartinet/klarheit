# Implementation Plan: Landscape Side Dock, Icon Folder Previews, Single Drag Image and Label Protection

**Branch**: `013-landscape-vertical-dock` | **Date**: 2026-12-30 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/013-landscape-vertical-dock/spec.md`

## Summary

1. **Arrangement switch** (US1). `HomeSurface` picks landscape when its safe area is wider than tall
   ([R1](./research.md#r1-when-the-landscape-arrangement-applies)) and builds either the existing
   `IosGridMetrics` (portrait, values unchanged) or a new `LandscapeGridMetrics`, both behind a new
   `HomeGeometry` interface used for every placement and hit test
   ([R2](./research.md#r2-one-geometry-api-for-both-arrangements)).
2. **Landscape geometry** (US1). 4 rows × 4–6 columns (largest count that fits at the device's portrait
   column pitch), dock as a 4-slot column at the start edge aligned with the grid rows, vertical
   divider midway between dock and dots, dots column, then the grid area; icons never larger than the
   portrait icon; dots sized from the short side so they keep their portrait size (owner note)
   ([R3](./research.md#r3-landscape-geometry), [R10](./research.md#r10-vertical-page-dots-fr-003)).
3. **Same pages in landscape** (US1, clarification). A pure `LandscapePages` maps portrait page p /
   cell k to landscape page p / cell k (4-column windows: cells 16–19 on a continuation page when
   occupied); the saved layout, `LayoutEngine` and `SlotLocation` stay in portrait terms and every
   landscape drop is converted back ([R4](./research.md#r4-portrait--landscape-page-mapping)).
4. **Vertical paging** (US1). `VerticalPager` in landscape with its own `PagerState`, the ViewModel's
   `currentPage` staying a portrait index; vertical dock `scrollable`; vertical edge dwell
   ([R5](./research.md#r5-vertical-paging-and-page-index-ownership),
   [R6](./research.md#r6-edge-dwell-and-drag-hover-in-landscape)).
5. **Vertical divider and dots** (US1). `DockDivider(orientation = Vertical)` draws the 012 layers with
   horizontal gradients, mirrored in RTL, widened to the physical top/bottom edges; `PageDots(vertical
   = true)` lays the beads in a column ([R9](./research.md#r9-vertical-dock-divider-fr-002)).
6. **Folder previews with icons** (US2). `FolderIcon` takes the `IconLoader` and draws each tile's app
   icon at tile size in the current icon style over the existing placeholder; letters removed
   ([R8](./research.md#r8-folder-preview-miniatures-fr-009-fr-010)).
7. **One image while dragging** (US3). The drag source (page cell, dock slot, folder tile and folder
   preview tile) is drawn at alpha 0 for the whole drag but stays composed so its gesture keeps
   driving the drag; this also delivers feature 009's "original vanishes" requirement
   ([R7](./research.md#r7-one-image-while-dragging-fr-011-fr-012)).
8. **Tests and validation** (all). Pure unit tests for geometry and mapping, Compose/Robolectric pixel
   and node tests, re-recorded landscape and folder goldens, guarded connected tests including a
   10-rotation round trip, emulator release check and landscape jank
   ([R11](./research.md#r11-tests-goldens-and-validation), [quickstart](./quickstart.md)).
8a. **Label protection** (US4, owner request 2026-12-30). On image backgrounds `IconLabel` draws a
   centred, softly blurred dark halo under each name (plus the existing drop shadow), enabled through a
   `LocalLabelProtection` provided inside `HomeSurface` (pages and dock only, API ≥ 31); Black unchanged
   ([R12](./research.md#r12-label-text-protection-on-image-backgrounds-fr-014--fr-016-added-2026-12-30)).
9. **No persistence, permission or dependency change.**

## Technical Context

**Language/Version**: Kotlin 2.5.0 (JVM target 17), single Android module `:app`

**Primary Dependencies**: Jetpack Compose (BOM `2026.12.00`) — `foundation.pager.VerticalPager` and
`HorizontalPager`, `Modifier.layout`, `drawWithCache`; Material 3; existing `IconLoader`/`IconCache`.
No new dependency.

**Storage**: None changed. `HomeLayout` stays in portrait terms (20 cells per page); no DataStore key or
snapshot schema change.

**Testing**: JUnit 4.13.2, Truth 1.4.5, Robolectric 4.18.1 (SDK 36, JDK 21), Roborazzi 1.81.0, AndroidX
Compose UI Test; connected tests on the headless emulator under `scripts/device-data-guard.sh`; release
visual check and jank on the emulator; Pixel only for the final release install.

**Target Platform**: Android 10+ (`minSdk 29`, `targetSdk 36`, `compileSdk 37.1`)

**Project Type**: Mobile app (single-module home launcher, Compose only)

**Performance Goals**: landscape paging and dragging median janky-frame percentage ≤ the portrait
baseline + 1 percentage point on the release build (SC-006); folder miniatures decoded once per size and
style (cached), never per frame; hiding the drag source is a graphics-layer alpha, no recomposition per
pointer move beyond today's.

**Constraints**:
- Portrait geometry and behaviour unchanged; portrait goldens change only where a folder is visible (US2), for T042's drag-ghost golden (US3) and near labels on image backgrounds (US4), per T030's rules (FR-013).
- Saved layout never written by rotation (SC-003); landscape drops map to portrait cells (FR-006a).
- 4 ≤ columns ≤ 6; 4 rows fit at 200% font; landscape icon ≤ portrait icon; dots at portrait size.
- Divider/shadow look identical to 012, only turned vertical, reaching the physical top/bottom edges.
- The drag gesture must survive hiding its source.
- No new permission, dependency, DataStore key or widget API.

**Scale/Scope**: ~2 new main files (`HomeGeometry.kt`, `LandscapeGridMetrics.kt`) + 1 pure mapping file
(`LandscapePages.kt`); edits to `HomeSurface`, `PageGrid`/`DockRow`, `DockDivider`, `PageDots`,
`FolderIcon`, `DragGhost`, `HomeDropResolver`, `HomeScreen`, `FolderGrid`, `IconLabel`, `ChromeTuning` + new
`LabelProtection.kt`; 7 new test classes, two existing landscape test classes rewritten; landscape, folder
and image-background goldens re-recorded; new connected tests.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is still the unfilled template and defines no principles or gates.
Gate: PASS (nothing to violate).

Project rules applied instead (owner's standing instructions):

| Rule | How this plan meets it |
|------|------------------------|
| Hard timeouts, grep-able markers, watchdogs | Every run in [quickstart](./quickstart.md) is capped and logged under `build/013/`. |
| Verify with automation, never manual tapping | Geometry/mapping unit tests, pixel tests, connected rotation and paging tests, scripted emulator checks. |
| Emulator for device work; Pixel final release only | All adb work on `emulator-5554` with the guard in a scratch dir; Pixel gets only the final install. |
| No regression of 005/006/008/011/012 | Portrait keeps `IosGridMetrics` values; portrait goldens change only where a folder is visible (US2), for T042's drag-ghost golden (US3) and near labels on image backgrounds (US4), per T030's rules (golden-diff check); 012 divider constants shared. |
| No new permission, dependency or persisted state | No manifest, Gradle, DataStore or snapshot change. |

Post-design re-check: PASS. Complexity Tracking empty.

## Project Structure

### Documentation (this feature)

```text
specs/013-landscape-vertical-dock/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── landscape-home-contract.md
├── checklists/requirements.md
└── tasks.md             # /speckit-tasks (not created here)
```

### Source Code (repository root)

```text
app/src/main/kotlin/dev/klarheit/launcher/
├── layout/
│   └── LandscapePages.kt          # NEW: pure portrait ↔ landscape page/cell mapping (R4)
├── ui/components/
│   ├── HomeGeometry.kt            # NEW: sealed interface for placement + hit testing (R2)
│   ├── LandscapeGridMetrics.kt    # NEW: landscape geometry (R3, R10)
│   ├── IosGridMetrics.kt          # implements HomeGeometry; values unchanged
│   ├── LabelProtection.kt         # NEW: LocalLabelProtection (R12)
│   ├── IconLabel.kt               # centred halo when protection is on (R12)
│   └── FolderIcon.kt              # iconLoader param; icon miniatures; skip dragged app (R7, R8)
├── ui/home/
│   ├── HomeSurface.kt             # arrangement switch, Vertical/HorizontalPager, mapping, edge dwell,
│   │                              # vertical divider + dots placement, drag source pass-down
│   ├── PageGrid.kt                # PageGrid/DockRow on HomeGeometry; hide drag source; dock column
│   ├── DockDivider.kt             # orientation (Horizontal | Vertical), RTL mirror for vertical
│   ├── PageDots.kt                # vertical layout
│   ├── HomeDropResolver.kt        # HomeGeometry + LandscapePages; portrait page/cell out
│   └── DragGhost.kt               # HomeGeometry; FolderIcon iconLoader
app/src/debug/ (RotationHostActivity + debug manifest entry: test host for real rotation, debug only)
└── ui/folder/FolderGrid.kt        # dragged tile already α 0: also clear its semantics (D5)

app/src/test/kotlin/dev/klarheit/launcher/
├── layout/LandscapePagesTest.kt               # NEW
└── ui/
    ├── LandscapeGridMetricsTest.kt            # NEW
    ├── LandscapeHomeTest.kt                   # NEW: dock column, dots, grid, divider, paging
    ├── home/DragSourceHiddenTest.kt           # NEW: portrait, landscape, folder source
    ├── home/HomeDropResolverTest.kt           # NEW: portrait + landscape mapping cases
    ├── components/FolderPreviewIconTest.kt    # NEW
    ├── components/LabelProtectionTest.kt      # NEW: halo gain, 4 dp rule, API gate
    ├── HomeGridScreenshotTest.kt / ResponsiveLayoutScreenshotTest.kt  # re-record landscape + folder goldens
    ├── IconSwipePagingTest.kt                 # landscape cases rewritten (T041)
    └── DockDividerTest.kt                     # vertical divider cases (T041)

app/src/androidTest/kotlin/dev/klarheit/launcher/
└── LandscapeHomeConnectedTest.kt              # NEW: rotation round trip, vertical paging, drag to dock column
```

**Structure Decision**: single module `:app`, existing packages; the only new package-level concept is
the pure mapping in `layout/`.

## Complexity Tracking

No constitution violations; nothing to justify.

## Notes

- Feature 009 (drag reorder feedback) is still entirely open; this plan implements only its "original
  vanishes during drag" part (009 US1). 009's dwell swap and live reorder stay with 009 and should be
  re-checked against 013's `HomeGeometry` when 009 is implemented.
- The open-folder panel layout in landscape is out of scope (unchanged).
