# Feature Specification: iOS-Style App Grid Launcher

**Feature Branch**: `001-ios-style-launcher`

**Created**: 2026-12-09

**Status**: Draft

**Input**: User description: "An Android launcher that lays down app icons exactly as iOS does it. No widget support"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See installed apps in an iOS-shaped grid (Priority: P1)

A person sets this launcher as their home app and immediately sees their installed apps arranged the way an iPhone arranges them: a fixed four-column grid, filled left to right and top to bottom, with a four-slot dock pinned to the bottom of the screen. Every icon is the same size, evenly spaced, labelled underneath, and rounded into the same silhouette so the home screen looks uniform regardless of which apps are installed.

**Why this priority**: Without the grid itself there is no product. This is the entire promise of the feature: an iOS-looking home screen on Android.

**Independent Test**: Set the launcher as the home app on a phone-sized device with a known set of apps and compare a screenshot against a reference iPhone home screen. Verify the column/row counts, fill order, icon size, spacing, label style, and dock contents.

**Acceptance Scenarios**:

1. **Given** the launcher is the default home app and 28 apps are installed, **When** the home screen appears, **Then** the four dock slots hold the first four apps and the remaining 24 fill the grid left to right, top to bottom.
2. **Given** a home screen with empty grid positions at the bottom, **When** the user looks at the screen, **Then** icons stay anchored to the top-left and no empty cell appears between occupied cells.
3. **Given** any installed app, **When** its icon is shown on the home screen, **Then** it is rendered at the uniform icon size, masked to the iOS-style rounded silhouette, and its label is shown on a single line below it.

---

### User Story 2 - Move between home screen pages (Priority: P2)

A person with more apps than fit on one screen swipes horizontally to reach additional pages, with page-indicator dots showing where they are. The dock stays fixed at the bottom while pages move, exactly as on iOS.

**Why this priority**: Most people have more than 24 apps, so a single static page would be unusable. Paging is required for the feature to be usable day to day, but the grid alone still demonstrates the concept.

**Independent Test**: Install 30 apps so two pages are required, swipe through both, and confirm the dock and page dots behave consistently and that every app is reachable.

**Acceptance Scenarios**:

1. **Given** 30 installed apps, **When** the user opens the home screen, **Then** two grid pages exist and the page indicator shows the current page and total count.
2. **Given** multiple pages, **When** the user swipes left or right, **Then** the page changes and the dock contents remain unchanged and fully interactive.
3. **Given** the user is on the last page, **When** they swipe further, **Then** the launcher does not overscroll into a blank or duplicate page.

---

### User Story 3 - Arrange icons the way iOS does (Priority: P3)

A person long-presses an icon, drags it, and drops it into a specific cell. Icons land where they are dropped, gaps the user creates stay as gaps, and dropping an icon onto another icon creates a folder with an iOS-style mini-grid preview. Folders can be opened, renamed and deleted, and the dock can be rearranged by drag.

**Why this priority**: A grid that cannot be rearranged feels broken to anyone used to a home screen. It is independent of paging and can ship after the core layout is correct.

**Independent Test**: Drag icons between cells, into the dock, out of a folder, and onto each other; rename and delete a folder; verify positions, gaps and folder contents update as specified.

**Acceptance Scenarios**:

1. **Given** the user long-presses an icon and drags it to an empty cell, **When** they release, **Then** the icon occupies that cell and the cell it left becomes an empty gap.
2. **Given** the user drags an icon onto another icon, **When** they release, **Then** a folder is created containing both apps and both originals are removed from the page grid.
3. **Given** a folder on the home screen, **When** the user opens it, **Then** its apps are shown in a uniform mini-grid with its own name, and the home screen keeps a single cell for the folder.
4. **Given** an app in the dock, **When** the user drags it to a grid cell, **Then** the dock slot becomes empty and the app moves to the chosen cell.

---

### User Story 4 - Layout survives restarts and installs (Priority: P4)

