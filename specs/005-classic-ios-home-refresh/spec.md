# Feature Specification: Classic iOS Home Screen Refresh

**Feature Branch**: `005-classic-ios-home-refresh`

**Created**: 2026-12-10

**Status**: Draft

**Input**: User description: "The vertical spacing between the grid apps shall be the same as the horizontal spacing between them. This applies also to the top padding. Reduce the font size of the app names, and adopt the same or a similar font than iOS 1 had. The grid icon size shall be increased as well. The dock shall be presented on an inclined glass panel as on iOS 5. The launcher background shall be changeable between black, the default iOS 6 background, the default iOS 4 background. When tapping an app icon, the app shall launch instantly and there shall be no delay due gesture detection work."

## Clarifications

### Session 2026-12-10

- Q: With equal spacing, four rows fill only part of a tall phone screen. Keep 4 rows, add rows, or center the grid? → A: Keep the 4 × 4 grid anchored at the top and leave the remaining space above the page dots empty, as on iPhone OS 1.
- Q: Where should the iOS 6 and iOS 4 wallpapers come from? → A: Use the original default wallpapers from the SniperGER/iOS-Wallpapers repository: `iPhone/3.5" @2x/iOS 6/Stills/100@2x~iphone.png` and `iPhone/3.5" @2x/iOS 4/Stills/100@2x~iphone.png`. Prefer a higher-resolution variant of the same image if the repository has one; otherwise upscale the linked files.
- Q: Where should the user go to change the launcher background? → A: Long-pressing an empty home-screen area opens a small menu with "Edit Home Screen" (enters edit mode, the previous direct behavior) and "Background".
- Q: Should app names show on one line (cut off with "…") or wrap onto two lines? → A: One line, truncated with an ellipsis, as on iPhone OS 1. The row gap is measured from the bottom of that single line.
- Q: Should dock apps show their names under the icons on the glass shelf? → A: Yes. As on iOS 5, each docked app shows its single-line name under the icon on the shelf, with the reflection drawn faintly beneath.
- Q (planning, 2026-12-10): Can equal row, column and top gaps hold in every orientation, and does "about 19%" make labels at least 10% smaller (SC-004)? → A: No on both counts. In short landscape windows, four rows at the full column gap need about 850 dp of height but only about 393 dp exist, so in landscape the row gap and top gap stay equal to each other and only the column gap is wider (Edge Cases, SC-003). 19% gives only a 4% reduction, so FR-007 now uses 18% (−10% at the reference size). See research.md §R2.
- Q (analysis, 2026-12-10): Do the edit-mode tap rule and the label ratio hold exactly? → A: Two corrections. Feature 001 says taps launch only outside edit mode, but the code launches in edit mode too, so this feature enforces "never launch in edit mode". The 18% ratio landed exactly on the 10% boundary, so it is set to 17.8% (−11%). On large tablets at the largest font scales, the icon now shrinks to keep equal gaps.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Instant App Launch on Tap (Priority: P1)

A person taps an app icon on a home page, in the dock, or inside an open folder, and the app starts opening the moment their finger lifts. There is no perceptible pause while the launcher works out whether the touch might become a long-press, swipe or drag.

**Why this priority**: Launching apps is the launcher's core job. Any delay after a tap makes the whole home screen feel sluggish, whatever it looks like.

**Independent Test**: Tap a range of app icons on home pages, in the dock and in an open folder, recording the screen at a high frame rate. Measure the time from finger lift to the first visible launch response, and check that swipes starting on icons still never launch apps.

**Acceptance Scenarios**:

1. **Given** an app icon on a home page, in the dock or in an open folder, **When** the user taps it and lifts their finger, **Then** the launch starts within one display frame of the finger lifting, with no added wait for other gestures.
2. **Given** a tap with slight natural finger drift within tap tolerance, **When** the finger lifts, **Then** the app launches just as instantly.
3. **Given** a horizontal swipe, a long-press, or a drag starting on an app icon, **When** the gesture is performed, **Then** the app does not launch, keeping the existing swipe-protection behavior from feature 004.

