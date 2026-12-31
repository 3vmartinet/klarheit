# Feature Specification: Transparent Dock with Glass Divider

**Feature Branch**: `012-dock-divider`

**Created**: 2026-12-30

**Status**: Draft

**Input**: User description: "Remove the glass panel for the dock icons. Instead, the dock icons are separated from the rest of the screen by a thin full-width divider, that looks like a glass border. The dock background is transparent, but is shown like a pane having negative elevation : the desired effect is that the top part of the dock appears pushed downwards"

## Clarifications

### Session 2026-12-30

- Q: Should the dock divider and its inner shadow stop at the home screen's safe content area (side navigation bar, camera cutout) or run to the physical edges of the screen? → A: Physical edges: divider and shadow span the whole window width, under any side navigation bar or display cutout; icons keep their current safe-area layout.
- Q: (analysis 2026-12-30) Does "the shadow never darkens icons" cover icons with transparent areas? → A: The shadow lies behind the icons; opaque icon and label pixels are never darkened, and transparent icon areas (outside the squircle, 011 Transparent style) intentionally show the shadowed backdrop (FR-005, contract V5).
- Q: (analysis 2026-12-30) How is the ≤ 2.5 dp border band measured once the shadow starts right under the seam? → A: By fixed rows: highlight `[0, 1.5 dp)` brighter than the backdrop, seam `[1.5 dp, 2.5 dp)` at the seam color, and no brighter row at or below 2.5 dp (SC-002).
- Q: (convergence 2026-12-30) Must the dark seam be visible over the Black background too? → A: No. FR-004 allows only translucent white/black, and Black α 0.32 over black is black, so over Black the highlight alone marks the edge; the seam must be visible wherever the backdrop is lighter than black (both bundled wallpapers). US2 scenario 2 and the bright-wallpaper edge case were reworded to match.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Transparent dock without a glass panel (Priority: P1)

The user looks at the home screen over any background (Black, iOS 6 or iOS 4 wallpaper). The dock icons
and their labels sit directly on the home background: there is no translucent glass shelf, no front lip,
no dark bottom line and no mirror reflections under the icons.

**Why this priority**: Removing the glass panel is the core request; every other part of the feature
describes what replaces it.

**Independent Test**: Render the home screen with an empty dock and with a full dock over Black and both
wallpapers; check that every pixel of the dock band outside the divider/shadow band and the icons shows
the untouched home background.

**Acceptance Scenarios**:

1. **Given** the home screen over Black with an empty dock, **When** the dock band is inspected below the
   divider and its shadow, **Then** every pixel is pure black, with no translucent fill.
2. **Given** the home screen over a bundled wallpaper with docked apps, **When** compared with the same
   screen without the dock layer, **Then** only the divider/shadow band and the icons/labels differ; the
   wallpaper is unchanged behind and between the dock icons and below the labels.
3. **Given** a full dock, **When** the area under each dock icon is inspected, **Then** no mirrored
   reflection of the icon is drawn.

---

### User Story 2 - Full-width glass divider above the dock (Priority: P1)

A thin horizontal divider separates the dock icons from the rest of the screen. It runs from the left
edge of the screen to the right edge, looks like a glass border (a bright translucent highlight with a
subtle dark seam beneath it), and stays visible whatever the dock contains.

**Why this priority**: It is the replacement separation element the user asked for instead of the panel.

**Independent Test**: Sample the divider row across the full width of a reference screen with an empty
dock, a full dock and a folder in the dock; confirm the glass-border pixels exist at every column and
that the divider sits between the page dots and the dock icon tops.

**Acceptance Scenarios**:

1. **Given** the home screen with an empty dock, **When** the divider row is inspected from `x = 0` to
   `x = width − 1` of the window, **Then** the divider is drawn across the whole width, identical in LTR and
   RTL, including under a side navigation bar or display cutout in landscape.
2. **Given** any home background and light or dark mode, **When** the divider is shown, **Then** its
   bright highlight is visible against the background, and the dark seam beneath it is visible wherever
   the backdrop is lighter than black (on the Black background the seam merges with it and the highlight
   alone marks the edge).
3. **Given** the page dots and the dock icons on screen, **When** the divider is shown, **Then** it lies
   strictly between the dots' bottom and the dock icons' top and overlaps neither.

---

### User Story 3 - Negative elevation: recessed dock pane (Priority: P2)

