# Feature Specification: Home Grid Polish, Zoom Launch and Folder Drag-Out

**Feature Branch**: `006-home-grid-polish`

**Created**: 2026-12-11

**Status**: Draft

**Input**: User description: "Let the app grid have 5 rows and 4 columns. Opening an app shall animate its first screen from the center of the app icon and scale to full size, as opposed to the current slide in animation. Currenty is not possible to move an app outside of a folder, whereas it is a standard functionality. The app icons shall include a thin border, liquid glass styled, in order to distinguish the icon boundaries better. The app icon shall have more elevation, as iOS 1 to 6 had, so that the app icons appear more like floating on the screen, especially when the launcher uses an image as background. When taping an app icon, the elevation and glass effect shall reduce enough so that a press effect can be noticed. The whole launcher shall include half more outer padding on the sides, slightly reducing the icon size of grid apps and dock apps. App names font size can be slightly reduced. The pager dots shall be slightly bigger and include a depth effect, and their interspacing shall be reduced a bit."

## Clarifications

### Session 2026-12-11

- Q: When an icon is pressed, should the new sinking effect be added to the existing dark overlay, or replace it? → A: Add it. The existing pressed darkening stays at full strength, and the sinking effect (smaller shadow, dimmer rim and gloss) comes on top.
- Q: When leaving an app, should it shrink back into its icon or keep the current return animation? → A: It shrinks back into the icon it was launched from. If that icon has moved, is gone or is not on the current page, the app fades out instead.
- Q: What should the thin glass rim around each icon look like? → A: A liquid-glass edge: a thin rim with bright highlights at the top-left and bottom-right corners, fainter along the other two sides, like light refracting through the edge of glass.
- Q: Should the page dots look like raised beads or pressed-in holes? → A: Raised beads: highlight at the top and a soft shadow below. The current page's dot is a bright white bead, and the others are dim translucent beads.
- Q: After opening an app from inside a folder and going home, should the folder still be open? → A: Yes. The folder stays open, and the app shrinks back into its own icon inside the folder.
- Q (analysis, 2026-12-11): Does a hold-and-move in a folder enter edit mode, what happens for apps the launcher did not open, and does ×1.5 hold in landscape? → A: Three corrections from checking the code. (1) On the home grid, hold-and-move drags without entering edit mode, so folders now do the same (FR-003). (2) Returns from apps the launcher did not open (for example from notifications) show no animation, since nothing is known about them (FR-011b). (3) In landscape the icon is capped by height, so the margin is ×1.5 only in portrait; landscape keeps the same added inset (FR-019, SC-005). Dropping a folder app on the dock also follows the home-grid rules exactly: empty slot → placed, docked app → new folder, docked folder → added (Edge Cases). Folder tiles have no gloss, so pressing one dims only its shadow and rim, and the previews inside a folder tile get no chrome (FR-014, Edge Cases).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Move an App Out of a Folder (Priority: P1)

A person opens a folder, holds an app and drags it out of the folder. The folder closes and the app can be dropped anywhere on the home pages or in the dock, as on iOS. The app is no longer in the folder.

**Why this priority**: Today an app placed in a folder can never leave it. This is a missing standard capability, not a cosmetic issue, and it traps users in their own layout.

**Independent Test**: Put three apps in a folder, drag one out onto a home page, one onto another page, and one into the dock. Check each lands where it was dropped, the folder updates, and the layout survives a restart.

**Acceptance Scenarios**:

1. **Given** an open folder in edit mode, **When** the user drags an app past the folder's edge, **Then** the folder closes, the app follows the finger over the home page, and dropping it on a free cell places it there and removes it from the folder.
2. **Given** an app dragged out of a folder, **When** it is dropped on an occupied cell, a page edge, the dock, or another app or folder, **Then** the same rules apply as for an app dragged from the home grid (shift, page change, dock placement, folder creation or merge).
3. **Given** an app dragged out of a folder, **When** the drag is cancelled or dropped where nothing can be placed, **Then** the app returns to its original place in the folder and nothing else changes.
4. **Given** an open folder outside edit mode, **When** the user holds an app and moves their finger, **Then** the drag-out starts directly, as a hold-and-move does on the home grid; holding and releasing opens the app's menu instead.
5. **Given** a folder whose last app is dragged out, **When** the drop completes, **Then** the empty folder is removed from the home screen.
6. **Given** a user who cannot drag (for example, using a screen reader), **When** they open an app's menu inside a folder, **Then** a "Remove from Folder" action moves the app to the first free home-page cell.

