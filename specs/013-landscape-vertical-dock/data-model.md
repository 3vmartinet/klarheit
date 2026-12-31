# Data Model: Landscape Side Dock, Icon Folder Previews and Single Drag Image

Nothing persisted changes: the saved `HomeLayout` (pages of 20 portrait cells, 4 dock slots, folders),
DataStore keys and the layout snapshot schema are untouched. Everything below is derived per frame or
per window size, or transient.

## 1. HomeArrangement (derived, per window)

| Field | Type | Rule |
|-------|------|------|
| `landscape` | Boolean | `safeWidth > safeHeight` (square → portrait) — research R1 |
| `geometry` | `HomeGeometry` | `IosGridMetrics` in portrait (values unchanged), `LandscapeGridMetrics` in landscape |
| `pages` | `LandscapePages?` | only in landscape, built from `layout.pages` and `geometry.columns` |

## 2. HomeGeometry (sealed interface, derived)

Implemented by `IosGridMetrics` (portrait) and `LandscapeGridMetrics` (landscape). Members (pixels in
safe-area coordinates; `rtl` mirrors x):

| Member | Portrait (`IosGridMetrics`) | Landscape (`LandscapeGridMetrics`, research R3) |
|--------|-----------------------------|-------------------------------------------------|
| `columns` × `rows` | 4 × 5 | `C` × 4, `C ∈ {4, 5, 6}` |
| `cellCount` | 20 | `4·C` (16, 20 or 24) |
| `iconEdge` | existing rule | `min(ref.iconEdge, heightCap)`, further capped at `ICON_RATIO·columnPitch` |
| `cellLeft/cellTop(cell)` | existing | grid area left + column·pitch; row k top = `rowGap + k·rowPitch` |
| `cellAt(x, y)` | existing | landscape cell index in the grid area, else null |
| dock slots | horizontal row at `dockIconTop` | vertical column at `dockColumnLeft`, slot k top = row k top |
| `dockSlotAt(x, y)` | existing | slot whose column rect contains (x, y), else null |
| divider | horizontal: `dockDividerY`, shadow end `dockInsetBottomY` | vertical: `dockDividerX`, shadow end `dockInsetX` |
| dots | row centred at `dotsBottom − dotDiameter`; diameter `0.0225·W` | column centred at `dotsCentreX`, vertically centred; diameter `0.0225·S`, spacing `0.028·S` (S = full window short side, = portrait size) |
| edge-dwell axis | x (left/right 36 dp) | y (top/bottom 36 dp of the grid area) |

Invariants (contract L1–L8): no overlap between dock slots, the divider line (highlight + seam strip at
`dockDividerX`; its inner shadow may lie over the dock column up to `dockInsetX`), dots and grid cells; every
cell and slot inside the safe area; `4 ≤ C ≤ 6`; landscape `iconEdge ≤` the device's portrait
`iconEdge`.

## 3. LandscapePages (derived, pure Kotlin, `layout/LandscapePages.kt`)

Built from the portrait pages and `columns` (research R4, spec FR-006/FR-006a).

| Element | Meaning |
|---------|---------|
| `LandscapePage(portraitPage: Int, cellOffset: Int)` | `cellOffset` 0, or 16 for a 4-column continuation page |
| `pages: List<LandscapePage>` | one entry per portrait page (offset 0), plus `(p, 16)` right after p when `columns == 4` and any of p's cells 16–19 is occupied |
| `portraitCellOf(page, landscapeCell): Int?` | offset 0: `landscapeCell` when `< min(20, 4·C)` else null; offset 16: `16 + landscapeCell` when `< 4` else null |
| `landscapeOf(portraitPage, portraitCell)` | inverse; for `columns == 4` cells 16–19 go to the continuation page |
| `firstLandscapePageOf(portraitPage)` | index of `(portraitPage, 0)` |

Round-trip invariant: for every occupied portrait cell, `portraitCellOf(landscapeOf(p, c)) == (p, c)`;
every app/folder appears on exactly one landscape page and cell.

Geometry additions (round-2 analysis): `windowShortSide` (input, full window), `dockOriginX/Y` (dock
container origin; dock slot positions are relative to it; portrait (0, `dockIconTop`)), `emptyBands`
(empty-space tap/long-press areas: portrait today's `gridBottom … dockIconTop` band; landscape the strip
between the dock column and the grid area), and `Hover.page` (portrait page under the pointer).

Identifiers (analysis I3): every `SlotLocation.Page`, `LaunchOrigin.Page` and `cell_<page>_<cell>`
test tag emitted from a landscape page uses `(portraitPageOf(page), portraitCellOf(page, cell))`;
unmapped cells have none (contract M9).

## 4. DragState (existing, transient) — meaning clarified

Fields unchanged. `hoveredPage` and `hoveredCell` are **always portrait** page/cell indices (converted
by `HomeDropResolver` in landscape); `source` (existing `SlotLocation`) is what the surface hides
(FR-011). A drag is cancelled when the configuration changes (existing behaviour, FR-012); a drag end
that arrives after the arrangement changed is turned into a cancel (research R7).

## 5. Pager page (derived, transient)

- ViewModel `currentPage`: portrait page index (unchanged meaning).
- Landscape pager page: index into `LandscapePages.pages`; reported to the ViewModel as
  `portraitPageOf(page)`; on an arrangement switch, or when `portraitPageOf(pager.currentPage) !=
  currentPage`, the pager goes to `firstLandscapePageOf(currentPage)` (never when the pager already
  shows a page of `currentPage`, e.g. a continuation page). Back and the double tap use the landscape
  pager index.

## 6. FolderPreviewTile (derived)

| Field | Rule |
|-------|------|
| app | `folder.previewApps[i]` (unchanged order and count: 2 × 2 for 1–4 apps, else 3 × 3); while an app is dragged out of this folder the preview uses the folder's apps without it (compacted, 2 × 2 / 3 × 3 by the remaining count) |
| image | `IconLoader.load(app, tilePx, LocalIconStyle.effectiveFor(app))`, cached per size and style |
| background | `placeholderColor(packageName)` until loaded; transparent when the loaded icon is `edited` (011 rule) |
| empty tile | white α 0.08 (unchanged) |

## 7. LabelProtection (derived, transient; added 2026-12-30)

| Field | Meaning |
|-------|---------|
| enabled | `effectiveBackground.isImage` (iOS 6 / iOS 4 true, Black false), API ≥ 31 only; provided as `LocalLabelProtection` inside `HomeSurface` (pager + dock); false in `FolderOverlay`/`SafeOverlay` |
| haloAlpha | black alpha of the dilated halo copy (ChromeTuning `ha`, start ≈ 0.6) |
| haloStroke | stroke width of the dilated copy, dp (ChromeTuning `hs`, start ≈ 2.5) |
| haloSoftness | blur σ of the halo, dp (ChromeTuning `hb`, start ≈ 0.75; Compose radius = (σpx − 0.5)/0.577) |

Invariants: enabled = false → the label renders exactly as before 013; enabled = true → ring ≥ 20%
darker than the unprotected render and no change beyond 4 dp from the strokes (contract LP2, LP3); the
halo alpha is multiplied by the label's `textAlpha`.
