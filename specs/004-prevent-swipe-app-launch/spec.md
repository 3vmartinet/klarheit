# Feature Specification: Prevent Accidental App Launch During Page Swipes

**Feature Branch**: `004-prevent-swipe-app-launch`

**Created**: 2026-12-10

**Status**: Draft

**Input**: User description: "Swiping between the launcher pages shall not accidentally launch an app if the swipe event originated from an app icon"

## Clarifications

### Session 2026-12-10

- Q: When a user swipes horizontally starting on a docked app icon, should the home screen pages also turn or stay on the current page? → A: Prevent the docked app from launching and also scroll the home screen to the next or previous page.
- Q: If a finger moves beyond normal tap tolerance before the long-press hold duration completes, should the launcher also cancel the pending long-press and icon-reposition gesture? → A: Yes — once the finger moves beyond tap tolerance before the hold duration completes, cancel both the tap and any pending long-press or icon-reposition gesture.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Swiping Between Pages Starting on an App Icon (Priority: P1)

A person on the home screen places their finger directly on an app icon or folder icon and swipes horizontally to move to an adjacent home screen page. The launcher smoothly transitions to the next or previous page without launching the app or opening the folder where the gesture started.

**Why this priority**: Preventing unintended app launches during normal page navigation is the core problem requested by the user. When every icon occupies a large portion of the grid, users naturally start page swipes on top of icons, so getting this gesture right is essential for basic launcher usability.

**Independent Test**: Populate multiple home screen pages with apps and folders, swipe horizontally left and right starting directly on top of an app icon and on top of a folder icon (using slow drags, normal swipes, and quick flicks), and verify that the active page changes while zero apps launch and zero folders open.

**Acceptance Scenarios**:

1. **Given** a home screen with multiple pages populated with app icons, **When** the user places a finger on an app icon and swipes horizontally toward the next or previous page, **Then** the launcher switches to the target page and does not launch that app.
2. **Given** a home screen page containing a folder icon, **When** the user starts a horizontal page swipe on the folder icon, **Then** the launcher switches pages and does not open the folder.
3. **Given** a fast horizontal flick gesture starting on an app icon, **When** the finger lifts quickly after moving across the screen, **Then** the launcher advances to the adjacent page without triggering the app's tap action.
4. **Given** a home screen in right-to-left (RTL) layout direction, **When** the user swipes horizontally in either direction starting from an app icon, **Then** page navigation behaves consistently without launching the app.

---

### User Story 2 - Intentional App and Folder Taps Remain Reliable (Priority: P2)

A person intentionally taps an app icon or folder icon to open it—including quick everyday taps where the finger shifts slightly while pressing—and the app launches or the folder opens immediately and reliably.

**Why this priority**: Fixing swipe suppression must not make normal app launching feel sluggish or overly strict. Users expect an immediate tap response unless their finger actually moves into a swipe or scroll gesture.

**Independent Test**: Tap a variety of app icons and folder icons across home pages, the dock, and inside open folders—both completely stationary taps and taps with slight natural finger drift—and confirm every intentional tap opens the expected app or folder on the first try.

**Acceptance Scenarios**:

1. **Given** an app icon on a home page, in the dock, or inside an open folder, **When** the user performs a brief stationary tap on it, **Then** the app launches immediately on release.
2. **Given** an intentional tap where the user's finger drifts slightly within normal tap movement tolerance before lifting, **When** the finger lifts without initiating a swipe, **Then** the app still launches (or the folder still opens) reliably.

---

### User Story 3 - Boundary Swipes, Cancelled Swipes, and Non-Tap Gestures (Priority: P3)

A person swipes starting on an app icon in edge situations—such as swiping past the first or last page, dragging partway and releasing so the screen snaps back to the current page, starting a horizontal swipe on a docked icon, or dragging vertically—and the launcher never mistakes any of those moving gestures for an app tap, while deliberate long-press menus and icon drag-to-reorder gestures continue to work normally.

**Why this priority**: Boundary swipes, snap-back swipes, and dock-originated swipes are common edge behaviors where accidental launches often slip through even when normal mid-list page turns succeed.

**Independent Test**: On the first page, last page, middle pages, and dock row, perform outward boundary swipes, short swipes that snap back to the starting page, vertical drags starting on icons, and long-press/drag-to-move gestures; verify zero unintended launches occur during any moving gesture and all long-press/drag interactions work as before.

**Acceptance Scenarios**:

