# Feature Specification: Aligned Full-Bleed Glossy App Icons

> **Superseded in part (2026-12-10)** by
> [`005 home-refresh-contract.md`](../005-classic-ios-home-refresh/contracts/home-refresh-contract.md):
> FR-001's "preserving the existing app icon tile size" (icons are now `0.7125 × W/4`, N3) and
> FR-010's "two-line labels" (labels are now single-line, N6).

**Feature Branch**: `003-glossy-aligned-app-icons`

**Created**: 2026-12-10

**Status**: Draft

**Input**: User description: "The app grid shall align its columns based on the 4 docked app positions. The app icon backgrounds shall fill the whole space of the launcher app shapes (squircle) : currently, the apps icons render as a circle inside a squircle, which is odd. To complete the iOS 1 look and feel, the app icons shall have a glossy overaly (as iOS app icons have, in order to accentuate a glossy/bubble -like appearance)"

## Clarifications

### Session 2026-12-10

- Q: How should an app icon that ships as a single-layer circle or has transparent corners fill the squircle corners? → A: Sample the icon's outer or dominant background color to fill the squircle plate while keeping the icon artwork uncropped (falling back to a dark neutral plate if no clear background color exists).
- Q: When aligning the four grid columns to the four dock slots, how should the app icon size and outer screen margins behave? → A: Keep the dock spanning full width and keep the current app icon size, shifting the grid column centers outward to line up above the dock slots.
- Q: Which visual style should the iOS 1 glossy overlay use on each app icon? → A: Classic iOS 1 curved dome sheen: a translucent white gradient across the upper ~45–50% ending in a crisp curved arc, plus a subtle top-edge highlight.
- Q: How should the glossy overlay behave on loading placeholders, dimmed (suspended) apps, and profile/status badges? → A: Apply the glossy overlay only to active, loaded app icons, omitting it on suspended/dimmed apps and loading/fallback placeholders.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Grid Columns Aligned with Dock Positions (Priority: P1)

A person looks at the home screen and sees that the four columns of the app grid line up cleanly straight down into the four docked app slots below them. Every icon in a grid column shares the exact same horizontal center as the docked app underneath it, giving the home screen balanced vertical tracks from top to bottom.

**Why this priority**: Visual column alignment between the grid and the dock is the structural foundation of the home screen layout. Fixing the horizontal misalignment immediately resolves the disjointed appearance between the main grid and the dock.

**Independent Test**: Open the home screen with apps populated across all four grid columns and all four dock slots, capture a screenshot in both portrait and landscape orientations, and measure the horizontal center of each grid column icon against the dock icon directly beneath it.

**Acceptance Scenarios**:

1. **Given** a populated home screen with four grid columns and four dock slots, **When** the home screen is rendered, **Then** the horizontal center of each grid column matches the horizontal center of its corresponding dock slot beneath it.
2. **Given** multiple home screen pages, **When** the user swipes between pages, **Then** column-to-dock alignment remains identical on every page while the dock stays fixed.
3. **Given** a device configured in a right-to-left (RTL) language or rotated to landscape, **When** the home screen is rendered, **Then** all four grid columns still align vertically with the four mirrored or resized dock positions without clipping or overlapping.
4. **Given** the user drags an app straight down from any grid column into the dock area, **When** the pointer crosses into the dock row, **Then** the drop target highlighted and selected is the dock slot directly beneath that column.

---

### User Story 2 - Full-Bleed Squircle App Icons (Priority: P2)

A person looks at their app icons across the home screen and sees each icon's background fill the entire squircle tile from edge to edge, instead of seeing a round icon floating inside a mismatched squircle border.

**Why this priority**: Replacing the "circle inside a squircle" artifact with full-bleed squircle tiles fixes the most prominent visual defect on individual icons and establishes the authentic squircle silhouette required before adding surface highlights.

**Independent Test**: Install or load a mix of apps (including modern layered icons, legacy icons with circular artwork or transparent margins, and monochrome icons), open the home screen, dock, and an open folder, and inspect screenshots to confirm every icon's background fills its entire squircle boundary without a circular cutout or contrasting outer ring.

**Acceptance Scenarios**:

