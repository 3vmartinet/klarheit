# Feature Specification: Spacious Black Home Grid

**Feature Branch**: `002-spacious-dark-grid`

**Created**: 2026-12-10

**Status**: Draft

**Input**: User description: "Reduce the current column and row count by 1, so that there can be more spacing between app icons. Allow 2 lines of app name, horizontally centered aligned. Leave enough spacing between the app name and the next row of icons. Make the background black, app names turn then white."

## Clarifications

### Session 2026-12-10

- Q: When the specification says "exactly 15 apps" fits on one page and "exactly 16 apps" creates a second page, does that count apps in the grid only (excluding the 4 dock apps), or total installed apps on the device? → A: Grid apps only, on a 4 × 4 grid (16 grid apps max per page; the 17th grid app starts page 2), with 4 dock apps populated in order on initial setup using the user's defaults if available: telephone, SMS, web browser, and music player.
- Q: Since the grid keeps 4 columns (changing from 4 × 6 to 4 × 4), should icons shrink slightly so horizontal gaps between icons also widen by at least 25%, or should icons keep their current size with extra spacing added vertically? → A: Keep the current icon size; keep horizontal spacing as-is and gain extra spacing vertically between the 4 rows.
- Q: On initial setup, if one of the four default dock categories (telephone, SMS, web browser, music player) has no system default app set—or no matching app installed—what should appear in that dock slot? → A: Use the user's system default app first, then any installed app matching that category; fill any still-empty dock slot with the next available installed app.
- Q: When migrating a saved 4 × 6 layout to the new 4 × 4 (16-cell) pages, how should unpinned empty space and old page breaks be handled? → A: No migration from 4 × 6 is needed because the app has not been released yet.
- Q: When a user opens a folder on the home screen, should the open folder view keep its current system-themed card and one-line app names, or also switch to a black background with white two-line names? → A: Keep the open folder popup on the existing system theme and one-line app labels; only the folder icon on the home grid gets two-line white labels.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - A roomier grid with fewer icons per page (Priority: P1)

A person opens the home screen and sees a sparser grid than before: four columns by four rows instead of four by six. Each icon now has noticeably more breathing room, while the dock, fill order and paging continue to work as before. A page holds 16 grid apps instead of 24, so more pages are needed for the same set of apps.

**Why this priority**: This is the core of the request. Without the sparser grid there is no feature to demonstrate, and the extra spacing is what makes the screen feel less cramped.

**Independent Test**: Set the launcher as the home app with a known set of apps, take a screenshot, and count the grid. Confirm exactly four columns and four rows, confirm the clear vertical space between rows is visibly larger than the previous four-by-six screen, and confirm a second page appears once more than 16 grid apps exist.

**Acceptance Scenarios**:

1. **Given** the launcher is the default home app and more than 16 grid apps are installed, **When** the home screen appears, **Then** the grid shows exactly 4 columns and 4 rows, with at most 16 grid apps on the page and the 4 dock slots filled at the bottom (defaulting in order to the user's telephone, SMS, web browser and music player apps when available).
2. **Given** icons in the 4 × 4 grid, **When** the screen is compared with the previous 4 × 6 grid, **Then** the icons keep the same horizontal size and equal horizontal gaps while the vertical spacing between rows is noticeably larger.
3. **Given** more grid apps than fit on one page, **When** the user swipes, **Then** each additional page also holds 16 grid apps, the page indicator reports the new page total, and the dock stays fixed.
4. **Given** the launcher is used in landscape or on a short window, **When** the home screen appears, **Then** all four rows still fit above the page indicator and dock without overlapping them.

---

### User Story 2 - Two-line centered app names with room to breathe (Priority: P2)

A person whose apps have long names sees those names wrap onto two lines, centered under the icon, instead of being cut off after one line. A name that still does not fit is shortened on the second line. The label never crowds the next row of icons.

**Why this priority**: The extra grid spacing only pays off if labels can use it. Two-line names remove most truncation, but the grid remains usable with one-line names, so this follows the grid change.

**Independent Test**: Install apps whose names are too long for one line, take a screenshot, and verify that each name uses at most two centered lines, that a third line never appears, and that no label touches the icons below it.

**Acceptance Scenarios**:

1. **Given** an app name that does not fit on one line but fits within two, **When** the icon is drawn, **Then** the name is shown on two lines, each horizontally centered under the icon.
2. **Given** an app name that is too long for two lines, **When** the icon is drawn, **Then** the second line is shortened with an ellipsis and no third line is rendered.
3. **Given** an app name that fits on one line, **When** the icon is drawn, **Then** it stays on a single centered line and is not forced onto two.
4. **Given** any cell whose label uses two lines, **When** the next row of icons is drawn, **Then** there is clear, visible space between the bottom of the label and the top of the icons below, with no overlap at any supported screen size.
5. **Given** the largest supported system font scale, **When** labels wrap to two lines, **Then** the separation from the next row is still preserved.

---

### User Story 3 - Always-black home screen with white names (Priority: P3)

A person opens the home screen in any system theme and always sees a black background with white app names, with the labels staying crisp and legible.

**Why this priority**: The colour change is independent of layout and can ship after it, but it completes the requested look and makes the icons and names the only content on screen.

**Independent Test**: Switch the system between light and dark mode, open the home screen each time, and sample the background and label pixels from screenshots.

**Acceptance Scenarios**:

1. **Given** the system is in light mode, **When** the home screen appears, **Then** the background is black and every app name is white.
2. **Given** the system is in dark mode, **When** the home screen appears, **Then** the background is black and every app name is white.
3. **Given** the black home background, **When** labels are shown over it, **Then** the text remains legible with strong contrast and is not dimmed or tinted.
4. **Given** the home screen is black, **When** it is displayed edge to edge, **Then** the system status and navigation bar content stays legible against it.

---

### User Story 4 - 4 × 4 arrangements persist cleanly (Priority: P4)

A person who arranges icons, folders, pinned gaps and dock apps on the 4 × 4 home screen reboots or installs/uninstalls apps and finds every item still there in the same order across 16-cell pages. No migration from previous 4 × 6 layouts is needed because the app has not been released yet.

**Why this priority**: Layout persistence across reboots and installs/uninstalls is essential for daily trust, while legacy 4 × 6 migration is out of scope for an unreleased build.

**Independent Test**: Arrange a 100-app 4 × 4 layout with 16-cell pages, pinned gaps, folders and dock apps, reboot or reconcile an install/uninstall, and verify every app, folder, gap and dock slot stays intact.

**Acceptance Scenarios**:

1. **Given** a saved 4 × 4 layout of 100 apps, **When** the launcher restarts, **Then** all 100 apps appear exactly once in their saved 16-cell pages and the 4 dock apps remain in the dock.
2. **Given** a saved 4 × 4 layout with pinned gaps and folders, **When** the launcher restarts, **Then** those gaps, folders and folder contents are preserved.
3. **Given** a saved 4 × 4 layout, **When** an app is installed or uninstalled, **Then** the arrangement stays stable: installs append after the last occupied position on 16-cell pages and uninstalls keep the relative order of the remaining apps.

---

### Edge Cases

- **Names longer than two lines**: the second line ellipsises; the cell height and the following rows do not move or overlap.
- **Names without spaces or in scripts that wrap differently** (for example CJK or RTL scripts): wrapping still produces at most two centered lines and preserves the separation from the next row.
- **Exactly 16 grid apps**: one page, no empty second page.
- **Exactly 17 grid apps**: a second page exists and holds one grid app, with the indicator showing two pages.
- **Very short landscape window**: the grid may shrink icons and spacing, but all four rows remain visible, labels stay within two lines, and nothing overlaps the page indicator or dock.
- **Large accessibility font scale**: labels gain no more than two lines and remain separated from the next row.
- **Folder on the grid**: a folder counts as one grid item and its name follows the same two-line, white, centered rules as an app name.
- **Dock**: stays at four fixed slots and is unaffected by the grid or label changes.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The home grid MUST show exactly 4 columns and 4 rows (16 cells per page), updated from the previous 4 × 6 grid.
- **FR-002**: Grid apps MUST fill cells left to right, then top to bottom, and MUST stay anchored to the top of the grid when the last row is partly empty.
- **FR-003**: The four-slot dock MUST remain fixed at the bottom, excluded from grid page capacity; on initial setup without a saved layout, its four slots MUST be populated in order using the user's system default app for telephone, SMS, web browser, and music player if available, otherwise a matching installed app for that category, and filling any remaining empty dock slot with the next available installed app.
- **FR-004**: Icons MUST remain uniformly sized at their current physical size on reference screens, evenly spaced and horizontally centered within the page, with larger clear vertical spacing between rows than the previous 4 × 6 grid produced at the same screen size.
- **FR-005**: App names MUST be allowed to wrap onto at most two lines, horizontally centered under their icon.
- **FR-006**: A name that does not fit within two lines MUST be shortened with an ellipsis on the second line; a third line MUST NOT be rendered.
- **FR-007**: The vertical layout MUST reserve enough room below every label for a visible gap before the next row of icons, including when the label uses two lines and when the largest supported system font scale is active.
- **FR-008**: The home screen background MUST be black in both system light and dark modes.
- **FR-009**: App names on the home screen MUST be white in both system light and dark modes.
- **FR-010**: Black background and white names MUST remain legible: the label-to-background contrast ratio MUST be at least 4.5:1.
- **FR-011**: System status and navigation bar content MUST remain legible over the black home screen.
- **FR-012**: Paging MUST reflect the new page capacity: the number of pages and the page indicator MUST be derived from 16 grid apps per page, and the dock MUST NOT paginate.
- **FR-013**: All existing home-screen interactions — tap to launch, long-press menu, drag, drop, pin gaps, folders, dock rearrangement and reduced-motion behaviour — MUST continue to work with the new grid.
- **FR-014**: Layout persistence MUST store and restore 16-cell pages, pinned gaps, folders and dock assignments without losing, duplicating or reordering any item; migrating legacy 4 × 6 saved layouts is out of scope because the app has not been released yet.
- **FR-015**: A folder MUST count as one grid item and its name on the home grid MUST follow the same two-line, centered, white label rules as an app name, while the open folder popup MUST keep the existing system theme and one-line app labels.
- **FR-016**: The grid MUST remain fully usable on every supported screen size and orientation, with no icon, label, page indicator or dock element overlapping another.

### Key Entities *(include if feature involves data)*

- **Home page**: An ordered collection of up to 16 grid cells. Pages are ordered left to right and counted by the page indicator; the dock is not a page.
- **Grid cell**: One slot in the 4 × 4 grid, holding either an app, a folder or a deliberate gap. Its visual footprint is one icon plus a label area of up to two centered lines.
- **Icon label**: The app or folder name shown under a grid item: up to two centered lines, white, ellipsised beyond two lines, with reserved clearance below it.
- **Dock**: The fixed four-slot strip at the bottom of the screen, shared across all pages; on initial setup, slots default in order to the user's default (or matching installed) telephone, SMS, web browser, and music player apps, with any remaining empty slots filled from the next available installed apps.
- **Saved layout**: The persisted record of 16-cell pages, cell contents, pinned gaps, folders and dock assignments that must persist across reboots and installs/uninstalls (no legacy 4 × 6 migration required).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On a reference phone-sized screen, every home page shows exactly 4 columns and 4 rows — 16 cells, no more and no fewer.
- **SC-002**: On reference portrait screen sizes, icons keep their existing physical size and equal horizontal spacing while the vertical row pitch is at least 25% larger than in the previous 4 × 6 grid.
- **SC-003**: 100% of app names that fit within two lines are displayed in full on two centered lines, and no name ever renders a third line.
- **SC-004**: For every cell whose label uses two lines, the clear vertical distance from the lowest glyph to the top of the next row's icon is at least 10% of the icon height at the reference screen size, and greater than zero at every supported size and font scale.
- **SC-005**: Home background pixels sample as pure black and label pixels as pure white in both system themes.
- **SC-006**: The contrast ratio between app names and the home background is at least 4.5:1.
- **SC-007**: A saved 100-app 4 × 4 layout persists across a reboot with 0 apps lost, 0 duplicated and 0 reordered relative to each other.
- **SC-008**: The full existing acceptance suite — paging, tap launch, drag, folders, dock, persistence and reduced motion — passes with no regressions.
- **SC-009**: A user can reach any installed app in at most the number of pages implied by 16 grid apps per page, with the page indicator always matching the actual page count.

## Assumptions

- The grid is updated from the existing 4-column × 6-row grid to 4 columns × 4 rows (16 cells per page).
- "Black" means pure black (#000000), and "white" means pure white (#FFFFFF); the change applies to the home screen surface, not to open folder popups, context menus, dialogs or settings screens.
- The dock keeps its four slots and is out of scope for the spacing change.
- A tablet or landscape window keeps the same 4 × 4 shape; icons and spacing may shrink to fit rather than adding columns or rows.
- Label font size stays close to the current design; the extra room comes from fewer cells and reserved label height, not from enlarging text.
- The app has not been released yet, so migration from previous 4 × 6 saved layouts is out of scope and fresh 4 × 4 layouts are persisted directly.
- The home screen may span more pages than before for the same apps; the page indicator and swipe behaviour already exist and only their page count changes.
- Existing reduced-motion, accessibility and launch behaviours remain requirements and are not redefined by this feature.
