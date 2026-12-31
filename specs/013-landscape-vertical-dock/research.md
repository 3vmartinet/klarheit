# Research: Landscape Side Dock, Icon Folder Previews and Single Drag Image

No open clarification markers remain: the only open product question (how portrait pages map
onto landscape pages) was answered by the owner on 2026-12-30 (spec Clarifications: same pages, portrait
cell k → landscape cell k). The decisions below are technical and follow from the code as it is today.

Code facts this research relies on (read 2026-12-30):

- `HomeSurface` lays out everything in one `BoxWithConstraints` inside the safe area, with one
  `IosGridMetrics` (portrait 4 × 5 + bottom dock), a `HorizontalPager`, `PageGrid`, `DockRow` in a
  horizontally `scrollable` box, `PageDots` (a `Row`), the 012 `DockDivider`, `DropTargetHighlight`
  and `DragGhost`. Edge dwell pages on the left/right 36 dp of the grid.
- `IosGridMetrics` derives every pixel from the safe-area size; `cellAt`, `dockSlotAt`, `cellLeft`,
  `cellTop`, `dockCellLeft` are its hit-test and placement functions. `COLUMNS = 4`, `ROWS = 5`,
  `PAGE_CELLS = 20`, `DOCK_SLOTS = 4` in `layout/CellIndex.kt`.
- `HomeDropResolver` turns a root pointer into a cell or dock slot via `IosGridMetrics`; `DragState`
  holds `hoveredPage` (the pager page), `hoveredCell`, `hoveredDockSlot`.
- `PageGrid`/`DockRow` never receive the drag state, so the dragged item keeps being drawn in place:
  that is the double image the owner reports. Feature 009 asked for the same fix (its US1) but has
  0 of 32 tasks done.
- `FolderIcon` draws 2 × 2 (1–4 apps) or 3 × 3 preview tiles, each a `placeholderColor` squircle with
  the app's first letter; it has no `IconLoader`.
- `MainActivity` declares `configChanges="orientation|screenSize|…"`: rotation does not recreate the
  activity, composition survives and only the constraints change. `HomeSurface` already cancels a drag
  when the configuration changes.
- The home screen has no vertical swipe gesture today.

## R1. When the landscape arrangement applies

- **Decision**: `HomeSurface` decides from its safe-area constraints: landscape when
  `maxWidth > maxHeight`, portrait otherwise (a square window is portrait). The decision is made where
  the metrics are made, so tests can force either arrangement with Robolectric qualifiers.
- **Rationale**: matches the spec's definition ("safe area wider than tall") and covers phones turned
  sideways, tablets and split screen without reading `Configuration.orientation`, which can disagree
  with the window shape in multi-window.
- **Alternatives**: `LocalConfiguration.orientation` (wrong in split screen); a user setting (not
  requested).

## R2. One geometry API for both arrangements

- **Decision**: introduce `HomeGeometry` (sealed interface, `ui/components/HomeGeometry.kt`) holding
  everything the surface needs to place and hit-test: `columns`, `rows`, `cellCount`, `iconEdge`,
  `labelWidth`, `labelFontSize`, `columnPitch`, `rowPitch`, `cellLeft/cellTop(cell, rtl)`,
  `cellAt(x, y, rtl)`, `dockSlotLeft/dockSlotTop(slot, rtl)`, `dockSlotWidth/Height`,
  `dockSlotAt(x, y, rtl)`, `isOverDock(x, y, rtl)`, the divider geometry (axis, line position, inset
  end), the dots placement (axis, centre, available length, diameter, spacing) and the edge-dwell axis.
  `IosGridMetrics` implements it for portrait with **unchanged values** (its existing public members
  stay for current callers and tests); a new `LandscapeGridMetrics` implements it for landscape.
  `PageGrid`, `DockRow`, `DockDivider`, `PageDots`, `DropTargetHighlight`, `DragGhost` and
  `HomeDropResolver` take `HomeGeometry` instead of `IosGridMetrics`.
- **Rationale**: the composables already place everything through metric functions; swapping the type
  keeps one code path for drawing and hit-testing, so landscape cannot drift from portrait behaviour.
  Portrait goldens stay byte-identical except where a folder is visible (US2), T042's drag-ghost
  golden (US3) and near labels on image backgrounds (US4) — T030's rules.