The dock background is transparent but reads as a pane recessed into the screen: directly below the
divider an inner shadow darkens the background and fades smoothly downwards, so the top part of the dock
appears pushed downwards. The shadow lies behind the icons, which stay crisp and fully legible.

**Why this priority**: It gives the divider its depth and is the specific look the user described; it
builds on the divider and the transparent dock of stories 1 and 2.

**Independent Test**: Render the dock layer over a uniform mid-gray backdrop and sample a column of
pixels from just above the divider down past the icons' vertical middle: nothing changes above the
divider, the backdrop darkens right below the seam, the darkening decreases monotonically with depth and
becomes exactly the untouched backdrop at or above the icons' vertical middle.

**Acceptance Scenarios**:

1. **Given** any home background, **When** the divider is shown, **Then** an inner shadow starts directly
   beneath the divider's dark seam and fades to fully transparent no lower than the vertical middle of
   the dock icons.
2. **Given** the dock icons and labels, **When** the shadow is drawn, **Then** it is behind them and never
   darkens or blurs the icons, labels or folder previews.
3. **Given** a region above the divider or below the shadow's end, **When** sampled, **Then** the
   background pixels are unchanged by this feature.

---

### User Story 4 - Dock behavior and scope unchanged (Priority: P3)

Everything the dock does stays as it is: icon and label positions, tap-to-launch, long-press menus,
drag and drop, folder opening, empty-slot taps, RTL mirroring, font scaling and navigation-bar insets.
No new setting, permission, data or dependency is introduced.

**Why this priority**: The change is purely visual; it must not regress the launcher or expand its scope.

**Independent Test**: Run the existing dock interaction and geometry tests and the updated screenshot
goldens; compare dock slot bounds before and after the change across portrait, landscape and 200% font
scale.

**Acceptance Scenarios**:

1. **Given** the home screen, **When** the feature is applied, **Then** the bounds and hit regions of all
   four dock slots are unchanged at every tested size, orientation and font scale.
2. **Given** dock apps, folders, an empty slot, edit mode or a drag over the dock, **When** the user
   interacts, **Then** behavior and launch origins are identical to before.
3. **Given** the launcher's settings, layout snapshot and manifest, **When** the feature is applied,
   **Then** no key, schema version, permission, dependency or widget capability is added.

### Edge Cases

- **Empty dock**: the divider, seam and inner shadow are still drawn full width; nothing else is drawn.
- **Folder or missing app in a dock slot**: the visual layer is independent of slot contents; folder
  icons and labels are unchanged.
- **Short landscape window (852 × 393 dp) and 200% font scale**: the divider band and shadow still fit
  strictly between `dotsBottom` and the dock icon tops without overlapping either.
- **Side navigation bar or display cutout (landscape)**: the divider and inner shadow still run to the
  physical left and right window edges, under the side bar or cutout; the dock icons keep their existing
  safe-area positions.
- **Navigation bar (gesture or 3-button)**: the dock stays transparent down to the bottom edge; there is
  no bottom lip, dark line or shelf edge anywhere, and the icons keep their existing inset handling.
- **Icon background choices (011)**: dock icons keep the chosen Original / Transparent / Dark style; only
  the glass shelf's mirror reflection, which no longer exists, is gone.
- **Bright wallpaper or light mode**: the glass highlight plus dark seam keep the divider visible (over
  Black the highlight alone does, since the translucent black seam cannot darken black); the
  divider and shadow use fixed translucent glass colors independent of light/dark theme.
- **Drag ghost / edit mode / return animation**: dock labels and icons stay above the visual layer; the
  drag ghost and page dots are unaffected.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The glass panel behind the dock icons MUST be removed: no translucent trapezoid surface, no
  inset back highlight, no front lip, no dark bottom line and no mirrored icon reflections are drawn.
- **FR-002**: The dock background MUST be transparent: the home background shows unchanged behind and
  between the dock icons and labels and down to the bottom of the window, including under navigation-bar
  insets, on every home background.
- **FR-003**: A single thin horizontal divider MUST separate the dock icons from the rest of the
  screen. It MUST span the full width of the window from its physical left edge to its physical right
  edge, extending under any side navigation bar or display cutout beyond the home screen's safe content
  area, be identical in RTL, and be drawn regardless of the dock's contents. The inner shadow (FR-005)
  spans the same full window width.
- **FR-004**: The divider MUST look like a glass border: a bright translucent highlight line directly on
  top of a subtle dark seam, using only translucent white/black that reads over Black and both bundled
  wallpapers in light and dark mode.