---

### User Story 2 - Zoom Launch from the Icon (Priority: P2)

A person taps an app icon and the app's first screen grows out of the centre of that icon until it fills the screen, instead of sliding in from the side. When they go back home, the app shrinks back into the same icon.

**Why this priority**: Launching happens dozens of times a day. A zoom from the icon ties the app visually to where it was tapped and is the signature launch feel of the classic iPhone.

**Independent Test**: Record the screen at a high frame rate while launching apps from the grid, the dock and an open folder, in each corner of the screen. Check the first frames show the app's screen small and centred on the tapped icon, growing to full screen.

**Acceptance Scenarios**:

1. **Given** an app icon on a home page, in the dock or in an open folder, **When** the user taps it, **Then** the app's first screen appears centred on the icon's centre at roughly icon size and scales up to fill the screen.
2. **Given** any launch, **When** the animation runs, **Then** no part of it slides in from a screen edge.
3. **Given** the system's "remove animations" setting is on, **When** an app is launched, **Then** the app opens without the zoom, following the system setting.
4. **Given** an app that cannot be launched, **When** the user taps it, **Then** no animation plays and the existing failure message appears.
5. **Given** an app launched from an icon, **When** the user goes back to the home screen (home gesture or button), **Then** the app's screen shrinks back toward that icon's centre and lands at the icon's size.
6. **Given** an app whose launching icon has since moved, been removed, or is not on the page now shown, **When** the user goes home, **Then** the app fades out instead of shrinking toward a wrong spot.
7. **Given** an app launched from inside an open folder, **When** the user goes back to the home screen, **Then** the same folder is shown open and the app shrinks back into its icon inside the folder.

---

### User Story 3 - Floating Glass-Edged Icons with a Visible Press (Priority: P3)

A person sees each app icon as a raised tile floating above the background, with a soft shadow beneath it like iOS 1 to 6 and a thin, glass-like rim marking its edge. When they touch an icon it visibly sinks: the shadow tightens and the rim and gloss dim, then it springs back on release.

**Why this priority**: Icon edges currently blur into image backgrounds. Depth and a clear rim make icons easier to tell apart, and a press effect confirms each touch. This is the main visual change but nothing else depends on it.

**Independent Test**: Take screenshots of grid, dock, folder icons and icons inside an open folder on black, iOS 6 and iOS 4 backgrounds, with and without a finger held on an icon. Compare edges, shadows and the pressed look against the unpressed look.

**Acceptance Scenarios**:

1. **Given** any app or folder icon, **When** it is rendered, **Then** it has a thin, light, semi-transparent rim following its rounded shape, with bright highlights at the top-left and bottom-right corners and fainter top-right and bottom-left sides, like light refracting through the edge of glass.
2. **Given** any app or folder icon, **When** it is rendered, **Then** it casts a soft dark shadow, offset downward and visible beyond its bottom edge, so it reads as floating above the background, on both black and image backgrounds.
3. **Given** a finger resting on an icon, **When** the press is registered, **Then** the shadow shrinks and the rim and gloss dim noticeably, together with the existing pressed darkening, so the icon looks pushed down.
4. **Given** a pressed icon, **When** the finger lifts, moves away, or the touch becomes a swipe, **Then** the icon returns to its raised look within a short, smooth transition.
5. **Given** an icon being dragged in edit mode, **When** it follows the finger, **Then** it keeps the raised look of the existing drag ghost, and the rim and shadow never get clipped by neighbouring cells.

---

### User Story 4 - Five-Row Grid with Wider Margins (Priority: P4)

A person sees each home page hold five rows of four apps. The whole home screen has wider margins at the left and right edges, so icons in the grid and the dock are slightly smaller, and app names use a slightly smaller font.

**Why this priority**: Five rows make better use of tall phone screens and hold 20 apps per page instead of 16. Margins and font size are fine-tuning that go with the new grid.

**Independent Test**: Take screenshots of full home pages in portrait and landscape at standard and largest font scales, before and after the update with the same layout. Measure margins, icon edges, gaps and label font size, and check existing app positions are kept.