- **Alternatives**: a second landscape-only surface (duplicates gestures, drag and menus); adding
  `if (landscape)` branches inside `IosGridMetrics` (one class with two incompatible models, hard to
  test).

- **Amended 2026-12-30 (analysis F4)**: Kotlin forbids default values on overriding functions, so the
  `rtl: Boolean = false` defaults of `cellLeft`, `cellAt` and `dockSlotAt` move to `HomeGeometry`; the
  `IosGridMetrics` overrides drop them and callers keep using the inherited defaults.

## R3. Landscape geometry

- **Decision** (`LandscapeGridMetrics(gridWidth W, gridHeight H, windowShortSide S, density, fontScale, columns?)`, all in
  safe-area pixels, LTR; RTL mirrors x):
  - **Reference size** (Amended 2026-12-30, analysis C1: the landscape safe height is shorter than the
    portrait width by the status/navigation bars, which made dots and icons ~10% too small): with
    `S = min(windowWidth, windowHeight)` of the **full window** (HomeSurface's outer box, before safe-area
    padding) and `L = max(…)`, `ref = IosGridMetrics(gridWidth = S, gridHeight = L, …)` (S measured by HomeSurface on its outer box; a 1.6:1 tablet such as 1280 × 800 gets 5 columns, 6 needs ≈ 2:1) — the phone's portrait column pitch `ref.columnPitch` and icon `ref.iconEdge`
    are the "standard icon size and spacing" of FR-004.
  - **Rows**: 4 rows. `tile = iconEdge + labelGap + labelBlock` (labelGap, label ratios as portrait).
    The icon is `min(ref.iconEdge, heightCap)` where `heightCap` solves
    `4·tile + 5·minRowGap ≤ H` with `minRowGap = max(minGap, 0.03·H)`; the leftover height is split
    into 5 equal row gaps (top, 3 between rows, bottom), so rows are vertically centred.
  - **Dock column** (left edge): `dockColumnLeft = sideInset` (`sideInset = 0.0194·H`, the portrait
    ratio applied to the short side), `dockSlotWidth = ref.columnPitch`, slot k top = row k top
    (dock slots align with the grid rows, as portrait dock slots align with the grid columns),
    `dockSlotHeight = tile`.
  - **Divider and dots**: `dotsGap = 0.03·W` (portrait uses 0.03·height along its long axis);
    `dockDividerX = dockColumnLeft + dockSlotWidth + 0.5·dotsGap`; the dots column centre is
    `dockDividerX + 0.5·dotsGap + 0.5·dotDiameter`, `dotDiameter = 0.0225·S`, `dotSpacing = 0.028·S`
    (portrait ratios on the short side), compacted to fit H like `dotSpacingFor`.
  - **Grid area**: from `gridAreaLeft = dotsCentre + 0.5·dotDiameter + 0.5·dotsGap` to
    `W − sideInset`. `columns = clamp(floor(areaWidth / ref.columnPitch), 4, 6)` unless a test passes
    `columns`; `columnPitch = areaWidth / columns` (beyond 6 columns the extra width widens the
    column pitch, i.e. margins and gaps, never a 7th column); when even 4 columns do not fit at
    `ref.columnPitch`, the icon is further capped at `ICON_RATIO·columnPitch` (short-window rule).
  - **Inner shadow end**: `dockInsetX = dockColumnLeft + 0.5·dockSlotWidth` (the dock icons'
    horizontal middle), the vertical counterpart of 012's `dockInsetBottomY`.
- **Rationale**: reuses the portrait constants so icons, labels and dots look the same size in both
  orientations on a phone; dock-to-row alignment is the landscape counterpart of the portrait
  dock-to-column alignment (feature 003); the divider sits midway between dock and dots exactly as 012
  places it midway between dots and dock. On a 852 × 393 dp phone the grid area holds 6 columns.
- **Alternatives**: keeping portrait's 5 rows (rejected by the owner's 4-row request); free column
  count beyond 6 (spec caps at 6); dock column centred vertically independent of rows (looks unaligned).

## R4. Portrait ↔ landscape page mapping