- **FR-005**: The dock MUST read as a pane with negative elevation: directly under the divider's dark
  seam, an inner shadow darkens the background most strongly at the top and fades smoothly and
  monotonically to fully transparent no lower than the vertical middle of the dock icons. Nothing MUST be
  drawn above the divider, and the shadow MUST be drawn behind dock icons and labels, never over them:
  opaque icon and label pixels are never darkened, while transparent parts of an icon (outside its
  squircle, or the 011 Transparent background style) show the shadowed backdrop, as intended.
- **FR-006**: All dock geometry and interaction MUST be unchanged: dock icon and label bounds, sizes and
  positions, hit regions, launch origins, tap/long-press/drag/drop behavior, folder and empty-slot
  handling, RTL mirroring, font scaling and navigation-bar inset behavior.
- **FR-007**: The feature MUST apply to every home state over every home background in light and dark
  mode, portrait and landscape, with any dock content (apps, folders, empty slots). Dock icons keep
  their existing icon background styling.
- **FR-008**: The feature MUST NOT add or change any saved data, setting, layout schema, permission,
  network access or dependency, and MUST NOT change any non-dock part of the home screen.
- **FR-009**: The obsolete shelf drawing, shelf-only metrics and shelf reflection code MUST be removed
  rather than left dead, and the UI test tag for the dock visual layer MUST become `dock_divider`
  (`dock_shelf` no longer exists).

### Key Entities

- **Dock band** (derived geometry, not stored): the vertical region of the home screen around the dock,
  bounded by the existing page-dots bottom and dock icon geometry. The divider position and the inner
  shadow's end are derived from it in one metrics object.
- **Dock visual layer** (derived, drawn per frame): the full-width glass divider (highlight + dark seam)
  and the inner shadow beneath it. Has no pointer input and no persisted state.
- **Dock slot** (existing, unchanged): four fixed slots holding an app, a folder or nothing; icons and
  labels are drawn above the dock visual layer.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: With an empty dock over Black, 100% of dock-band pixels below the divider/shadow band are
  pure black (no translucent fill), and with a full dock no reflected icon pixels appear under the
  icons.
- **SC-002**: On the 393 × 852 dp reference screen, and on a landscape window with side safe-area
  insets, 100% of window columns `0 … width−1` (including columns under the insets) contain divider
  highlight pixels, the glass border band is at most 2.5 dp thick (measured by fixed rows: highlight rows
  `[0, 1.5 dp)` brighter than the backdrop, seam rows `[1.5 dp, 2.5 dp)` at the seam color, no brighter row
  at or below 2.5 dp), and the divider never overlaps the
  page dots or dock icons at any tested size, orientation or font scale (including 852 × 393 dp at
  200% font).
- **SC-003**: Over a uniform gray backdrop, sampled luminance below the divider is strictly darker than
  the backdrop immediately at the top of the shadow, increases monotonically with depth (row-to-row dithering of at most 1/255 tolerated), and equals the
  untouched backdrop within ±1/255 at and below the dock icons' vertical middle and everywhere above the
  divider.
- **SC-004**: 100% of dock slot bounds and hit-region results are identical before and after the feature
  across the existing portrait, landscape, RTL and 200% font test configurations; all existing
  connected dock interaction tests pass without behavior changes.
- **SC-005**: No new permission, dependency, saved key or layout schema change; the diff touches only
  the dock visual layer, its metrics, tests and goldens, with all JVM, Roborazzi and connected suites
  green.
- **SC-006**: Home paging performance on the release build is not worse than before the feature: the
  median janky-frame percentage over five runs exceeds the pre-feature median by at most 1 percentage
  point, and the dock layer performs no icon or bitmap loading.

## Assumptions

- The divider sits midway between the page dots' bottom and the dock icons' top, so it needs no new layout
  space and leaves both clear.
- The inner shadow ends at the vertical middle of the dock icons; the icons themselves do not move, so
  "pushed downwards" is a visual effect only.
- Removing the glass shelf also removes its mirror reflections, as reflections were part of the shelf
  look (spec 005 S6).
- The divider and shadow use fixed translucent white/black glass colors rather than theme colors, as
  they sit on the wallpaper and must read the same in light and dark mode.
- The owner's standing test rules apply: hard timeouts, progress markers and a watchdog on every long
  run; device checks on the emulator; the Pixel receives only the final release install.
