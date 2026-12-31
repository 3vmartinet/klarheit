# Feature Specification: Landscape Side Dock, Icon Folder Previews, Single Drag Image and Label Protection

**Feature Branch**: `013-landscape-vertical-dock`

**Created**: 2026-12-30

**Status**: Draft

**Input**: User description: "On landscape mode, the dock should be presented vertically on the left side. Also the app grid has only 4 rows but up to 6 columns, depending on the available space. Scrolling through the pages happens vertically (the pager becomes vertically oriented). The pager indicator is next to the dock, as currently, but also vertically oriented. The folders shall show a preview of the app icon instead of the first letter of the app name (both portrait and landscape). When an app icon is being dragged, the app icon shall only show as a dragged item, it doesn't show at its original position on the grid (currently both icons show : the original item on the grid and the dragged item)"

## Clarifications

### Session 2026-12-30

- Q: How should portrait pages (4 × 5 = 20 cells) appear on landscape pages (4 rows × 4–6 columns)? →
  A: Same pages: one landscape page per portrait page, items kept in reading order (portrait cell k →
  landscape cell k); only 4-column windows push a page's last cells to a continuation page; landscape
  edits are saved back into that portrait page.
- Q: In landscape with a right-to-left language, which edge does the dock column sit on? → A: Mirrored
  to the right edge, with the divider and dots mirrored next to it and the grid filling from the right
  (FR-001, RTL edge case).
- Q: (analysis 2026-12-30) What exactly do rotation, placeholders, the dock-free bottom band and the
  folder preview during a drag-out mean? → A: Rotation shows landscape page p / the portrait page a
  landscape page belongs to, and cancels a running drag (FR-007); the loading placeholder is the colour
  only, never a letter (FR-010, US2-3); SC-001's "bottom band" means no dock content outside the
  start-edge column; dots are sized from the full window's short side; while an app is dragged out of a
  folder, the preview is drawn as if it had already left (remaining apps compacted, 2 × 2 or 3 × 3 by
  the remaining count).
- Q: (owner note) How big are the page dots in landscape? → A: Scaled to the short side like portrait:
  today they grow with the window width and look huge in landscape; in landscape they keep the portrait
  dot diameter and spacing of the same device.
- Q: (owner request, 2026-12-30) Should app names get extra protection on image backgrounds? → A: Yes:
  a subtle text protection behind app names whenever an image background (iOS 6 or iOS 4) is selected,
  so names stay readable over bright or busy parts of the image; the Black background is unchanged
  (User Story 4, FR-014 to FR-016, SC-007). Analysis refinement (same day): the protection covers names
  drawn directly over the image (pages, dock), not names on the folder or Safe panels; "readable" is
  measured as the ring around the letters being ≥ 20% darker than today, because an absolute 3 : 1
  contrast on the bright iOS 4 image is not reachable by a halo that stays within 4 dp of the letters.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Landscape home with a side dock and vertical paging (Priority: P1)

The user turns the phone sideways on the home screen. Instead of a short, cramped portrait layout
stretched across the width, the home screen rearranges itself for the wide window: the dock stands as a
vertical column along the left edge, the page dots stand in a vertical line next to it, and the app grid
fills the rest of the screen with 4 rows and as many columns (up to 6) as fit. The user moves between
pages by swiping up and down instead of left and right.

**Why this priority**: This is the main change requested and affects every landscape use of the home
screen; the other stories are smaller, independent fixes.

**Independent Test**: Rotate a populated home screen with at least two pages to landscape on a phone and
on a wider window. Check the dock column on the left with its divider, the vertical dots next to it, the
grid with 4 rows and the column count that fits, and that vertical swipes change pages while horizontal
swipes do not.

**Acceptance Scenarios**:

1. **Given** the home screen in landscape, **When** it is shown, **Then** the dock's apps are stacked
   in one vertical column along the left edge of the screen, in the same order as in portrait (first
   dock app at the top), and nothing of the dock is drawn along the bottom edge.