- **Decision**: a pure, Compose-free `LandscapePages` (`layout/LandscapePages.kt`) built from the
  portrait page list and the landscape column count:
  - `columns ≥ 5`: one landscape page per portrait page, `portraitCell k ↔ landscapeCell k` for
    k in 0..19; with 6 columns landscape cells 20–23 map to nothing (not drop targets).
  - `columns = 4`: portrait page p becomes landscape page (p, offset 0) for cells 0–15, followed by a
    continuation page (p, offset 16) for cells 16–19 **only when one of those cells is occupied**
    (the page set never changes during a drag); landscape cell k on a continuation page ↔ portrait
    cell 16 + k for k in 0..3. When a page has no continuation, its cells 16–19 are reachable only in
    portrait; this only happens in windows too narrow for 5 columns (split screen), and nothing is
    ever hidden, because occupied cells always get their continuation page.
  - Functions: `pageCount`, `portraitPageOf(landscapePage)`, `portraitCellOf(landscapePage,
    landscapeCell): Int?`, `landscapeOf(portraitPage, portraitCell): (page, cell)`,
    `firstLandscapePageOf(portraitPage)`.
  - The saved layout, `LayoutEngine` and `SlotLocation.Page(pageIndex, cell)` stay in portrait terms;
    every landscape drop is converted with `portraitCellOf` before it reaches the ViewModel (FR-006a).
- **Rationale**: implements the owner's "same pages" answer with no persistence change; the mapping is
  a pure function, so SC-003's round trip is testable without UI.
- **Alternatives**: storing landscape positions (rejected by the owner); reflowing items (rejected by
  the owner).

## R5. Vertical paging and page index ownership

- **Decision**: in landscape `HomeSurface` uses `VerticalPager` (same fling behaviour: snap distance 1,
  220 ms tween, snap with reduced motion; same `userScrollEnabled` rules) over
  `LandscapePages.pageCount` pages. The ViewModel's `currentPage` stays a **portrait** page index:
  the surface reports `portraitPageOf(landscapePage)` and, when `state.currentPage` changes or the
  arrangement switches, scrolls to `firstLandscapePageOf(state.currentPage)`. Each arrangement has
  its own `PagerState` (keyed by the arrangement), initialised from the mapped current page, so a
  rotation lands on the page holding the first item of the page in view (FR-007). (Amended 2026-12-30, analysis I1) The pager is re-synced only when
  `portraitPageOf(pager.currentPage) != state.currentPage`, so landing on a continuation page is not
  undone; Back and the double tap test the landscape pager index (> 0 → scroll the pager to 0 and
  report portrait page 0). The landscape re-sync is also keyed on the `LandscapePages` list and keeps
  the shown `LandscapePage` identity (contract M8); all drag page arguments are portrait (M7). The dock column's
  `scrollable` uses `Orientation.Vertical` in landscape. The double tap still goes to landscape page 0.
- **Rationale**: one source of truth for the page in the ViewModel (portrait terms), no change to the
  ViewModel's paging or Back behaviour; separate pager states avoid a horizontal state being reused by
  a vertical pager with a different page count.
- **Alternatives**: one shared `PagerState` (page counts differ with 4 columns); moving landscape paging
  into the ViewModel (spreads a UI concern into state).

## R6. Edge dwell and drag hover in landscape