A person arranges their home screen once. New apps appear at the end of the layout, and after a reboot, an update, or a screen-size change the arrangement looks the same as they left it.

**Why this priority**: Persistence is essential for trust but does not block demonstrating the layout. Any of the earlier stories deliver value without it.

**Independent Test**: Rearrange icons across pages and the dock, reboot the device, install and uninstall apps, then compare the layout before and after.

**Acceptance Scenarios**:

1. **Given** a customised layout, **When** the device reboots, **Then** page assignments, icon positions, dock contents, and folders are restored unchanged.
2. **Given** a layout with a free cell on the last page, **When** a new app is installed, **Then** it is placed in the first free cell after the last occupied position and never overwrites an existing icon.
3. **Given** an app is updated and reports a changed icon, **When** the home screen refreshes, **Then** the new icon is shown in the same cell without moving the app.
4. **Given** an app shown on a page, **When** it is uninstalled, **Then** it disappears and the icons after it shift up to fill the vacated cell, stopping at the next empty cell the user created deliberately.

---

### Edge Cases

- **Very long app names**: the label is truncated on a single line with an ellipsis and never overlaps a neighbouring icon.
- **Apps with no icon or a legacy icon**: a neutral placeholder silhouette is shown rather than a blank or cropped image.
- **Zero installed apps**: the launcher shows an empty grid page with the dock and dots, not an error screen.
- **More apps than any reasonable number of pages**: pages are created automatically as the layout grows, and the layout is never silently truncated.
- **Screen cutouts, rounded corners, and gesture areas**: the grid is inset so no icon or label is obscured by a notch, camera hole, or system gesture region.
- **Landscape, tablets, and foldables**: the grid keeps its iOS column and row counts and scales spacing proportionally rather than reflowing to a non-iOS layout.
- **Display or font size changed to largest setting**: labels remain single-line and icons keep uniform size; the grid does not overlap.
- **Work profile or secondary user apps**: they are shown as distinct entries with a visible marker and do not duplicate personal apps.
- **Dock already full**: dropping a fifth icon into the dock is rejected or displaces the existing occupant predictably, never leaving a broken slot.
- **Uninstalling the last app on a page**: the page is removed and the page indicator count updates.
- **App cannot be launched or is disabled**: tapping shows a non-blocking message instead of crashing or freezing the launcher.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The product MUST be selectable as the device's home app and MUST present the home screen instead of a stock launcher.
- **FR-002**: The home screen MUST lay out apps in a fixed grid of four columns and six rows plus a four-slot dock on phone-sized portrait screens, and MUST NOT reflow to a different column or row count on other screen shapes.
- **FR-003**: Icons MUST be placed left to right, top to bottom, anchored at the top-left of the grid, with no automatic gaps.
- **FR-004**: Every app icon MUST be rendered at one uniform size, aligned to its grid cell with equal horizontal and vertical spacing, and masked to the iOS-style rounded silhouette regardless of the source icon's shape.
- **FR-005**: Every app MUST display a single-line label beneath its icon, truncated with an ellipsis when it does not fit.
- **FR-006**: The launcher MUST support multiple home screen pages with horizontal swipe navigation and a page indicator showing the current page and total pages.
- **FR-007**: The dock MUST remain fixed and interactive while pages move, MUST contain at most four apps, and MUST NOT show labels.
- **FR-008**: The launcher MUST support long-press drag-and-drop rearrangement of icons between grid cells, between pages, and into or out of the dock.
- **FR-009**: A user-created empty cell MUST persist as an empty cell; the launcher MUST NOT automatically compact the grid after a manual move.
- **FR-010**: Dragging one icon onto another MUST create a folder, shown on the home screen as a single cell with a mini-grid preview, and opening it MUST show its apps in a uniform mini-grid.
- **FR-011**: Uninstalling an app MUST remove it from pages, dock, and folders, and MUST shift subsequent icons to close the vacated cell, unless the cell was explicitly left empty by the user.
- **FR-012**: The launcher MUST preserve page assignments, icon positions, dock contents, folder contents, and folder names across restarts, app updates, and configuration changes.
- **FR-013**: Newly installed apps MUST be placed in the first free cell after the last occupied position on the last page and MUST NOT displace an existing icon.
- **FR-014**: The launcher MUST present no widget capability whatsoever: no widget picker, no widget host area, no widget resize or placement gestures, and no way to add, preview, or configure a widget.
- **FR-015**: Long-pressing an icon MUST expose at least app information and uninstall actions without starting a drag.
- **FR-016**: Tapping an icon MUST launch its app, and a launch failure MUST show a non-blocking message while leaving the launcher responsive.
- **FR-017**: The grid MUST be inset from screen cutouts, rounded corners, and system gesture regions so no icon or label is obscured.
- **FR-018**: The launcher MUST represent apps from work profiles or secondary users as distinct entries with a visible marker.

