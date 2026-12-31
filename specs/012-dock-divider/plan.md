# Implementation Plan: Transparent Dock with Glass Divider

**Branch**: `012-dock-divider` | **Date**: 2026-12-30 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/012-dock-divider/spec.md`

## Summary

1. **Remove the glass shelf** (US1, US4). Delete `DockShelf`'s trapezoid surface, inset back
   highlight, front lip, dark bottom line and mirrored icon reflections, together with its bitmap/icon
   loading (`rememberDockIcon`, `Reflection`) and the navigation-bar `bottomExtensionPx` workaround
   ([R1](./research.md#r1-what-is-removed)). The dock background becomes fully transparent, so the home
   background shows unchanged down to the bottom edge.
2. **Full-width glass divider** (US2). A new `DockDivider` Canvas, placed behind `DockRow` at the
   divider row, draws a 1.5 dp white glass highlight (α 0.65 → 0.28) with a 1 dp black seam (α 0.32)
   directly beneath it, from the window's physical left edge to its right edge, extending under any side
   navigation bar or display cutout past the safe content area (clarification 2026-12-30). It is symmetric in RTL, uses fixed translucent
   colors on every background and theme, has no pointer input, and carries test tag `dock_divider`
   ([R3](./research.md#r3-visual-recipe-glass-border-and-inner-shadow)).
3. **Negative elevation** (US3). Under the seam, one vertical gradient (black α 0.30 → 0.10 at 45% →
   0) fades the inner shadow to transparent at `dockInsetBottomY = dockIconTop + 0.5 × iconEdge` (the
   vertical middle of the dock icons). It sits behind the icons, so the top of the dock appears pushed
   downwards while icons and labels stay crisp. Nothing is drawn above `dockDividerY`
   ([R3](./research.md#r3-visual-recipe-glass-border-and-inner-shadow)).
4. **Metrics** (US2, US3). `IosGridMetrics` replaces the five shelf metrics with two absolute values:
   `dockDividerY = dockIconTop − 0.5 × dotsGap` (midway between `dotsBottom` and `dockIconTop`) and
   `dockInsetBottomY = dockIconTop + 0.5 × iconEdge`. Existing `dockIconTop`, `dotsBottom`, `iconEdge`
   and all hit-test functions are untouched ([R2](./research.md#r2-geometry-divider-and-shadow-positions)).
5. **HomeSurface wiring** (US1–US4). Replace the `DockShelf` call with `DockDivider`, offsetting its
   Canvas to `metrics.dockDividerY`, sizing it to `dockInsetBottomY − dockDividerY` and widening it by
   the horizontal safe-area insets (absolute placement at x = −leftInset) so it reaches the physical
   window edges; delete
   `shelfHeightPx`, `onSizeChanged` and the `bottomExtensionPx` computation. `DockRow` and its z-order
   are unchanged ([R4](./research.md#r4-composable-wiring-and-z-order)).
6. **Tests and contracts** (US1–US4). Replace the shelf geometry test with divider geometry tests, add
   pixel tests for transparency, full-width divider, monotonic inner shadow and absence of reflections,
   update the `dock_shelf` tag assertions to `dock_divider`, rewrite the navigation-bar shelf-extension
   test as a no-bottom-edge check, and re-record only the affected goldens. The 012 contract supersedes
   005 S1–S7, 008 D1–D2, 006 G7's shelf clause and 011's dock-reflection mention
   ([R6](./research.md#r6-tests-goldens-and-validation)).
7. **No persistence, permission or dependency change** (US4). Layout schema, DataStore, manifest and
   Gradle files are untouched.

## Technical Context

**Language/Version**: Kotlin 2.5.0 (JVM target 17), single Android module `:app`

**Primary Dependencies**: Jetpack Compose (BOM `2026.12.00`), Material 3, `androidx.graphics.shapes`
for the existing icons; no new dependency. The dock visual layer is drawn with one draw-only Compose layer (amended 2026-12-30: `Spacer` + `drawWithCache`, the primitive `Canvas` is built on)
(`drawRect` with `Brush.verticalGradient`) only.

**Storage**: None. No persisted setting, no layout snapshot change.

**Testing**: JUnit 4.13.2, Truth 1.4.5, Robolectric 4.18.1 (SDK 36, JDK 21), Roborazzi 1.81.0
(screenshot goldens), AndroidX Compose UI Test; connected tests on a free headless emulator
(`emulator-5554` or equivalent); release-build visual check on the emulator. The Pixel only receives
the final release install.

**Target Platform**: Android 10+ (`minSdk 29`, `targetSdk 36`, `compileSdk 37.1`)

**Project Type**: Mobile app (single-module home launcher, Compose only)

**Performance Goals**: Home paging median janky-frame percentage on the release build is at most 1
percentage point above the pre-feature median (SC-006); the dock layer draws three rectangles per frame
and performs no icon loading, layer allocation or bitmap work.

**Constraints**:
- The dock background must be fully transparent: background pixels outside the divider/shadow band
  must stay untouched on `BLACK`, `IOS4` and `IOS6` ([contract](./contracts/dock-divider-contract.md)).
- The divider and inner shadow must span the whole window width, to the physical edges under side
  safe-area insets, while the dock icons keep their safe-area layout.
- The divider and inner shadow must fit strictly between `dotsBottom` and the dock icons on portrait,
  landscape and 200% font scale, with no overlap of dots or icons.
- Dock icon/label geometry, hit-testing and interactions stay byte-for-byte unchanged; the visual layer
  has no pointer input.
- The divider/shadow use fixed translucent white/black glass values (no theme branch) so they read the
  same in light and dark mode over every background.
- No new permission, dependency, DataStore key, layout schema change or widget API.

**Scale/Scope**: one dock visual layer: 1 composable deleted, 1 composable added, `HomeSurface`
rewired, 5 shelf metrics removed and 2 divider metrics added in `IosGridMetrics`, one metrics test
replaced, one new pixel test class, existing dock goldens and home goldens re-recorded where the dock
band is visible.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is still the unfilled template and defines no principles or gates.
Gate: PASS (nothing to violate).

Project rules applied instead (owner's standing instructions):

| Rule | How this plan meets it |
|------|------------------------|
| Tests have hard timeouts, grep-able progress markers and a watchdog | JVM/Roborazzi and connected runs are capped and logged under `build/012/`; pixel tests are fast JVM checks; device checks are scripted with `adb` and timeouts. |
| Verify with automation, never manual tapping | Geometry and pixel tests pin the visual contract; existing connected dock interaction tests re-run; emulator checks use scripted screenshots and pixel sampling. |
| Device testing on the emulator; Pixel final release only | All device/adb checks target the emulator; the Pixel gets only the final release install with a signer check. |
| No regression of 005/006/008/011 dock behavior and styling | `DockRow`, `IosGridMetrics` icon/dot geometry and hit tests are untouched; dock icons still receive `LocalIconStyle` through `AppIcon`; only the shelf's reflection disappears. |
| No new permission, dependency or persisted state | No manifest, Gradle, DataStore or layout snapshot change (FR-008). |

Post-design re-check: PASS. No constitution violations; Complexity Tracking stays empty.

## Project Structure

### Documentation (this feature)

```text
specs/012-dock-divider/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/
│   └── dock-divider-contract.md
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
app/src/main/kotlin/dev/klarheit/launcher/
├── ui/home/
│   ├── DockShelf.kt          # DELETE: shelf surface, lip, highlight, reflections, extension
│   ├── DockDivider.kt        # NEW: DockDivider composable + DockDividerSpec constants; tag dock_divider
│   ├── HomeSurface.kt        # replace DockShelf call; drop shelfHeightPx / onSizeChanged / bottomExtensionPx
│   └── PageGrid.kt           # comment only: "on the shelf" → "in the dock" (no code change)
└── ui/components/
    └── IosGridMetrics.kt     # remove shelfBackY/shelfFrontY/shelfLipHeight/shelfBackInset/
                              # reflectionHeight; add dockDividerY and dockInsetBottomY; update KDoc