1. **Given** the user is viewing the first or last home screen page, **When** the user swipes outward beyond the boundary starting on an app icon, **Then** the screen remains on the boundary page and does not launch the app upon release.
2. **Given** a horizontal swipe starting on an app icon that is released early before crossing the page-change threshold, **When** the launcher settles back onto the starting page, **Then** the app where the swipe began does not launch.
3. **Given** an app icon in the dock on a multi-page home screen, **When** the user starts a horizontal swipe across the dock icon, **Then** the home screen scrolls to the adjacent page (or stays at the boundary on the first/last page) while keeping the dock stationary, and the docked app does not launch when the finger lifts.
4. **Given** an app icon or folder icon, **When** the user holds it stationary long enough to trigger its context menu or holds and drags it to reorder, **Then** the context menu or drag-and-drop reordering works normally without interference.

---

### Edge Cases

- **Boundary swipes on first or last page**: Swiping past the outer edge of the first or last page while starting on an icon must not fire a tap when the finger lifts, even though the page index does not change.
- **Partial / snap-back swipes**: Moving far enough to begin a swipe or exceed tap movement tolerance and then releasing (or reversing direction back toward the start) so the current page stays selected must still suppress the tap.
- **Fast flicks with short touch duration**: High-speed swipes whose contact time is shorter than a long-press threshold must still be recognized as swipes rather than taps.
- **Swipes starting on docked icons**: Touching down on a dock icon and swiping horizontally scrolls between home screen pages (while keeping the dock stationary) without launching the docked app; vertical or partial swipes on a dock icon also never launch the docked app.
- **Swipes starting on folder icons**: Swiping across a folder tile on the home grid must not open the folder popup.
- **Vertical, diagonal, or slow swipes starting on an icon (without holding stationary first)**: Moving beyond normal tap tolerance before the hold duration completes cancels both the tap and any pending long-press or icon-reposition gesture, so neither an app launch nor an unintended context menu or drag occurs.
- **Multi-touch or interrupted touches**: If a second finger touches the screen or the system cancels/interrupts an active touch that started on an icon, the launcher must cancel pending tap detection and not launch the app.
- **Open folder icon taps and drags**: Tapping an app icon inside an open folder still launches it, while sliding a finger off an icon inside a folder beyond tap tolerance does not accidentally launch it.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: When a touch gesture begins on an app icon or folder icon anywhere on the launcher (home grid pages, dock, or open folders) and finger movement exceeds normal tap movement tolerance, the launcher MUST irreversibly cancel tap recognition so the icon's tap action does not fire upon release.
- **FR-002**: Horizontal swipes starting on an app icon or folder icon anywhere on the home screen (home grid pages and the dock) or inside multi-page open folders MUST scroll pages smoothly (keeping the dock visually fixed) across slow drags, normal swipes, and fast flicks.
- **FR-003**: Whenever a page scroll or horizontal swipe claims the touch gesture—including boundary overscrolls on the first or last page and partial snap-back swipes—the originating icon MUST suppress its tap action upon pointer release.
- **FR-004**: Intentional taps on app icons and folder icons, including brief taps with slight natural finger movement within standard tap tolerance, MUST continue to launch the app or open the folder immediately upon release.
- **FR-005**: Stationary long-press gestures (holding an icon within tap tolerance for the hold duration to open its context menu) and hold-and-drag gestures (holding stationary past the hold duration and then dragging to reposition) MUST continue to trigger reliably, whereas moving past tap tolerance before the hold duration completes MUST cancel both tap recognition and pending long-press/reposition recognition for that gesture.
- **FR-006**: Interrupted or cancelled touch gestures (such as multi-finger touches or system gesture cancellations) that originate on an app icon or folder icon MUST NOT trigger an app launch or folder opening.
- **FR-007**: Swipe suppression and tap recognition rules MUST behave consistently in both left-to-right (LTR) and right-to-left (RTL) layout directions and in both portrait and landscape orientations.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In automated and manual home-screen navigation tests, 0% of horizontal page swipes (including slow drags, normal swipes, and fast flicks) originating on an app icon or folder icon accidentally launch an app or open a folder.
- **SC-002**: 100% of boundary swipes (on the first or last page) and partial snap-back swipes starting on an app icon, folder icon, or docked icon result in zero unintended app launches or folder openings.
- **SC-003**: 100% of intentional taps on app icons and folder icons within standard tap movement tolerance launch the expected app or open the expected folder on the first attempt.
- **SC-004**: 100% of existing long-press context menu and hold-and-drag reordering tests on home grid, dock, and folder icons continue to pass with zero regressions.

## Assumptions

- Standard touch movement tolerance (the small distance a finger may shift naturally during a stationary tap) defines the threshold between an intentional tap and a swipe or moving touch.
- Swipes starting on dock icons both suppress accidental app launches and drive home-screen page navigation identically to swipes starting in the main grid area, while the dock row itself remains stationary across pages.
- No new settings, visual animations, or user prompts are needed; users expect page swipes starting anywhere on the home screen—including over icons—to never launch an app.
- Existing launcher interactions—including edit mode, long-press context menus, drag-to-reorder, folder creation/opening, and reduced-motion behavior—remain unchanged.