2. **Given** the home screen in landscape, **When** it is shown, **Then** the dock is separated from the
   rest of the screen by the glass divider of feature 012 turned vertical: a full-height line on the
   dock's inner side, with the dock's inner shadow falling from that line into the dock.
3. **Given** the home screen in landscape, **When** it is shown, **Then** the page dots are arranged in
   one vertical line between the dock and the grid, centered vertically, with the current page's dot
   highlighted as today.
4. **Given** the home screen in landscape, **When** it is shown, **Then** the app grid has exactly 4 rows
   and between 4 and 6 columns, using the largest column count that fits at the standard icon size and
   spacing.
5. **Given** a home screen with several pages in landscape, **When** the user swipes up, **Then** the next
   page slides in from below; **When** the user swipes down, **Then** the previous page slides in from
   above; horizontal swipes do not change the page.
6. **Given** the user rotates between portrait and landscape, **When** the rotation completes, **Then**
   the same page content stays in view (no jump to another page), and no app, folder or dock app is lost
   or duplicated.

---

### User Story 2 - Folder previews show real app icons (Priority: P2)

The user looks at a folder on the home screen or in the dock. The small tiles inside the folder icon show
miniature versions of the apps' real icons, so the user can recognise what is in the folder at a glance,
instead of a colored tile with the first letter of each app's name.

**Why this priority**: Clear visual improvement that applies in both orientations, independent of the
landscape rework.

**Independent Test**: Create a folder with two apps and one with nine or more apps; check in portrait and
landscape that each preview tile shows the matching app's icon and that no letter is drawn.

**Acceptance Scenarios**:

1. **Given** a folder containing apps, **When** its icon is shown on a page or in the dock, in portrait
   or landscape, **Then** each occupied preview tile shows a miniature of the corresponding app's icon,
   as that app's icon looks on the home screen (same artwork and icon style), and no letter is shown.
2. **Given** a folder with fewer apps than preview tiles, **When** it is shown, **Then** the empty tiles
   keep today's faint empty-tile look.
3. **Given** an app in a folder whose icon is not available yet or cannot be loaded, **When** the folder
   is shown, **Then** its tile shows that app's placeholder colour (the colour the home screen shows
   behind its icon while loading, without any letter), and the real miniature replaces it once the
   icon is available.

---

### User Story 3 - A dragged app shows only once (Priority: P2)

The user holds an app icon and drags it. The icon lifts off the grid and follows the finger; its
original position on the grid is left empty while the drag lasts, so only one copy of the icon is on
screen.

**Why this priority**: Fixes a visible glitch in an everyday interaction, in both orientations.

**Independent Test**: Drag an app from a page, from the dock and out of an open folder; during each drag,
check that the icon appears only under the finger and that its original position is empty.

**Acceptance Scenarios**:

1. **Given** the user starts dragging an app or folder icon from a page or from the dock, **When** the
   drag is in progress, **Then** the icon is shown only as the dragged item under the finger, and its
   original cell or dock slot appears empty (no icon and no label).
2. **Given** a drag in progress, **When** the user drops the item on a valid target, **Then** it appears
   at its new position and nowhere else; **When** the drag is cancelled or dropped where it cannot go,
   **Then** the item returns to and reappears at its original position.
3. **Given** the user drags an app out of an open folder, **When** the drag is in progress, **Then** the
   app is not shown at its original place inside the folder or in the folder's preview.

---

### User Story 4 - App names stay readable on image backgrounds (Priority: P2)

With an image background, app names can sit on bright or busy parts of the picture, where white text
with today's small drop shadow is hard to read. When an image background is selected, every app and
folder name gets a subtle dark protection that hugs the letters, so the name stands out from the
picture without a visible box or band. On the Black background nothing changes.

**Why this priority**: legibility of names is basic usability, and it applies in both orientations;
it is independent of the landscape layout.

**Independent Test**: select the iOS 4 and the iOS 6 background, look at the names over the brightest
parts of the images in portrait and landscape: every name is readable, no rectangle or band is visible
behind it; switch to Black: names look exactly as before.