**Acceptance Scenarios**:

1. **Given** a home page, **When** it is rendered, **Then** it shows a grid of 5 rows and 4 columns, holding up to 20 items.
2. **Given** an existing layout from before this update, **When** the launcher starts after the update, **Then** every app and folder keeps its row, column and page, and the new fifth row of each page starts empty.
3. **Given** the home grid and the dock, **When** they are rendered, **Then** the distance from each side screen edge to the nearest icon edge is 1.5 times what it was before this feature, grid and dock icons share one size that is slightly smaller than before, and grid columns still line up with the dock slots.
4. **Given** the home grid in portrait, **When** it is rendered, **Then** the row gap, the gap above the first row and the gap between columns stay equal, as feature 005 required.
5. **Given** any app label, **When** it is rendered, **Then** its font size is slightly smaller than before relative to its icon, and labels remain single-line, white, centred and legible.
6. **Given** the largest supported font scale or a short landscape window, **When** the grid is rendered, **Then** five rows, the page dots and the dock never overlap or clip.

---

### User Story 5 - Larger Page Dots with Depth (Priority: P5)

A person sees slightly larger page dots, set a little closer together, each looking like a small raised bead rather than a flat circle.

**Why this priority**: Purely visual polish that completes the classic look.

**Independent Test**: Take screenshots of the dots with 2, 5 and the largest supported number of pages, on each background, and measure dot size and spacing.

**Acceptance Scenarios**:

1. **Given** more than one home page, **When** the dots are rendered, **Then** each dot is about 25% larger in diameter than before, and the gap between neighbouring dots is about 20% smaller than before.
2. **Given** the dots, **When** they are rendered, **Then** each dot reads as a small raised bead, with a highlight at its top and a soft shadow below it. The current page's dot is a bright white bead, and the other dots are dim translucent beads.
3. **Given** many pages, **When** the dots would overflow the screen width, **Then** they still compact to fit, as before.

---

### Edge Cases

- **Dragging out of a full page**: If the target page has no free cell, the same overflow rule as for home-grid drags applies; the app is never lost.
- **Folder drag-out to the dock**: The home-grid rules apply: on an empty slot the app is placed, on a docked app a new folder is made, and on a docked folder the app is added. A full dock therefore never loses or swaps anything.
- **Dragging out to a page that does not exist yet**: Dragging past the last page edge creates a new page, as for home-grid drags.
- **Launch from icons near screen edges or in the dock**: The zoom still starts at the icon's centre, even when that point is close to an edge.
- **Returning to a folder that changed**: If the app's folder was deleted, or the app was removed from it while away, the launcher shows the home page without the folder open and the app fades out (FR-011b).
- **Launching an app that is already running**: The zoom still starts from the icon, even if the app returns to a screen other than its first one.
- **Apps or systems that override launch animations**: Where the device or the launched app imposes its own animation and the launcher cannot override it, the system animation is accepted.
- **Shadows at screen and dock edges**: Icon shadows in the outermost columns and in the dock must stay within the widened margins and must not be cut off.
- **Shadow under labels**: The icon shadow must not make the label underneath less legible.
- **Press on folder icons**: Folder icons show the same press effect as app icons, except that folder tiles have no gloss to dim. The small app previews inside a folder tile get no rim or shadow of their own.
- **Placeholder icons**: Icons still loading show the same rim and shadow, so the grid does not shift once they load.
- **Reduced motion**: The press transition shortens to an instant change. The zoom launch follows the system animation setting.
- **Right-to-left layouts**: Margins and drag-out behaviour mirror correctly. Lighting does not mirror: icon shadows still fall downward, and the rim and dot highlights keep the same positions.
- **Rows on short windows**: In short landscape windows, five rows plus dots and dock may not fit at full spacing. Icons shrink and the row gap and top gap shrink together, as in feature 005.

## Requirements *(mandatory)*

### Functional Requirements

**Folders**