1. **Given** an app whose icon has separate background and foreground artwork, **When** the icon is displayed in the launcher, **Then** its background fills the entire squircle shape edge-to-edge while its foreground symbol remains centered and unclipped.
2. **Given** an app whose native icon is circular or surrounded by transparent padding, **When** the icon is displayed in the launcher, **Then** the launcher renders a cohesive full-bleed squircle fill rather than a smaller circle sitting inside a contrasting white squircle border.
3. **Given** app icons displayed in the grid, in the dock, inside an open folder, or lifted during drag-and-drop, **When** the user views or moves them, **Then** every instance uses the same full-bleed squircle shape consistently.

---

### User Story 3 - Classic iOS 1 Glossy Icon Finish (Priority: P3)

A person looks at any app icon on the home screen and sees a subtle, curved glass-like sheen across the upper half of the tile, giving each squircle icon the polished, bubble-like appearance of original iOS 1 icons while keeping the artwork underneath crisp and recognizable.

**Why this priority**: The glossy overlay completes the requested iOS 1 aesthetic once the icons properly fill their squircle shapes and sit in aligned columns.

**Independent Test**: Render the home screen with a varied set of dark, light, and colorful app icons, capture screenshots of the grid, dock, open folder, and drag preview, and verify each squircle displays a curved upper highlight clipped to the squircle boundary without obscuring icon artwork or badges.

**Acceptance Scenarios**:

1. **Given** any active, loaded app icon rendered on the home screen or dock, **When** the icon is displayed, **Then** a translucent white curved dome highlight covers the upper ~45–50% of the icon, ending in a crisp curved arc near the middle with a subtle top-edge highlight to create a glossy, bubble-like iOS 1 dome effect.
2. **Given** the glossy overlay on an app icon, **When** inspected closely at the corners and edges, **Then** the highlight stays strictly clipped inside the squircle boundary with zero bleed outside the icon tile.
3. **Given** an app icon with a bright or white background, **When** the glossy overlay is applied, **Then** the highlight remains gentle enough that the underlying artwork, edges, and any status badges remain clearly legible.
4. **Given** an active, loaded app icon is lifted during a drag gesture, **When** rendered, **Then** the glossy finish remains visible on the drag preview and does not interfere with touch or drag gestures.
5. **Given** an app is dimmed/suspended or showing a loading/fallback placeholder, **When** rendered, **Then** the tile keeps its full-bleed squircle shape without the glossy overlay.

---

### Edge Cases

- **Legacy circular icons with transparent margins**: Icons that do not separate foreground and background layers and ship pre-masked as circles must not appear as a circle framed inside a white squircle; the launcher fills the squircle plate using the icon's sampled outer/dominant background color (or a dark neutral plate if no clear background color exists) without cropping or distorting the artwork.
- **Very bright or pure-white icons**: The upper glossy sheen must remain subtle and avoid washing out bright icons or creating harsh banding.
- **Work-profile or status badges on icons**: Small profile indicators attached to an app icon remain visible and legible alongside the full-bleed squircle and glossy highlight.
- **Fallback or missing-icon placeholders**: Placeholder tiles shown while an icon loads or when an app is unavailable still fill the squircle cleanly without applying the glossy overlay.
- **Folder tiles on the grid vs. app icons inside folders**: Folder tiles on the home grid continue to align with the updated grid columns and show their multi-app mini preview, while full app icons inside an open folder popup receive the full-bleed squircle background and glossy overlay.
- **Right-to-left (RTL) layouts**: Column alignment mirrors cleanly so each RTL grid column lines up with the corresponding RTL dock slot directly beneath it.
- **Short landscape windows and maximum accessibility font scales**: Grid columns stay aligned with dock slots while icons and two-line white labels scale or space cleanly without overlapping adjacent rows, page indicators, or the dock.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The four columns of the home screen grid MUST derive their horizontal positions and widths from the full-width four dock slot positions so that every grid column shares the exact horizontal center axis of the dock slot directly beneath it, while preserving the existing app icon tile size rather than scaling icons up to fill the wider columns.
- **FR-002**: Grid-to-dock column alignment MUST hold consistently across all grid pages, all supported screen sizes, portrait and landscape orientations, and both left-to-right and right-to-left layout directions.
- **FR-003**: Grid and dock touch hit-testing and drag-and-drop slot detection MUST match the aligned column geometry so moving an icon vertically between a grid column and the dock targets the aligned dock slot.
- **FR-004**: Every app icon MUST fill 100% of its squircle shape edge-to-edge with its icon background, eliminating any circular mask or contrasting border around a circular icon inside the squircle.
- **FR-005**: When an app icon provides separate background and foreground artwork, the background MUST cover the entire squircle area edge-to-edge while the foreground symbol remains centered and unclipped.
- **FR-006**: When an app icon is a single-layer or legacy circular graphic with transparent padding or a pre-cut circular silhouette, the launcher MUST sample the icon's outer or dominant background color to paint the full-bleed squircle plate while keeping the icon artwork uncropped, falling back to a dark neutral plate when no clear background color can be determined.
- **FR-007**: Every active, loaded app icon MUST include a static, translucent white curved dome glossy overlay across the upper ~45–50% of the tile ending in a crisp curved arc, plus a subtle top-edge highlight, clipped strictly to the squircle shape.
- **FR-008**: The glossy overlay MUST be purely visual, sitting over active icon artwork without obstructing gestures or hiding profile/status badges, and MUST be omitted on suspended/dimmed app icons and loading/fallback placeholders.
- **FR-009**: Full-bleed squircle backgrounds (and the glossy overlay for active, loaded app icons) MUST be applied uniformly wherever app icons appear: on home grid pages, in the dock, inside open folder views, and in drag-and-drop previews.
- **FR-010**: Existing home-screen layout and interaction behaviors — including the 4 × 4 grid capacity, black background, two-line centered white labels, folder functionality, layout persistence, and reduced-motion behavior — MUST continue working without regression.