---

### User Story 2 - Evenly Spaced, Larger Grid with a Classic Font (Priority: P2)

A person looks at a home page and sees larger app icons laid out in an even grid. The vertical distance between icon rows equals the horizontal distance between icon columns, and the gap above the first row matches that spacing too. App names appear in a smaller typeface close to the one used on the original iPhone home screen.

**Why this priority**: Spacing, icon size and typography together define how the home screen looks at a glance. After launch speed, this is the most visible part of the classic iOS look.

**Independent Test**: Take screenshots of a full home page in portrait and landscape at standard and large font scales. Measure icon edges, gaps and label font size, and compare the label typeface against the reference.

**Acceptance Scenarios**:

1. **Given** a populated home page, **When** it is rendered, **Then** the vertical gap between the bottom of one icon row's single-line labels and the top of the next row's icons equals the horizontal gap between neighboring icons, within 1 pixel.
2. **Given** a populated home page, **When** it is rendered, **Then** the gap between the top of the usable screen area and the top of the first icon row equals that same gap, within 1 pixel.
3. **Given** the home grid and the dock, **When** they are rendered, **Then** grid and dock icons share one size, larger than before this feature, and grid columns still line up with the dock slots (feature 003).
4. **Given** any app label, **When** it is rendered, **Then** it uses a smaller font size than before this feature and a typeface matching, or closely resembling, the classic iPhone OS 1 home-screen typeface. Labels show on a single line, truncated with an ellipsis when too long, and stay white, centered and legible on every available background.
5. **Given** the largest supported system font scale or a short landscape window, **When** the grid is rendered, **Then** icons, labels, page dots and the dock never overlap or clip.

---

### User Story 3 - Inclined Glass Dock Shelf (Priority: P3)

A person sees the dock icons standing on a translucent glass shelf tilted back in perspective, like the dock of iOS 5. The shelf has a bright front edge and soft reflections of the docked icons, and each docked app's name appears under its icon.

**Why this priority**: The glass shelf is a signature visual of classic iOS. It is purely decorative, so it ranks below launch speed and grid layout.

**Independent Test**: Take screenshots of the dock with four apps, with fewer apps, and with empty slots, on each available background. Check the inclined shelf shape, front-edge highlight and icon reflections, and confirm dock taps and drags behave as before.

**Acceptance Scenarios**:

1. **Given** the home screen, **When** the dock is rendered, **Then** the docked icons sit on a translucent glass panel drawn as a shelf tilted away from the viewer: its back edge is narrower than its front edge, it spans the full screen width, and its front edge has a bright highlight.
2. **Given** apps in the dock, **When** the dock is rendered, **Then** each docked icon casts a faint, faded mirror reflection onto the shelf surface, and the app's name appears under it as a single white line (truncated with an ellipsis), legible over the shelf and reflection.
3. **Given** the glass shelf, **When** the user taps, long-presses or drags docked icons, or drops icons into the dock, **Then** all dock interactions work exactly as before, and the shelf never blocks touches.
4. **Given** any of the available backgrounds, **When** the dock is rendered, **Then** the shelf stays clearly visible and distinct from the background.

---

### User Story 4 - Choosable Classic Backgrounds (Priority: P4)

A person opens a background choice from the home screen and switches between plain black, the iOS 6 default wallpaper and the iOS 4 default wallpaper. The choice applies at once and is still in place after a restart.

**Why this priority**: Background choice is a personalization extra. It builds on the finished home layout and dock, but nothing else depends on it.

**Independent Test**: Choose each background in turn, confirm the home screen, dock shelf and labels render correctly on each, then restart the launcher and confirm the last choice persists.

**Acceptance Scenarios**:

1. **Given** a fresh install, **When** the home screen first appears, **Then** the background is black.
2. **Given** the home screen, **When** the user long-presses an empty area and picks "Background", **Then** they can choose between Black, iOS 6 and iOS 4, each with a preview.
3. **Given** a background is chosen, **When** the user confirms, **Then** the home screen, every home page and the area behind the dock show that background immediately.
4. **Given** a chosen background, **When** the launcher restarts or the device reboots, **Then** the same background is shown.
5. **Given** an image background, **When** pages are swiped or folders opened, **Then** the background stays fixed behind the pages, and folder overlays remain readable.

---

### Edge Cases

- **Taps during page settle**: A tap on an icon while a page swipe is still settling must not launch an app. A tap after the page has come to rest launches instantly.
- **Rapid double tap on an icon**: Only one launch is triggered.
- **Dismissing the empty-area menu**: Tapping outside the menu or pressing back closes it without entering edit mode or changing the background. In edit mode, a long-press on empty space does not open the menu.
- **Edit (jiggle) mode**: Tapping an icon in edit mode never launches it, as feature 001 already required. The instant-launch rule applies only outside edit mode.
- **Square spacing on tall or short screens**: On tall screens the 4 × 4 grid leaves empty space above the page dots. In portrait, equal spacing holds at every supported font scale. On large screens at the largest font scales, the icon shrinks to keep it. On short landscape windows, four rows spaced at the full column gap cannot fit (the column gap alone is far taller than the window allows). There the icon shrinks to fit, the row gap and top gap shrink together and stay equal to each other, and only the column gap stays wider. Grid-to-dock column alignment is kept.
- **Long app names**: Names never wrap. A name wider than the label area is cut off with an ellipsis on its single line. The full name stays available to screen readers.
- **Different screen sizes and aspect ratios**: Image backgrounds fill the whole screen without distortion, cropping instead of stretching.
- **Empty dock slots**: The glass shelf is still drawn at full width with no reflection and no name for empty slots.
- **Dock labels on short windows or large font scales**: Dock names must never be clipped by the bottom screen edge or system navigation area. The dock and its shelf move up as needed, and the dock icon size follows the grid icon size.
- **Right-to-left layouts**: The shelf, its reflections and the grid spacing mirror correctly.
- **Reduced motion**: The background and shelf are static and need no animation.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Tapping an app icon outside edit mode MUST start the app launch on finger lift, with no added delay to rule out long-press, double-tap, swipe or drag gestures.
- **FR-002**: Instant launch MUST NOT weaken feature 004: a gesture whose finger moves beyond tap tolerance, or that becomes a long-press or drag, MUST NOT launch the app.
- **FR-003**: The vertical gap between grid rows (from the bottom of a row's single-line label to the top of the next row's icons) MUST equal the horizontal gap between neighboring grid icons.
- **FR-004**: The gap from the top of the usable screen area to the top of the first icon row MUST equal the horizontal gap between neighboring grid icons.
- **FR-005**: The grid MUST keep its 4 × 4 page capacity, anchored at the top with the equal spacing from FR-003/FR-004. Any remaining height between the last row and the page dots MUST stay empty rather than being spread between rows.
- **FR-006**: Grid and dock icons MUST be larger than before this feature: at the reference phone width, each icon MUST be about 71% of the column width (the original iPhone ratio of a 57-point icon in an 80-point column), shrinking only when needed to avoid overlap on short windows or at large font scales.
- **FR-007**: App label font size MUST be smaller than before this feature: about 18% of the icon edge, close to the original iPhone's ratio of 11-point labels under 57-point icons, and at least 10% smaller than before at the reference phone size.
- **FR-008**: App labels MUST use a typeface matching, or closely resembling, the classic iPhone OS 1 home-screen typeface: a neo-grotesque sans-serif in bold weight. They MUST be a single line, truncated with an ellipsis when too long, white and centered, with a subtle dark shadow so they stay legible on image backgrounds.
- **FR-009**: The dock MUST be drawn as a translucent glass shelf tilted back in perspective across the full screen width, with a bright front-edge highlight, in the style of the iOS 5 dock.
- **FR-010**: Each app in the dock MUST show a faint, faded mirror reflection on the shelf surface and its name under the icon, using the same single-line, ellipsis-truncated label style as the grid. Folders in the dock show their folder name. Empty slots show no reflection and no name.
- **FR-011**: The glass shelf and reflections MUST be purely visual and MUST NOT change dock hit-testing, drag-and-drop, or column alignment with the grid.
- **FR-012**: Long-pressing an empty home-screen area (outside edit mode) MUST open a small menu with two entries: "Edit Home Screen", which enters edit mode as the long-press did before, and "Background". "Background" lets users choose from three options: Black (default), iOS 6 and iOS 4.
- **FR-013**: The iOS 6 and iOS 4 backgrounds MUST be the original default iPhone wallpapers of those releases, bundled with the launcher. They are sourced from the SniperGER/iOS-Wallpapers collection (the "100" still of each release), at the highest resolution of that same image the collection offers. If only the 640 × 960 version exists, it is upscaled so it fills current phone screens without visible pixelation.
- **FR-014**: The chosen background MUST apply immediately, stay fixed behind all home pages and the dock, fill the screen without distortion, and persist across launcher restarts and device reboots.
- **FR-015**: Existing behavior MUST continue without regression, including the 4 × 4 page capacity, grid-to-dock column alignment, full-bleed glossy icons, folders, layout persistence, paging, swipe-launch protection, and reduced-motion support.