- **Decision**: edge dwell uses the y axis in landscape: pointer within 36 dp of the grid area's top →
  previous landscape page, within 36 dp of its bottom → next; RTL does not flip it; 450 ms dwell and
  220 ms scroll as today. `HomeDropResolver` takes `HomeGeometry` and `LandscapePages`; `hover(pointer, landscapePage)`
  (amended per analysis I4: the visible landscape page is an argument, and HomeScreen's folder-drag path
  passes the surface's current landscape page) returns the portrait page and portrait cell (or null for unmapped landscape cells) and the dock slot;
  `DragState.hoveredPage/hoveredCell` therefore stay in portrait terms, and `DropTargetHighlight` maps
  back with `landscapeOf` to draw on the visible landscape page.
- **Rationale**: keeps the ViewModel and `LayoutEngine` unchanged and makes 6-column filler cells
  naturally "no target".
- **Alternatives**: landscape coordinates in `DragState` (forces conversions in the ViewModel).

## R7. One image while dragging (FR-011, FR-012)

- **Decision**: `HomeSurface` passes the drag source (`state.drag?.source`) to `PageGrid` (with the
  page's `LandscapePage` (portrait page + cell offset)), `DockRow` and `FolderIcon` (FolderOverlay's
  `FolderGrid` already draws its dragged tile at α 0). Hidden sources also clear their semantics
  (`clearAndSetSemantics {}`) so TalkBack and UI tests see one item, without touching pointer input. The item at the source location stays composed
  (its `slotGestures` pointer handler owns the running drag) but is drawn with
  `graphicsLayer { alpha = 0f }` and its label hidden, for the whole drag. For a drag from inside a
  folder, the app's tile inside the open folder is invisible the same way and `FolderIcon` previews
  skip that app while the drag lasts. On drop the layout update draws the item at its target; on
  cancel `drag` becomes null and the source is visible again. Rotation (Amended 2026-12-30, analysis
  I2): switching pagers disposes the source composable, whose gesture `finally` calls `dragEnd()`
  before the configuration-change cancel runs; `HomeSurface` therefore records the arrangement at drag
  start and turns any `onDragEnd` that arrives after the arrangement changed into `onDragCancel()`
  (read through `rememberUpdatedState`, since a disposed source calls the lambda of its last
  composition); a `LaunchedEffect(arrangement)` also cancels a running drag, covering dock and folder
  sources that are not disposed and the JVM size-switch recipe where `LocalConfiguration` does not
  change. Connected rotation tests use a debug-only host activity with `MainActivity`'s
  `configChanges` (round-2 analysis R2-2). Feature 009's US1
  "the original vanishes" is satisfied by this; 009's other stories (dwell swap, live reorder) remain
  in 009.
- **Rationale**: removing the source composable would end the pointer gesture that drives the drag;
  alpha 0 keeps layout and gesture intact and costs nothing per frame.
- **Alternatives**: removing the item from the layout at drag start (a model change, risks losing the
  item on process death mid-drag); a placeholder outline (not requested).

## R8. Folder preview miniatures (FR-009, FR-010)

- **Decision**: `FolderIcon` gains an `iconLoader: IconLoader` parameter (callers `PageGrid`, `DockRow`,
  `DragGhost` already have one; FolderOverlay draws no `FolderIcon`). A null `LocalIconStyle` (not read
  yet) loads nothing, as in `AppIcon`. Each occupied tile loads
  `iconLoader.load(app, tilePx, LocalIconStyle.current.effectiveFor(app))` through `produceState`
  (initial value from `iconLoader.cached`), and draws the bitmap with `Image(… ContentScale.Crop)`
  inside the existing tile squircle. The tile background keeps `placeholderColor(packageName)` until
  the bitmap is there, and follows AppIcon's 011 rule afterwards (transparent when `loaded.edited`).
  The letter `Text` is removed. Tile count, size, gap, inset, order (2 × 2 / 3 × 3, row-major) and empty
  tiles are unchanged. No gloss/chrome on the miniatures (too small to read; folders have no gloss).
- **Rationale**: the loader already caches per size and style, so each miniature is decoded once;
  respecting `LocalIconStyle` makes the miniature match the home icon's artwork and 011 background.
- **Alternatives**: scaling the full-size cached bitmap at draw time (keeps a large bitmap per tile and
  blurs on downscale without filtering); drawing full `AppIcon` composables (labels, gestures, jiggle
  per tile: far too heavy).

## R9. Vertical dock divider (FR-002)

- **Decision**: `DockDivider` gains `orientation: DividerOrientation` (`Horizontal` = today, `Vertical`).
  Vertical draws the same three layers with `Brush.horizontalGradient`: the 1.5 dp highlight on the
  grid side of the line, the 1 dp seam next to it on the dock side, then the inner shadow (0.30 → 0.10
  at 45% → 0) into the dock, ending at `dockInsetX`; in RTL the band mirrors (dock on the right).
  `HomeSurface` places it at `dockDividerX` and widens it by the **vertical** safe-area insets (top and
  bottom) with the same `Modifier.layout` trick 012 uses horizontally, so it reaches the physical top
  and bottom edges. `DockDividerSpec` constants are shared; portrait use is unchanged.
- **Rationale**: one component, one set of constants, so both orientations always look alike.
- **Alternatives**: rotating the horizontal layer with `graphicsLayer.rotationZ` (wrong extent and
  inset handling, harder to test).

## R10. Vertical page dots (FR-003)

- **Decision** (owner note 2026-12-30: dots "look huge in landscape"): dot size comes from the short
  side in both arrangements. Portrait keeps `0.0225·W` / `0.028·W` (W is its short side); landscape uses
  `0.0225·S` / `0.028·S` (S = the full window's short side, amended per C1), so landscape dots match the portrait
  dots of the same device instead of growing 2.2× with the window width as they do today.
  `PageDots` gains `vertical: Boolean`; vertical lays the same beads in a `Column`,
  centred on the dots column of `LandscapeGridMetrics`, vertically centred in the safe height, with
  spacing compacted to the available height. Semantics ("Page x of n") count landscape pages.
- **Rationale**: same beads, same tag `dots`; only the axis changes.

## R12. Label text protection on image backgrounds (FR-014 – FR-016, added 2026-12-30)

- **Context**: `IconLabel` draws white Heros Bold with one dark drop shadow (offset down, ChromeTuning
  `labelAlpha/labelOffset/labelBlur`; on API 31+ a blurred offset copy of the text, below that a text
  `Shadow`). Over bright parts of the iOS 4 / iOS 6 images the offset shadow leaves the top and sides of
  the strokes unprotected.
- **Decision** (amended 2026-12-30 after round-5 measurement): add a **halo** drawn as a *dilated*
  dark copy of the text: the same `Text` drawn with `TextStyle(drawStyle = Stroke(width = haloStroke,
  join = StrokeJoin.Round))` plus its fill, in black at `haloAlpha`, centred (no offset), softened by a
  small `Modifier.blur(…, BlurredEdgeTreatment.Unbounded)` of σ ≈ `haloSoftness` (Compose blur radius
  r relates to hwui σ as σ = 0.577·r + 0.5 px, so r = (σpx − 0.5)/0.577). Starting values from the
  round-5 simulation on the bundled Heros Bold at 22 px / 18 px: stroke ≈ 2.5 dp, σ ≈ 0.75 dp, α ≈ 0.6
  → ring gain ≈ 21%, change beyond 4 dp ≈ 0.02 levels; tuned with T044's ring-gain harness (Robolectric render) for the
  smallest α meeting LP2 (the emulator debug build with the extras, `ha 0` = unprotected, is used only
  to judge the look), exposed as ChromeTuning debug extras (`ha` alpha, `hs` stroke dp, `hb` softness dp). A plain
  centred blur was measured too weak: σ 1.0–1.7 dp gives only 7–15% ring coverage on ~1.6 dp bold
  strokes, i.e. ≈ 4% gain at α 0.55, and α > 1 would be needed for 20%. Drawn under the existing drop
  shadow copy and the text; like the shadow copy it carries `clearAndSetSemantics {}` so each name
  stays one accessibility node. Clipping (round-9 analysis): whether the stroked copy is clipped
  at the text box on ellipsised labels is settled by T044's out-of-bounds ring check; if it is, the copy
  is drawn from the main Text's layout as the visible string with `TextOverflow.Visible`.
- **When** (amended 2026-12-30, round-4 analysis): a `LocalLabelProtection` CompositionLocal (Boolean,
  default false) in `ui/components/LabelProtection.kt`, provided **inside `HomeSurface`** (which already
  computes `effectiveBackground = ChromeTuning.backgroundOverride ?: state.background`) around the
  pager and the dock, from `effectiveBackground.isImage`. It is not provided around `FolderOverlay` /
  `SafeOverlay` (their names sit on near-opaque themed panels, dark text in light theme, where a black
  halo would smudge) nor needed for `DragGhost` (draws no label). The halo alpha is multiplied by
  `textAlpha` like both shadow paths. API 29–30 draw **no** halo (decided by a pure `labelHaloEnabled(protection, sdkInt)` so it is unit-testable without an SDK 30 Robolectric runtime) (a text `Shadow` is clipped to the text
  bounds when ellipsised, which shows as a box — `IconLabel.kt` comment); the label stays as today there.
  Black → false → the label composes exactly as today.
- **Measure (SC-007, amended)**: ring = pixels 1–2 dp outside the glyph strokes (stroke mask: a render of
  the label text alone over transparent). Gain = 1 − mean L(ring, protected) / mean L(ring, today's
  render) ≥ 0.20 on the iOS 4 and iOS 6 images; "subtle" = pixels > 4 dp from any stroke equal the
  unprotected render (± 2 levels). L = Rec.601 luma on sRGB values (0.299 R + 0.587 G + 0.114 B), as
  the existing `luminance()` helper in `IconBackgroundScreenshotTest`. An absolute 3 : 1 ring contrast
  was dropped: white labels would need 38–60% darkening on the iOS 4 image (median relative luminance
  0.48, p99 0.74), far more than a halo kept within 4 dp can give while staying subtle.
- **Alternatives rejected**: a gradient scrim band behind each label row (visible band, darkens icons,
  differs per orientation); an unblurred hard outline (hard edge, looks dated — the chosen dilation is
  softened and translucent); a plain centred blur (too weak, measured above); stronger
  drop shadow only (still leaves the top edges of the strokes unprotected).

**Amended 2026-12-31 (convergence T052)**: the shipped halo draws only the stroked copy (`Stroke(2.5 dp,
round join)`, softened by the blur), not a separate fill copy: the opaque label text covers the whole fill
area, and the label's alpha applies to the label as a group, so a fill copy adds nothing visible. Tuned
alpha 0.55 (smallest round value meeting LP2: ring gain ≥ 0.278, outside the text box ≥ 0.203 at the
production portrait and landscape label sizes; nothing changes beyond 4 dp), recorded in `build/013/us4.txt`.

**Amended 2026-12-31 (convergence T052, T038)**: the baseline profile replaces the stale method rules of
`HomeSurfaceKt`, `PageGridKt`, `PageDotsKt`, `DragGhostKt`, `DockDividerKt` and `FolderIconKt` with
class-wide wildcard method rules instead of rewritten signatures: most stale rules named R8-synthetic
lambdas (`$r8$lambda$…`, `ExternalSyntheticLambdaN`) whose new names only exist in a profiled release
build, so exact rewrites would be guesses. The wildcard keeps these hot home-screen classes compiled ahead
of time; the release build assembles and the landscape jank check passed with it (`build/013/scope-check.md`).

## R11. Tests, goldens and validation

- **Decision**:
  - JVM unit: `LandscapeGridMetricsTest` (column count 4/5/6 for widths, never > 6 or < 4, 4 rows fit
    at 200% font, icon ≤ portrait icon, dock slots aligned with rows, divider between dock and dots,
    no overlaps, RTL mirror); `LandscapePagesTest` (5/6/4 columns, filler cells, continuation pages,
    round trip portrait → landscape → portrait for every occupied cell, rotation page choice);
    `HomeDropResolverTest` additions for landscape mapping.
  - Compose/Robolectric (`w852dp-h393dp`, `w1280dp-h800dp`, RTL): dock column on the left (right in
    RTL), no dock node outside the start-edge column, vertical dots, 4 rows / C columns via node bounds, vertical
    divider pixels (highlight/seam rows → columns), vertical swipe changes page and horizontal does not,
    drag source invisible (pixel equals background at the source while the ghost is elsewhere) in
    portrait and landscape and from a folder, folder tiles show the fake icon colour and no text node.
  - Goldens: landscape goldens re-recorded; portrait goldens change only where a folder
    is visible, for T042's golden and near labels on image backgrounds; the golden-diff script checks
    T030's rules.
  - Connected (emulator, guarded): rotate with `settings put system user_rotation 1`, vertical paging,
    drag between grid and dock column in landscape, 10 rotations keep the saved layout identical
    (SC-003). Release build visual check on the emulator; landscape jank compared with the portrait
    baseline (SC-006). The Pixel receives only the final release install.
- **Rationale**: every FR/SC has an automated check; follows the 012 conventions (logs under
  `build/013/`, timeouts, watchdogs).