- **FR-001**: In edit mode, users MUST be able to drag an app from an open folder past the folder's edge. Once the app leaves the folder area, the folder MUST close and the drag MUST continue over the home pages.
- **FR-002**: An app dragged out of a folder MUST follow the same drop rules as an app dragged from the home grid: free cell, occupied cell, page edges, dock, dropping onto another app to create a folder, and dropping onto a folder to add it.
- **FR-003**: A hold-and-move on an app inside an open folder MUST start the drag-out directly, with or without edit mode, exactly as a hold-and-move does on the home grid. A hold-and-release MUST open the app's menu.
- **FR-004**: A cancelled or invalid drop MUST return the app to its original position in the folder with no other layout change.
- **FR-005**: A folder left with no apps MUST be removed. A folder with one or more apps MUST stay.
- **FR-006**: The menu of an app inside a folder MUST offer "Remove from Folder", which moves the app to the first free cell of the home pages (adding a page if none is free).
- **FR-007**: Every change made by moving apps out of folders MUST persist across launcher restarts and device reboots.

**Launch animation**

- **FR-008**: Launching an app from a home page, the dock or an open folder MUST show the app's first screen starting at about the size of the tapped icon, centred on the icon's centre, and scaling up to full screen.
- **FR-009**: The launch MUST NOT use a slide-in from a screen edge where the launcher can control the animation.
- **FR-010**: The zoom launch MUST NOT add delay before the launch starts: feature 005's instant-launch rule still applies.
- **FR-011**: When the system's animation setting is off, the launch and return MUST follow it.
- **FR-011a**: Going back to the home screen from an app launched by the launcher MUST shrink the app's screen back into the icon it was launched from (the reverse of FR-008), on whichever page currently shows that icon.
- **FR-011b**: If that icon is no longer at its launch position, has been removed, or is not on the page shown on return, the app MUST fade out instead. Apps not launched from the launcher (for example from notifications) show no launcher animation on return.
- **FR-011c**: An app launched from inside an open folder MUST leave that folder open. On return, the folder MUST still be shown open and the app MUST shrink back into its icon inside the folder.

**Icon look and press effect**

- **FR-012**: Every app icon and folder icon (home grid, dock, open folder, drag ghost, placeholders) MUST have a thin rim in a liquid-glass style: light, semi-transparent and following the icon's rounded outline. It MUST be brightest at the top-left and bottom-right corners and faintest at the top-right and bottom-left, like light refracting through the edge of glass. Under right-to-left layouts the highlight positions stay the same, since they come from the light source. It MUST be about 1 dp wide at the reference phone size, scaling with the icon.
- **FR-013**: Every such icon MUST cast a soft, dark drop shadow offset downward, clearly visible on both black and image backgrounds, giving the raised, floating look of iOS 1 to 6 icons. The shadow MUST be stronger than any shadow icons have before this feature.
- **FR-014**: While an icon is pressed, its shadow MUST shrink (less offset and less spread) and its rim and gloss (where the tile has one) MUST dim, in addition to the existing pressed darkening, which keeps its current strength, so the press is clearly visible. The change MUST appear as soon as the press is registered.
- **FR-015**: On release, cancellation or when the touch turns into a swipe, long-press or drag, the icon MUST return to its raised look with a short, smooth transition (instant under reduced motion).
- **FR-016**: Rim and shadow MUST be purely visual: they MUST NOT change touch targets, drag-and-drop, or grid-to-dock alignment.

**Grid, margins and labels**

- **FR-017**: Each home page MUST be a grid of 5 rows by 4 columns, holding up to 20 items.
- **FR-018**: Existing layouts MUST keep every item's page, row and column. The new fifth row starts empty, and no items are moved or reflowed automatically.
- **FR-019**: The distance from each side screen edge to the nearest grid icon edge, and to the nearest dock icon edge, MUST be 1.5 times its value before this feature (within 1 pixel) in portrait. In landscape, where the icon is capped by height, the same added side inset applies.
- **FR-020**: Grid and dock icons MUST keep one shared size, reduced only as much as the wider margins require. Grid columns MUST stay aligned with the dock slots.
- **FR-021**: In portrait, the row gap, the gap above the first row and the gap between columns MUST stay equal (feature 005), with five rows. Any height left between the fifth row and the page dots stays empty.
- **FR-022**: App label font size MUST be reduced by about 8% relative to its icon (from about 17.8% to about 16.4% of the icon edge). Labels stay single-line, ellipsis-truncated, white, centred and shadowed.

**Page dots**

