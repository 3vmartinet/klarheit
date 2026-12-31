# Data Model: Transparent Dock with Glass Divider

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Research**: [research.md](./research.md)

This feature adds no persisted data and no layout-snapshot change. Everything below is derived display
geometry or draw-time appearance derived from the existing `IosGridMetrics`.

## 1. Derived dock geometry

`IosGridMetrics` owns every coordinate; no composable holds a literal grid value. Existing values used
unchanged: `iconEdge` (`e`), `dockIconTop` (`T`), `dotsBottom = T − dotsGap` where
`dotsGap = 0.03 × gridHeight`, `dockSlotHeight`, `labelGap`, `labelLineHeight`.

| Field | Type | Formula | Meaning |
|-------|------|---------|---------|
| `dockDividerY` | `Float` (grid px, absolute) | `dockIconTop − 0.5 × dotsGap` = `(dotsBottom + dockIconTop) / 2` | Top (first row) of the glass divider; midway between the page dots' bottom and the dock icons' top. |
| `dockInsetBottomY` | `Float` (grid px, absolute) | `dockIconTop + 0.5 × iconEdge` | Vertical middle of the dock icons; the inner shadow reaches alpha 0 here. |

Removed shelf-only fields (superseded 005 S1–S6): `shelfBackY`, `shelfFrontY`, `shelfLipHeight`,
`shelfBackInset`, `reflectionHeight`.

Reference values (393 × 852, density 1, font scale 1): `e = 67.29`, `T = 748.65`,
`dotsBottom = 723.09`, `dockDividerY = 735.87`, `dockInsetBottomY = 782.30`.

Reference values for the short landscape window (852 × 393, density 1, font scale 1):
`e = 41.08` (`iconCap` binds), `T = 330.11`, `dotsBottom = 318.32`, `dockDividerY = 324.21`,
`dockInsetBottomY = 350.65`.

### Geometry invariants (tested across sizes and font scales)

1. `dotsBottom < dockDividerY < dockIconTop` — the divider never overlaps the page dots or the dock
   icons.
2. `dockIconTop < dockInsetBottomY < dockIconTop + iconEdge` — the shadow ends inside the icon band, at
   its vertical middle.
3. `dockInsetBottomY ≤ gridHeight` — the visual layer stays inside the window.
4. `iconEdge`, `dockIconTop`, `dotsBottom`, `dockSlotHeight`, `dockCellWidth`, `dockIconLeft`,
   `dockSlotAt` and `isInDock` are byte-identical to the pre-feature values.

Tested configurations: 360 × 740, 393 × 852, 411 × 870, 411 × 923, 800 × 1280, 852 × 393, 915 × 393;
font scale 1, 1.3, 2.

## 2. Dock visual layer (draw-time only)

(Amended 2026-12-30: "Canvas" here means the one draw-only layer; it is implemented as a `Spacer` with `drawWithCache { onDrawBehind { … } }`, the primitive `Canvas` is built on, so the brushes are built once per size.)
The `DockDivider` Canvas is placed at `y = metrics.dockDividerY` of the padded surface and at
`x = −leftInset` (Amended 2026-12-30: physical edges),
is `fillMaxWidth()` widened by the horizontal safe-area insets (`safeDrawing ∪ displayCutout` left/right, physical) and placed with an absolute x offset of −left inset, so it spans the whole window width under any side navigation bar or display cutout (clarification 2026-12-30), has
height `metrics.dockInsetBottomY − metrics.dockDividerY`, and is drawn behind `DockRow`. No pointer
input, no semantics beyond test tag `dock_divider`, no persisted state. `DockDividerSpec` holds the
constants (dp by `density`, colors by alpha).

| Order | Layer | Canvas y range | Paint (start value) | Tunable range |
|-------|-------|----------------|---------------------|---------------|
| 1 | Glass highlight | `0 … 1.5 dp` | vertical gradient `White α 0.65 → White α 0.28` | top 0.55–0.70, bottom 0.20–0.35 |
| 2 | Dark seam | `1.5 dp … 2.5 dp` | solid `Black α 0.32` | 0.25–0.38 |
| 3 | Inner shadow (negative elevation) | `2.5 dp … (dockInsetBottomY − dockDividerY)` | vertical gradient: `Black α 0.30` at 0%, `Black α 0.10` at 45%, `Transparent` at 100% | top 0.24–0.34, mid 0.08–0.14 |

Properties:

- Layers 1–2 span the full Canvas width, which equals the full window width (`x = 0 … windowWidth`),
  including both physical screen edges and any side safe-area insets; identical in LTR and RTL.
- Layer 3 spans the same full window width and fades monotonically to alpha 0 at the bottom of the Canvas; below
  `dockInsetBottomY` nothing is drawn.
- Nothing is drawn above `dockDividerY`.
- Colors are fixed translucent white/black; there is no light/dark theme branch.
- The layer is drawn before (below) `DockRow` in z-order, so icons, folder previews and labels are
  never darkened or covered by the inner shadow.
- No bitmap, `ImageBitmap`, `saveLayer`, icon loader or reflection is used.

## 3. Removed visual elements

| Element (old ID) | Status |
|------------------|--------|
| Trapezoid glass surface fill `White 30% → 12%` (005 S3) | Removed |
| Back highlight line `White 60%` at `shelfBackY` (005 S4) | Removed |
| Front lip `White 55% → 20%` + `Black 35%` line (005 S5) | Removed |
| Mirrored icon reflections, alpha 35% → 0, height `0.40·e` (005 S6) | Removed (with `Reflection`, `rememberDockIcon`, `drawReflection`) |
| Bottom extension below the navigation bar (008 R9/D1) | Removed; nothing is drawn at the bottom edge |

## 4. States and edge cases

- The visual layer is independent of dock content: it is identical for four apps, a folder, an empty
  slot or an empty dock.
- The layer does not react to edit mode, drag, hover, return animation or page swipes; it stays fixed
  behind the dock like the shelf did.
- Home backgrounds `BLACK`, `IOS4`, `IOS6` and light/dark theme do not change the layer's colors.
- Bottom navigation-bar insets (gesture or 3-button) do not change the layer's position or size; side
  insets (side navigation bar, display cutout) widen it to the physical edges (§2, G4); the dock is
  transparent down to the bottom of the window and has no bottom edge.
- 011 icon background styling still applies to dock icons through `AppIcon`; only the shelf's mirror
  reflection (which used `LocalIconStyle` in `DockShelf`) no longer exists.