**Acceptance Scenarios**:

1. **Given** the iOS 4 or iOS 6 background, **When** the home screen is shown (portrait or landscape),
   **Then** every app, folder and dock name has a soft dark protection around its letters and is
   readable over the brightest part of the image behind it. Names inside an open folder or the Safe,
   which sit on their own panels rather than on the image, are unchanged.
2. **Given** an image background, **When** a name is shown, **Then** the protection stays close to the
   letters: no box, band or hard edge is visible around the name, and the picture away from the
   letters is unchanged.
3. **Given** the Black background, **When** the home screen is shown, **Then** names look exactly as
   they do today (no added protection).

### Edge Cases

- **Wide windows** (tablets, unfolded devices, split screen in landscape): the column count is capped at
  6; extra space goes into margins and gaps, never into a 7th column.
- **Very short landscape windows** (large font scale, split screen): 4 rows always remain; icons and gaps
  shrink so that 4 rows, labels and the side dock fit without clipping, as the short-window rule of
  features 005/006 does today.
- **Windows too narrow for 4 columns at standard size**: the grid keeps 4 columns and shrinks icons, like
  the short-window rule; it never drops below 4 columns.
- **Square or near-square windows**: the orientation is decided by the safe area (the window minus system
  bars and cutout) being wider than it is tall; an exactly square safe area is treated as portrait.
- **Right-to-left languages**: in landscape the dock column is on the right edge and the dots next to it,
  mirroring the left-to-right arrangement, as the app already mirrors the grid in RTL. Page order
  (top to bottom) does not mirror.