### Key Entities *(include if feature involves data)*

- **Aligned Grid Column**: One of four vertical columns on each home page whose horizontal center and column width match the corresponding dock slot beneath it.
- **Squircle App Tile**: The rounded-square-like visual container for an app icon, filled edge-to-edge by the icon's background and finished with a curved upper gloss.
- **Glossy Overlay**: A translucent upper-half curved highlight layer bounded by the squircle perimeter that creates an iOS 1 glass/bubble appearance.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On every supported screen size and orientation, the horizontal center of each app icon in grid column 1 through 4 aligns with the horizontal center of the corresponding dock slot 1 through 4 within 1 pixel.
- **SC-002**: 100% of pixels sampled just inside the squircle perimeter of any rendered app icon display the icon's own background color or artwork (or the dark neutral fallback plate when the icon has no determinable background color) rather than an unrequested white or empty gap framing an inner circle.
- **SC-003**: Across a test set covering layered icons, legacy circular/padded icons, and bright/dark icons, 0% of app icons render as a distinct circle enclosed inside a contrasting squircle frame.
- **SC-004**: 100% of active, loaded app icons across the home grid, dock, open folders, and drag previews exhibit a measurable curved luminance highlight across the upper portion of the squircle with zero pixels of gloss leaking outside the squircle shape, while suspended/dimmed icons and loading/fallback placeholders omit the gloss.
- **SC-005**: Dragging an app straight vertically from any grid column into the dock targets the aligned dock slot 100% of the time in both LTR and RTL configurations.
- **SC-006**: All existing home-screen quality checks (4 × 4 layout, black surface with two-line white labels, paging, folders, persistence, and reduced-motion support) pass with zero regressions.

## Assumptions

- The four dock slots evenly divide the full usable horizontal width and remain the anchor reference; the home grid shifts its column centers outward to align with the dock slots rather than narrowing the dock or enlarging the icon tiles.
- Grid icon size and dock icon size remain identical to each other at their existing width proportion, scaling down together only when needed to fit short landscape screens or large accessibility font scales without overlapping labels, page indicators, or the dock.
- Folder icon tiles on the home grid align with the updated grid columns and retain their existing multi-app mini-grid container appearance, while full app icons inside open folders, grid pages, dock slots, and drag previews receive the full-bleed squircle background (and the glossy overlay when active and loaded).
- The iOS 1 glossy overlay is a static curved upper dome highlight (a translucent white gradient across the upper ~45–50% ending in a crisp curved arc near the vertical midpoint, paired with a subtle top-edge highlight) and requires no animation, remaining consistent when reduced motion is enabled.