app/src/test/kotlin/dev/klarheit/launcher/ui/
├── IosGridMetricsTest.kt     # replace shelf geometry test with divider/inset geometry tests
├── DockDividerTest.kt        # NEW: Compose/Robolectric pixel tests (transparency, full width,
│                             #      glass highlight + seam, monotonic inner shadow, no reflection)
├── HomeGridScreenshotTest.kt # DockShelf → DockDivider; tag dock_divider; rewrite nav-bar test;
│                             #      re-record dock_* goldens
└── ResponsiveLayoutScreenshotTest.kt # dock_divider tag; re-record affected home goldens

app/src/test/screenshots/     # re-record goldens whose dock band is visible:
                              # dock_*, home_*, bg_*, dots_*, chrome_*, iconbg_*_home_*

app/src/androidTest/kotlin/dev/klarheit/launcher/   # no source change expected; existing
                                                    # dock interaction tests re-run on the emulator
```

**Structure Decision**: Keep the single `:app` module and the existing package split. The shelf is
replaced in place by a simpler sibling composable in `ui/home/DockDivider.kt`; the two derived geometry
values live in `IosGridMetrics` next to `dockIconTop` and `dotsBottom`, following the rule that no
composable holds a literal grid value. Drawing constants (thickness, alphas, gradient stops) live in a
small `DockDividerSpec` in `DockDivider.kt`, like `GlassSpec` for the Safe.

## Phase 0: Research (resolved)

All decisions are recorded in [research.md](./research.md); no open unknown remains:

- R1 what is removed (shelf surface, lip, highlight, reflections, bottom extension)
- R2 geometry of the divider and shadow end from existing metrics
- R3 visual recipe for the glass border and inner shadow, and why not Material elevation
- R4 composable wiring, tag and z-order
- R5 obsolete metrics/code cleanup and its effect on 011
- R6 test, golden and device validation strategy
- R7 scope, persistence and dependency check

## Phase 1: Design & Contracts

- [data-model.md](./data-model.md): derived dock geometry, visual layer parameters (start values and
  tunable ranges), invariants and edge cases; no persisted entities.
- [contracts/dock-divider-contract.md](./contracts/dock-divider-contract.md): normative rows V1–V6
  (visual), G1–G4 (geometry), I1–I6 (interaction/scope), P1–P3 (performance/verification), plus the
  list of superseded earlier rows.
- [quickstart.md](./quickstart.md): runnable validation steps (JVM/Roborazzi, connected, emulator
  screenshots, performance, scope check, final Pixel install) with timeouts and log paths.

## Complexity Tracking

No constitution violations.

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| — | — | — |