- **Navigation bar and display cutout in landscape**: the dock column, dots and grid stay clear of a side
  navigation bar or cutout; the divider and the dock's inner shadow still reach the physical top and
  bottom edges (feature 012's physical-edge rule, turned vertical).
- **Empty dock in landscape**: the vertical divider and its shadow are still drawn; no dock icons.
- **Dock with a folder in landscape**: the folder takes its dock slot in the column; its preview follows
  User Story 2.
- **Edit mode, dragging across pages in landscape**: holding a dragged icon at the top or bottom edge of
  the grid pages up or down (the vertical counterpart of today's left/right edge dwell); dragging between
  the grid and the dock column works as dragging to and from the dock does today.
- **Page count changes** (last page emptied, new page created by a drop) while in landscape: dots update
  and the vertical pager stays on a valid page.
- **6-column landscape pages**: the last 4 cells (beyond portrait's 20) stay empty and reject drops;
  dragging over them shows no drop target.
- **4-column landscape windows**: a portrait page whose cells 16–19 are all empty has no continuation
  page (those cells can then be filled only in portrait); dropping an item into an existing
  continuation page saves it into cells 16–19 of its portrait page; the set of pages never changes
  during a drag.
- **Rotation during a drag**: the drag is cancelled and the item returns to its original position.
- **Names over dark parts of an image**: the protection is applied all the same (it is per background,
  not per position); being dark on dark it is barely visible there.
- **Background changed while the home screen is shown**: names gain or lose the protection at once.
- **Dragging an app out of a folder**: the folder's preview is drawn as if the app had already left:
  the remaining apps fill the tiles in order and the 2 × 2 / 3 × 3 choice uses the remaining count.
- **Folder preview icons in a dock folder or an open-folder transition**: previews use the same
  miniatures in every place a folder icon is drawn.
- **Portrait is unchanged** apart from User Stories 2 and 3: dock at the bottom, 4 × 5 grid, horizontal
  paging and horizontal dots stay as they are.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: In landscape (safe area wider than tall), the dock MUST be shown as a single vertical column of
  up to 4 slots along the left edge of the screen (right edge in RTL), with slot order running top to
  bottom in the same order as portrait's left-to-right (start-to-end in RTL) order.
- **FR-002**: In landscape, the dock MUST be separated from the rest of the screen by the feature 012 glass
  divider turned vertical (highlight, seam and inner shadow, same colors and thicknesses), running the
  full physical height of the window on the dock's inner side, with the inner shadow falling into the
  dock column; the dock column itself MUST stay transparent as in feature 012.
- **FR-003**: In landscape, the page indicator MUST be one vertical line of dots placed between the dock
  column and the app grid, centered vertically in the safe area, keeping today's dot look, highlight of the
  current page and semantics ("Page x of n"); the dots stay non-interactive as today. The dots MUST be
  sized from the window's short side (the full window, not the landscape safe height), so in
  landscape each dot and the spacing between dots are the same size as the portrait dots on the same
  device (within 1 dp), not enlarged by the wider window.
- **FR-004**: In landscape, the app grid MUST have exactly 4 rows and C columns, where C is the largest
  value from 4 to 6 that fits the space beside the dock and dots at the standard icon size and spacing;
  when even 4 columns do not fit, C is 4 and icons shrink as in the existing short-window rule.
- **FR-005**: In landscape, page navigation MUST be vertical: swiping up shows the next page, swiping down
  the previous page, the page transition moves vertically, and horizontal swipes MUST NOT change the page.
- **FR-006**: Each portrait page MUST be shown as one landscape page, in the same page order, with the item
  in portrait cell k (counted in reading order, 0–19) placed in landscape cell k (reading order of the
  4 × C grid), so gaps and order are kept. With 5 columns the 20 cells map one to one; with 6 columns
  landscape cells 20–23 stay empty and are not drop targets; with 4 columns a portrait page's cells
  16–19 are shown on a continuation landscape page directly after it (only when one of them is occupied),
  and the dots count landscape pages. Rotating back to portrait MUST show the portrait layout unchanged.
- **FR-006a**: A move made in landscape MUST be saved as the same move in portrait terms: dropping on
  landscape cell k of the landscape page that shows portrait page p saves the item into portrait page p, cell k; dropping on cell k of p's 4-column continuation page
  saves it into portrait cell 16 + k.
- **FR-007**: Rotating from portrait page p MUST show landscape page p (its first landscape page when it
  has a continuation); rotating from a landscape page MUST show the portrait page it belongs to. A
  rotation MUST NOT add, remove, duplicate or reorder items in the saved layout, and a drag in progress
  MUST be cancelled (never dropped) by it.
- **FR-008**: Edit-mode actions available in portrait (dragging between cells, pages, the dock and folders,
  creating folders, edge dwell to change page) MUST work in landscape, with edge dwell at the top and
  bottom edges of the grid paging up and down.
- **FR-009**: Folder icons MUST show, in each occupied preview tile, a miniature of the corresponding app's
  home-screen icon (same artwork and icon style), in portrait and landscape and wherever a folder icon is
  drawn (pages, dock, drag image); letters MUST no longer be drawn in folder previews.
- **FR-010**: A folder preview tile whose app icon is not yet available MUST show the app's placeholder
  colour (no letter) and be replaced by the miniature as soon as the icon is available; empty tiles MUST keep
  today's empty-tile look; the number and arrangement of preview tiles MUST stay as today.
- **FR-011**: While an app or folder is being dragged, it MUST be drawn only as the drag image under the
  finger; its original cell, dock slot or folder position (including its folder preview tile when dragged
  out of a folder) MUST appear empty for the whole drag.
- **FR-012**: When a drag ends, the item MUST be drawn exactly once: at its new position after a valid
  drop, or back at its original position after a cancelled or rejected drop (including a drag cancelled
  by rotation).
- **FR-013**: Portrait layout, dock position, grid size and horizontal paging MUST be unchanged by this
  feature apart from FR-009 to FR-012 and FR-014 to FR-016.
- **FR-014**: When an image background is selected, every name drawn directly over the background image
  (page apps and folders, dock apps and folders) MUST be drawn with a text protection: a soft dark halo that follows the letters' outline, in addition
  to today's drop shadow, in portrait and landscape. On Android 10–11 names stay as today (the
  protection needs the blur support of Android 12+).
- **FR-015**: The protection MUST be subtle: it is centred on the letters (no offset), fades out within
  a short distance of them, and never shows as a box, band or hard edge; background pixels farther
  than that distance from the letters MUST be unchanged.
- **FR-016**: With the Black background, names MUST be drawn exactly as today (no protection); switching
  between backgrounds updates the names immediately.

### Key Entities

- **Home layout** (existing, saved): pages of cells, the dock's 4 slots and folders. Saved in portrait
  terms; this feature must not change what is saved when the user only rotates.
- **Landscape page view** (derived): for the current window, the grid's column count (4–6), 4 rows, and
  for each landscape page the portrait page it shows (and whether it is a 4-column continuation page);
  portrait cell k is landscape cell k (FR-006).
- **Folder preview** (derived): the folder's first apps in its preview tiles, each shown as a miniature of
  the app's icon.
- **Drag session** (existing, transient): the dragged item, its origin (cell, dock slot or folder
  position) and its current target; the origin is drawn empty while the session lasts.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On a 393 × 852 dp phone turned to landscape, the dock's apps are in one vertical column on
  the left (dock content only inside that start-edge column, none spread along the bottom edge), the
  dots are vertical between the
  dock and the grid, and the grid shows 4 rows; on windows of at least the width needed for 6 columns
  the grid shows exactly 6 columns, and it never shows more than 6 or fewer than 4.
- **SC-001a**: In landscape the page dots' diameter and spacing are within 1 dp of the portrait values
  on the same device (today's landscape dots are about 2.2 times larger).
- **SC-002**: In landscape, 100% of vertical page swipes past the paging threshold change the page in the
  swipe's direction, and 0% of horizontal swipes change the page.
- **SC-003**: After 10 rotations back and forth on a layout with at least 3 pages, a folder and a full
  dock, the saved layout is identical to the starting layout and every app and folder is visible exactly
  once in each orientation.
- **SC-004**: In 100% of folder icons shown in portrait and landscape, every occupied preview tile shows
  the app's icon artwork and no letter glyph is drawn.
- **SC-005**: In every frame of a drag from a page, the dock or a folder, the dragged item is drawn exactly
  once on screen (as the drag image), and after the drop or cancel it is drawn exactly once.
- **SC-006**: Home-screen scrolling and dragging in landscape stay as smooth as in portrait today (no more
  than 1 percentage point more janky frames, median of the scripted runs, than the portrait baseline of
  the release build on the reference emulator).
- **SC-007**: On the iOS 4 and iOS 6 backgrounds, for every name on a fully populated home page (portrait
  and landscape), the background directly around each name's letters (a ring 1–2 dp wide) is at least
  20% darker on average than in today's rendering of the same screen, and no pixel more than 4 dp from
  the letters differs from that rendering by more than 2 of 255 levels (Android 12 and later); on Black, names are drawn without protection (identical to
  today's names).

## Assumptions

- "Landscape" means the home window's safe area (minus system bars and cutout) is wider than it is tall; this covers phones turned sideways and
  wide windows such as tablets or split screen.
- The dock goes on the left edge as requested; in right-to-left languages it mirrors to the right edge
  (confirmed by the owner, Clarifications 2026-12-30).
- The landscape dock keeps 4 slots and the folder preview keeps its current tile arrangement (2 × 2 for
  small folders, 3 × 3 otherwise).
- The feature 012 divider and inner shadow are reused unchanged in look, only rotated to vertical; in
  portrait they stay horizontal.
- "Standard icon size and spacing" for the column count means the icon size and gaps the portrait grid
  uses on the same device; extra width beyond 6 columns becomes margin and gaps.
- Dragged items' empty origin shows no placeholder outline; feature 009's drop-target feedback stays as is.
- The home screen has no vertical swipe gesture today, so vertical paging in landscape takes nothing
  away; portrait gestures are unchanged.
- Feature 009 (drag reorder feedback) already asked for the dragged icon's original to vanish but was
  never implemented; User Story 3 delivers that part. 009's other behaviour (dwell swap, live reorder)
  stays with 009.