### Key Entities *(include if feature involves data)*

- **Background Choice**: The user's chosen launcher background: Black, iOS 6 or iOS 4. It is persisted across restarts and defaults to Black.
- **Grid Spacing**: One shared gap value used between columns, between rows and above the first row, derived from the column width and icon size.
- **Dock Shelf**: The inclined translucent glass surface under the dock icons, with its front-edge highlight, per-icon reflections and app names.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In 100 recorded taps across home pages, dock and folders, the first visible launch response (the launch animation starting from the icon) appears within 16 ms of the finger lifting in at least 95% of taps, and within 33 ms in all of them.
- **SC-002**: In 100 swipes, long-presses and drags starting on icons, 0 apps are launched.
- **SC-003**: On every supported portrait screen size and font scale, the row gap, column gap and top gap of the grid differ by no more than 1 pixel. On short landscape windows, the row gap and top gap still match each other within 1 pixel, and nothing overlaps.
- **SC-004**: At the reference phone size, grid icons are at least 10% larger in edge length than before this feature, and label font size is at least 10% smaller.
- **SC-005**: In side-by-side comparisons with classic iPhone OS screenshots, reviewers identify the label typeface as matching or closely resembling the original.
- **SC-006**: The dock shelf, with its front highlight, reflections and app names, is visible in screenshots on all three backgrounds, and all existing dock interaction tests pass unchanged.
- **SC-007**: A background choice applies in under 1 second, and it is unchanged after 100% of restarts and reboots in testing.
- **SC-008**: All existing home-screen quality checks pass with zero regressions.

## Assumptions

- "Instant" means the launch starts on finger lift, the standard tap moment. Launching on finger-down was ruled out because it would break the swipe protection of feature 004.
- Label legibility on image backgrounds uses a subtle dark text shadow, as in classic iOS. On the black background the shadow is invisible and harmless.
- The bundled typeface is a freely licensable font that closely resembles Helvetica Bold, the iPhone OS 1 label font, since Helvetica itself cannot be bundled freely.
- The launcher has no separate settings screen, so the empty-area long-press menu is the single entry point for both edit mode and the background choice.
- The wallpapers are the default iPhone backgrounds of iOS 6 and iOS 4, taken from the repository the user named. The user accepts responsibility for using Apple's original artwork in this personal launcher.
- Image backgrounds are portrait artwork. In landscape they are cropped to fill the screen (center-weighted), never stretched.
- Folder icons on the grid follow the same larger icon size and spacing as app icons.
