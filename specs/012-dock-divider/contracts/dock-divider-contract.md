# Contract: Transparent Dock with Glass Divider (012)

Each row is a behaviour that a test, golden or pixel check pins. Tags in `code` style are the ones UI
tests use. Row IDs are 012 IDs.

**Supersedes**: 005 `home-refresh-contract.md` §2 S1–S7 (dock glass shelf: back edge, front edge,
surface fill, back highlight, front lip, reflection, symmetry of the shelf); 008 `home-008-contract.md`
D1–D2 (shelf bottom extension under the navigation bar); 006 `home-polish-contract.md` G7's clause
"the shelf stays full width" (the divider stays full width instead; dock geometry is unchanged); and
011 `icon-background-contract.md` IR5's "dock (icon and reflection)" — the reflection is removed, the
dock icon keeps 011 styling.

**Preserves**: 005 N1–N16 and S8 (grid, dock and hit-test geometry), 006 G1–G9 and D1–D4 (icon
spacing, dots), 008 dock hit-testing and gesture behavior, and all of 011's rendering for the dock
icons themselves.

**Consumers**: implementation, `IosGridMetricsTest`, `DockDividerTest`, `HomeGridScreenshotTest`,
`ResponsiveLayoutScreenshotTest`, Roborazzi goldens, quickstart pixel checks.

## Visual (V)

| ID | Given / When | Then |
|----|--------------|------|
| V1 | Home screen rendered with any dock content | No glass panel is drawn: no trapezoid surface fill, no inset back highlight, no front lip, no dark bottom line and no mirrored icon reflection. `dock_shelf` is absent; `dock_divider` exists. |
| V2 | Home screen over `BLACK`, `IOS4` or `IOS6`, dock rendered | The dock background is transparent: the home background shows unchanged behind and between dock icons and labels, and below the inner shadow down to the window's bottom edge (including under a navigation-bar inset). With an empty dock over `BLACK`, every pixel in the dock band outside the divider/shadow band is pure black. |
| V3 | Dock rendered with empty dock, apps, a folder or an empty slot | A thin full-width divider runs at `dockDividerY` from window x = 0 to x = windowWidth − 1 (physical edges, under any side navigation bar or display cutout; the inner shadow spans the same width), identical in LTR and RTL: a 1.5 dp white glass highlight (vertical gradient α 0.65 → 0.28) over a 1 dp black seam (α 0.32). Total glass border band ≤ 2.5 dp. |
| V4 | Dock rendered over any background | Negative elevation: directly under the seam an inner shadow (black α 0.30 at the top → 0.10 at 45% → 0 at the bottom of the layer) darkens the backdrop most strongly at the top and fades monotonically to fully transparent at `dockInsetBottomY` (vertical middle of the dock icons). Nothing is drawn above `dockDividerY`; pixels at and below `dockInsetBottomY` are the untouched backdrop. |
| V5 | Dock rendered with apps/folders | The visual layer is drawn behind `DockRow`; icons, folder previews and labels are unchanged in position, size and appearance (apart from the background now showing where the shelf was), and their opaque pixels are never darkened or covered by the inner shadow; transparent icon areas (outside the squircle, 011 Transparent style) intentionally show the shadowed backdrop. Dock icons keep the 011 Original/Transparent/Dark styling. |
| V6 | Any home background (`BLACK`, `IOS4`, `IOS6`) in light or dark mode | The divider and inner shadow use the same fixed translucent white/black glass colors; there is no theme branch and no background-specific fill. |

## Geometry (G)

| ID | Rule |
|----|------|
| G1 | `dockDividerY = dockIconTop − 0.5 × dotsGap` (midway between `dotsBottom` and `dockIconTop`); `dockInsetBottomY = dockIconTop + 0.5 × iconEdge`. `dotsGap = 0.03 × gridHeight` is unchanged. |
| G2 | Across 360 × 740, 393 × 852, 411 × 870, 411 × 923, 800 × 1280, 852 × 393, 915 × 393 at font scales 1, 1.3 and 2: `dotsBottom < dockDividerY < dockIconTop`, `dockIconTop < dockInsetBottomY < dockIconTop + iconEdge`, and `dockInsetBottomY ≤ gridHeight`. No overlap with dots or icons. |
| G3 | The five shelf metrics (`shelfBackY`, `shelfFrontY`, `shelfLipHeight`, `shelfBackInset`, `reflectionHeight`) are removed from `IosGridMetrics`; no composable holds a literal grid value. Drawing constants live in `DockDividerSpec`. |
| G4 | The `DockDivider` Canvas is placed at `(x = −leftInset, y = dockDividerY)` of the padded surface, `fillMaxWidth()` widened by the horizontal safe-area insets (`safeDrawing ∪ displayCutout` left/right, physical) and placed with an absolute x offset of −left inset, so it spans the whole window width under any side navigation bar or display cutout (clarification 2026-12-30), height `dockInsetBottomY − dockDividerY`, and drawn after the home background layer and before the dock row. |

## Interaction and scope (I)

| ID | Rule |
|----|------|
| I1 | `dockSlotAt` and `isInDock` are unchanged: y range `dockIconTop … dockIconTop + dockSlotHeight`, x range and RTL mirroring as before. |
| I2 | Dock icon and label bounds, tap launch origins (`LaunchOrigin.Dock(slot)`), long-press menus, drag/drop, folder open, empty-slot taps and the return animation are unchanged. `DockRow` source is unchanged. |
| I3 | `DockDivider` has no pointer input and does not intercept or consume any event. |
| I4 | No persisted key, layout snapshot version, manifest permission, Gradle dependency or widget capability is added. `checkNoWidgetSupport` stays green. |
| I5 | Navigation-bar insets: the dock stays transparent to the bottom edge on both gesture and 3-button navigation; there is no bottom edge, lip or line. Icon positions keep their existing inset behavior. |
| I6 | Old shelf code is deleted (`DockShelf.kt`, `Reflection`, `rememberDockIcon`, `drawReflection`, `bottomExtensionPx`, `HomeSurface`'s `shelfHeightPx`/`onSizeChanged`/extension state). Test tags: `dock_divider` exists, `dock_shelf` is gone; all test references are updated. |

## Performance and verification (P)

| ID | Rule |
|----|------|
| P1 | The dock visual layer draws only rectangles/gradients in one draw-only layer (a `Spacer` with `drawWithCache`; "Canvas" in G4 means this layer, amended 2026-12-30), with brushes cached per size: no icon or bitmap loading, no `saveLayer`, no per-frame allocation of reflection bitmaps. |
| P2 | On the emulator with the release build, the median janky-frame percentage over five home paging runs is at most 1 percentage point above the pre-feature baseline median (SC-006). |
| P3 | Every long JVM, Roborazzi, connected or device run has a hard timeout, grep-able progress markers and a watchdog; logs go under `build/012/`. The Pixel receives only the final release install. |