- **FR-023**: Page dots MUST be about 25% larger in diameter than before, and the gap between neighbouring dots MUST be about 20% smaller than before.
- **FR-024**: Each dot MUST look like a small raised bead, with a highlight on its upper part and a soft shadow falling below it. The current page's dot MUST be a bright white bead, and the other dots dim, translucent beads of the same shape, so the current page stays clearly distinguishable.
- **FR-025**: When many pages exist, dots MUST still compact to fit the screen width.

**General**

- **FR-026**: Existing behaviour MUST continue without regression: instant launch, swipe-launch protection, glossy full-bleed icons, the glass dock shelf, backgrounds, folders, paging, persistence, accessibility labels and reduced-motion support.

### Key Entities *(include if feature involves data)*

- **Home Page**: A 5 × 4 grid of cells (previously 4 × 4). Each cell holds an app, a folder or nothing. Stored layouts from the 4 × 4 grid map onto the first four rows unchanged.
- **Folder**: A named group of apps. Apps can now leave it; it is removed when it becomes empty.
- **Icon Appearance**: The rim, shadow and gloss of an icon, with a raised state and a pressed state.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Users can move an app from a folder to a chosen home-page cell in a single drag, in under 5 seconds from opening the folder.
- **SC-002**: In 50 drag-outs to cells, pages, the dock and other folders, 100% of apps end where they were dropped and 0 apps are lost or duplicated, including after a restart.
- **SC-003**: In high-frame-rate recordings of 30 launches from the grid, the dock and folders, the first animation frame is centred on the tapped icon's centre (within one icon's width) in 100% of launches where the device allows a custom launch animation, and no launch slides in from an edge.
- **SC-003a**: In 30 recorded returns to the home screen, the app visibly shrinks into its launching icon whenever that icon is still in place on the shown page, and fades out otherwise.
- **SC-004**: After the update, 100% of existing apps and folders appear at the same page, row and column as before, and each page shows 5 rows.
- **SC-005**: At the reference phone size in portrait, the side margins measure 1.5 times their earlier value within 1 pixel, grid and dock icons are the same size and smaller than before, and the label font is 6–10% smaller relative to the icon than before.
- **SC-006**: In side-by-side screenshots on the iOS 6 and iOS 4 backgrounds, reviewers can tell where each icon's edge is for 100% of icons, and judge the icons as raised above the background.
- **SC-007**: In screenshots taken with a finger held on an icon, reviewers can tell which icon is pressed in 100% of cases, without seeing the finger.
- **SC-008**: Page dots measure about 25% larger and their gaps about 20% smaller than before (each within 5 percentage points), and reviewers describe the dots as three-dimensional.
- **SC-009**: All existing home-screen quality checks pass with zero regressions, adjusted only for the new grid size and measurements.

## Assumptions

- "Half more outer padding" means the side margins become 1.5 times their current width. It applies to the home grid and the dock alike, so columns stay aligned. Top and bottom spacing follow the existing equal-gap rule.
- "Slightly reduced" label font size means about an 8% reduction relative to the icon. Combined with the smaller icon, labels end up roughly 12% smaller in absolute terms.
- "Slightly bigger" dots means about 25% larger, and "reduced a bit" spacing means about 20% smaller.
- "Liquid glass" describes the look of the rim (a thin, light, translucent glass edge with highlights on opposite corners), not a full translucent or blurring icon. Icons keep their full-bleed glossy artwork from feature 003.
- The new press effect adds to the existing pressed darkening from feature 005, which keeps its current strength (confirmed in Clarifications).
- The rim, shadow and press effect also apply to folder icons, dock icons and icons inside open folders, for a consistent home screen.
- The launcher already asks the system to scale the app up from the tapped icon, yet a slide-in is seen on the device. The fix is to make the zoom actually visible. Where a device or an app forces its own animation and the launcher cannot override it, that is accepted (see SC-003).
- Both opening and returning change: the app zooms out of its icon and shrinks back into it (confirmed in Clarifications). Where the device forces its own return animation and the launcher cannot override it, that is accepted, as for launch.
- Dragging out of a folder is the main way to move an app out, as on iOS. "Remove from Folder" in the app's menu is an accessible alternative.
- Following iOS 4 to 6, a folder holding a single app stays a folder; only empty folders are removed.
- With five rows, equal spacing still fits in portrait on current phone sizes; the short-window rule from feature 005 covers landscape and extreme font scales.
- Folder contents keep their current 3 × 3 grid; only home pages change to 5 × 4.