### Key Entities *(include if feature involves data)*

- **Home Page**: One screen of the grid; ordered position among pages, a fixed set of grid cells, and an optional user-created empty-cell map.
- **App Entry**: A launchable installed app; identity, display label, icon, and work-profile/user ownership.
- **Grid Cell**: A position on a page identified by row and column, either occupied by an app entry, occupied by a folder, or empty.
- **Dock**: A fixed four-slot row pinned to the bottom, holding app entries or folders and shared across all pages.
- **Folder**: A named container holding multiple app entries, displayed as one home screen cell with a mini-grid preview and an internal mini-grid layout.
- **Layout Snapshot**: The persisted record of pages, cell assignments, dock slots, folder contents, and folder names needed to restore the home screen exactly.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On a standard phone-sized screen, 24 grid icons plus 4 dock icons are visible at once without scrolling or zooming.
- **SC-002**: A side-by-side comparison with a reference iPhone home screen shows icon size, icon spacing, and grid alignment within a visually imperceptible margin, judged "identical or nearly identical" by at least 9 of a panel of 10 iOS-familiar reviewers.
- **SC-003**: 100% of installed apps appear exactly once across pages, dock, and folders after any sequence of installs, uninstalls, moves, and reboots.
- **SC-004**: A restored layout matches the saved layout exactly, with zero moved, lost, or duplicated icons, after a device restart.
- **SC-005**: Swiping between pages responds in under 300 milliseconds with no visible stutter on mid-range hardware.
- **SC-006**: Tapping an icon brings its app to the foreground in under 1 second from a warm launcher state.
- **SC-007**: A capability audit of every reachable screen and gesture finds zero ways to add, place, resize, or configure a widget.
- **SC-008**: Users who have used an iPhone can recreate a familiar arrangement (move an icon, create a folder, remove an app) without instruction on their first attempt, in at least 90% of observed attempts.

## Assumptions

- The visual reference is a current iPhone in portrait orientation: four columns, six rows, a four-icon dock, page dots above the dock, and labels beneath icons. Spacing and icon proportions scale with screen size rather than switching to an iPad-style or landscape layout.
- "No widget support" means the launcher intentionally omits widgets and offers no workaround, including no widget stacking, no smart-stack, and no widget-based home screen of any kind.
- iOS's App Library and App Store-style curated pages are out of scope; all apps live on ordinary home screen pages and there is no separate app drawer. The user can reach every app by paging.
- Search is out of scope for this version; the feature is about icon layout, not discovery.
- The launcher shows only launchable installed apps that the platform exposes, and does not manage system settings, wallpapers beyond a plain background, or notification badges beyond what the platform provides.
- Icon artwork itself is not redrawn: existing app icons are masked and uniformly sized, not replaced.
- Folders are included because they are part of how iOS arranges icons, and they behave as described in the user stories.
- Text, date, or other home screen indicators are limited to what the platform requires; no custom clock or weather surfaces are added.
- The device is assumed to have standard Android app installation and uninstallation notifications available to the home app.
