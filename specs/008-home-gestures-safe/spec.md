# Feature Specification: Home Gestures, Safe and Ordering Fixes

**Feature Branch**: `008-home-gestures-safe`

**Created**: 2026-12-11

**Status**: Draft

**Input**: User description: "Double tap on empty space shall scroll the pager back to the beginning. The fourth icon in the dock shall be the default camera app. The rest of non vendor apps on the grid shall actually be ordered alphabetically by name. App icon in folder shall appear in a 4x4 grid if there are 4 or less apps in the folder, 3x3 if 5 or more apps (if more than 9, the apps added first display first, fodlers order apps by added date). When the home action triggers while an app is open, the exit animation plays twice whereas it shall play once. Extend the dock surface above the bottom of the screen so that it covers the bottom system bar (rather slide under it). On long press onto an app icon, a contextual menu for this app opens with various options : Uninstall and Put to safe. Uninstall action triggers the uninstall system action, Put to safe moves the app into a hidden folder called "Safe" that never shows on the app grid, but opens and shows the hidden apps when a triple tap triggers on the empty space. The empty space contextual menu's Reset action also removes apps from Safe when triggered."

## Clarifications

### Session 2026-12-11

- Q: The folder icon grid for 4 or fewer apps ("4x4") — is 2 × 2 meant? → A: Yes: 2 × 2 for
  1–4 apps, 3 × 3 for 5 or more.
- Q: Should the app menu keep its current items next to "Put to Safe"? → A: Keep App info, Move
  icon and Uninstall (and Remove from Folder where it applies); replace "Edit Home Screen" with
  "Put to Safe".
- Q: Does opening the Safe need the phone's unlock? → A: Yes: after the triple tap, the device
  PIN, pattern, password or fingerprint is asked before the Safe opens.
- Q: After launching an app from the Safe and coming back home, is the Safe still open? → A: No.
  The Safe closes whenever an app is launched from it, it is closed, the screen turns off or the
  home screen is left; every opening asks for the unlock again.
- Q: Can apps be dragged out of the open Safe like out of normal folders? → A: No. Apps in the
  Safe cannot be dragged; an app leaves the Safe only through "Remove from Safe".
- Q: Which single exit animation should remain when going home from an app? → A: The launcher's
  shrink into the app's icon (a fade when the icon is not on screen); any second animation is
  dropped. (Replaced by the next answer: a recording showed the other animation is Android's own
  go-home transition, which a non-system launcher cannot turn off.)
- Q: Since Android's own go-home animation always plays, what should Klarheit do on a return
  home? → A: No full-screen return card any more; the icon the app was launched from gives a
  brief bounce/highlight instead. Android's go-home animation is the only exit animation.
- Analysis 2026-12-11: folders stay open across a launch (006), so for an app launched from a
  folder the bounce plays on its icon inside the open folder, not on the folder's tile. Empty
  dock slots count as empty space for taps, as they already do for the empty-area menu.

### Session 2026-12-12

- Q: Should the dock end at the screen's bottom edge, or run past it? → A: Run past it (owner
  feedback after the first device build). The glass surface continues straight down under the
  navigation bar and its front edge (lip and dark line) lies below the screen, so no dock border
  is visible at the bottom. FR-009 and SC-007 updated.

## Terms

- **Empty space**: any point of the home screen that is not an app icon, a folder, the dock's
  icons, or an open panel (empty grid cells, empty dock slots and the free band between the grid
  and the dock). It is the same
  area where a long press opens the empty-area menu (feature 007).
- **Vendor app**: an app whose package name starts with `android.`, `com.android.` or
  `com.google.` (feature 007, unchanged).
- **Name**: the app's label as shown under its icon.
- **Safe**: a hidden folder named "Safe". Its apps never appear on the grid, in the dock or in
  any other folder.
- **Home action**: the system Home gesture or button.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Hide apps in the Safe (Priority: P1)

The person long-presses an app icon and gets a menu for that app. "Put to Safe" (which takes the
place of "Edit Home Screen" in that menu) removes the app from the home screen and keeps it in a
hidden folder called "Safe". A triple tap on empty space, followed by the phone's unlock (PIN,
pattern, password or fingerprint), opens the Safe and shows the hidden apps, which can be
launched from there. "Uninstall" starts
the system's uninstall flow for the app. Reset (from the empty-area menu) brings every Safe app
back onto the grid.

**Why this priority**: it is the only new capability in this feature; the rest are fixes and
refinements.

**Independent Test**: long-press an app, choose Put to Safe, check it is gone from the home
screen, triple-tap empty space, unlock, check the Safe opens with that app, launch it, then Reset and
check the app is back on the grid and the Safe is empty.

**Acceptance Scenarios**:

1. **Given** an app on the grid, **When** the person long-presses it and releases without
   moving, **Then** a menu for that app opens with "App info", "Move icon", "Uninstall" and
   "Put to Safe" (plus "Remove from Folder" when the app is in a folder), and no
   "Edit Home Screen".
2. **Given** that menu, **When** the person chooses "Uninstall", **Then** the system's
   uninstall confirmation for that app opens; the home screen changes only if the person
   confirms there.
3. **Given** that menu, **When** the person chooses "Put to Safe", **Then** the app leaves the
   grid at once, the cell it used follows the same rules as when an app is uninstalled, and the
   app is added to the Safe.
4. **Given** an app in the dock or in a folder, **When** the person puts it to the Safe,
   **Then** its dock slot becomes empty, or it leaves the folder under the folder's usual rules
   for an app taken out.
5. **Given** apps in the Safe, **When** the person triple-taps empty space, **Then** the system
   unlock prompt appears; **When** the person unlocks, **Then** the Safe opens as a folder panel
   titled "Safe" showing those apps, and tapping one launches it.
6. **Given** the unlock prompt, **When** the person cancels it or fails, **Then** the Safe stays
   closed and nothing on the home screen changes.
7. **Given** the Safe is empty, **When** the person triple-taps empty space and unlocks, **Then**
   the Safe opens and says it has no apps.
8. **Given** an app in the open Safe, **When** the person long-presses it, **Then** its menu
   offers "Remove from Safe", which puts the app back on the grid at its sorted place
   (feature 007 insertion), and "Uninstall"; **When** the person holds and moves instead,
   **Then** no drag starts.
9. **Given** apps in the Safe, **When** the person confirms Reset, **Then** the Safe is empty and
   all its apps are on the grid in sorted order; **When** the person then chooses Undo Reset,
   **Then** the Safe holds the same apps as before the Reset.
10. **Given** the Safe holds an app, **When** the app is uninstalled, **Then** it leaves the Safe;
   **When** a new app is installed, **Then** it goes to the grid, never to the Safe.
11. **Given** the Safe exists, **When** the person looks at any home page, the dock or any
    folder, **Then** no tile, dot or label for the Safe is shown.
12. **Given** the Safe was opened and then closed, **When** the person triple-taps again,
    **Then** the unlock is asked again.
13. **Given** the Safe is open, **When** the person launches an app from it and then returns
    home, **Then** the Safe is closed; **When** the screen turns off or another app comes to the
    front while the Safe is open, **Then** the Safe is closed on return.

---

### User Story 2 - The return animation plays once (Priority: P1)

When an app is open and the person uses the Home action, Android's own go-home animation is the
only exit animation. Klarheit no longer draws its full-screen card shrinking into the icon
afterwards; instead, once the home screen shows, the icon the app was launched from gives a
brief bounce/highlight so the eye finds it.

**Why this priority**: it is a visible defect on every return home.

**Independent Test**: open an app from the grid, use the Home action, and record the screen:
one window animation (Android's), no full-screen card, then a short bounce of the icon.

**Acceptance Scenarios**:

1. **Given** an app launched from a home icon, **When** the Home action triggers, **Then** no
   full-screen card is drawn by Klarheit, and the icon on the shown page gives one brief bounce
   once the home screen is visible.
2. **Given** an app launched from the dock or a folder, **When** the Home action triggers,
   **Then** the dock icon, or the app's icon inside the folder (which stays open across a
   launch, 006), gives the bounce.
3. **Given** the launch icon is not on the shown page, was moved or removed, or the app was
   launched from the Safe, **When** the Home action triggers, **Then** no bounce plays.
4. **Given** the home screen is already showing, **When** the Home action triggers, **Then**
   nothing plays.
5. **Given** system animations are turned off, **When** returning home, **Then** no bounce
   plays.

---

### User Story 3 - Double tap returns to the first page (Priority: P2)

On any home page, a double tap on empty space scrolls back to the first page.

**Why this priority**: a quick way home on a multi-page grid.

**Independent Test**: swipe to page 3, double-tap an empty cell, check page 1 is shown.

**Acceptance Scenarios**:

1. **Given** page 2 or later is shown, **When** the person double-taps empty space, **Then**
   the pager scrolls to page 1.
2. **Given** page 1 is shown, **When** the person double-taps empty space, **Then** nothing
   changes.
3. **Given** any page, **When** the person triple-taps empty space, **Then** only the Safe opens;
   the page does not change first.
4. **Given** a double tap on an app icon or folder, **Then** it behaves as two taps on that item
   do today, not as a return to page 1.
5. **Given** edit mode, a drag, or an open folder or menu, **When** the person double-taps,
   **Then** the page does not change.

---

### User Story 4 - Grid order by name and camera in the dock (Priority: P2)

Non-vendor apps are ordered alphabetically by name, after the vendor apps (which stay ordered by
package name). The default dock's fourth slot holds the default camera app.

**Why this priority**: it corrects the ordering rule of feature 007 to what the person actually
wants, and sets a more useful default dock.

**Independent Test**: Reset, then check the grid: vendor apps by package name, then the rest
A–Z by name; the dock's fourth icon is the camera.

**Acceptance Scenarios**:

1. **Given** the non-vendor apps "Zoom" (`us.zoom.videomeetings`) and "Brave"
   (`com.brave.browser`), **When** the grid is reset, **Then** "Brave" comes before "Zoom".
2. **Given** names that differ only in case or accents ("éclair", "Eclipse"), **When** sorted,
   **Then** they follow the device language's alphabetical order, ignoring case.
3. **Given** two non-vendor apps with the same name, **When** sorted, **Then** they follow
   package name order.
4. **Given** a new non-vendor app is installed, **When** it is inserted (feature 007 insertion),
   **Then** its place is decided by its name among the non-vendor apps.
5. **Given** a default camera app is set, **When** the dock is reset or the home screen is
   fresh, **Then** the dock's fourth slot holds that camera app and it is not also on the grid.
6. **Given** no camera app exists, **When** the dock is reset, **Then** the fourth slot follows
   the dock's existing fallback rule.
7. **Given** a layout made before this feature, **When** the app updates, **Then** nothing moves
   until the next Reset or install.

---

### User Story 5 - Folder icon preview (Priority: P3)

A folder's icon shows its apps in a 2 × 2 grid when the folder holds 4 apps or fewer, and a 3 × 3 grid
when it holds 5 or more. Apps inside a folder are ordered by the date they were added, oldest
first; with more than 9 apps the icon shows the 9 added first.

**Why this priority**: visual refinement.

**Independent Test**: build folders with 2, 4, 5 and 12 apps and compare their icons with the
rule.

**Acceptance Scenarios**:

1. **Given** a folder with 2–4 apps, **Then** its icon shows them in a 2 × 2 grid, each
   larger than in the 3 × 3 grid.
2. **Given** a folder with 5–9 apps, **Then** its icon shows them all in a 3 × 3 grid.
3. **Given** a folder with 12 apps, **Then** its icon shows the 9 added first, oldest first.
4. **Given** an app is added to a folder, **Then** it appears after the apps already there,
   both in the icon and in the open folder.

---

### User Story 6 - Dock reaches the bottom edge (Priority: P3)

The dock's surface extends down to the bottom edge of the screen, behind the system navigation
bar, instead of stopping above it. Dock icons stay where they are and stay clear of the bar.

**Why this priority**: visual polish.

**Independent Test**: screenshot the home screen with gesture navigation and with three-button
navigation; the dock surface reaches the screen's bottom edge in both.

**Acceptance Scenarios**:

1. **Given** gesture navigation, **Then** the dock surface fills to the bottom edge and the
   gesture handle is drawn over it.
2. **Given** three-button navigation, **Then** the dock surface fills to the bottom edge behind
   the buttons, and the buttons stay visible and usable.
3. **Given** either mode, **Then** no dock icon overlaps the navigation bar.

---

### Edge Cases

- A triple tap is a double tap plus one: the double-tap action must wait until a third tap is
  no longer possible, so a triple tap never scrolls the pager first.
- Putting the last app but one of a folder to the Safe follows the folder's existing rule for an
  app taken out.
- An app that cannot be uninstalled (a system app): "Uninstall" is not offered for it.
- The person cancels the system's uninstall confirmation: nothing changes.
- An app in the Safe is updated or its label changes: it stays in the Safe.
- A Safe app is disabled or its launcher entry disappears: it leaves the Safe like an uninstalled
  app; if it comes back it goes to the grid.
- The unlock prompt is open when the screen turns off or another app comes to the front: the
  Safe stays closed.
- Reset while the Safe is open: the Safe closes first (same rule as feature 007 for open
  folders).
- Putting an app to the Safe is a user change: it ends the Undo Reset window (feature 007).
- The Safe is never counted as a folder for Reset's "all folders are deleted" — it is emptied,
  not deleted, and keeps existing (empty).
- Apps whose names start with digits or symbols sort before letters, per the device language's
  rules.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: A double tap on empty space MUST scroll the pager to the first page when a later
  page is shown, and MUST do nothing on the first page.
- **FR-002**: A triple tap on empty space MUST start opening the Safe (FR-014) and MUST NOT
  trigger the double-tap action.
- **FR-003**: Taps on empty space MUST be ignored for FR-001 and FR-002 while edit mode, a drag,
  an open folder, the Safe, or a menu is active.
- **FR-004**: The order rule (feature 007) MUST become: vendor apps first, ordered by package
  name ignoring case; then all other apps ordered alphabetically by name in the device language,
  ignoring case; ties by package name. It applies wherever feature 007's order applies (fresh
  home screen, Reset, insertion of a new app).
- **FR-005**: The default dock's fourth slot MUST be the device's default camera app; the
  other three slots keep their current defaults (phone, messages, browser). If no camera app is
  found, the slot follows the existing dock fallback.
- **FR-006**: A folder icon MUST show its apps in a 2 × 2 grid when it holds 4 apps or
  fewer, and in a 3 × 3 grid when it holds 5 or more.
- **FR-007**: Apps in a folder MUST be ordered by the date they were added to it, oldest first,
  both in the folder icon and in the open folder. A folder icon with more than 9 apps MUST show
  the 9 added first. Apps already in folders before this feature keep their current order as
  their added order.
- **FR-008**: When the Home action triggers while an app is open, Klarheit MUST NOT draw any
  full-screen return animation (the former shrink/fade card); Android's own go-home animation is
  the only exit animation. Once the home screen is visible, the icon the app was launched from
  (grid icon, dock icon, or its icon inside the still-open folder) MUST play one brief bounce
  (at most 400 ms, no larger than 1.15× its size), only if that icon is on the shown page at its
  recorded place. No bounce for apps launched from the Safe, when system animations are off, or
  when the home screen was already showing.
- **FR-009**: The dock's surface MUST run past the bottom edge of the screen behind the system
  navigation bar in both gesture and three-button navigation: its front edge (lip and dark line)
  lies below the screen, so no dock border shows at the bottom. The dock icons MUST NOT move into
  the bar's area.
- **FR-010**: A long press on an app icon (grid, dock or folder) that ends without a drag MUST
  open the app's menu with "App info", "Move icon", "Uninstall" (FR-011) and "Put to Safe", plus
  "Remove from Folder" when the app is in a folder. "Edit Home Screen" MUST no longer be in the
  app's menu ("Put to Safe" takes its place); it stays in the empty-area menu.
- **FR-011**: "Uninstall" MUST open the system's uninstall confirmation for that app, and MUST
  NOT be shown for apps that cannot be uninstalled.
- **FR-012**: "Put to Safe" MUST remove the app from where it is (grid cell, dock slot or
  folder) and add it to the Safe, in one step.
- **FR-013**: The Safe MUST NOT appear anywhere on the home screen, dock, page indicator or in
  any folder, and its apps MUST NOT appear anywhere outside it.
- **FR-014**: After a triple tap, the device's own unlock (PIN, pattern, password or
  fingerprint) MUST be asked every time before the Safe opens. On success the Safe MUST open as a
  folder panel titled "Safe", its apps ordered by the date they were added; tapping an app
  launches it. On cancel or failure the Safe MUST stay closed. If the device has no screen lock
  set, the Safe MUST open without a prompt.
- **FR-014a**: The Safe MUST close when an app is launched from it, when the person closes it,
  when the screen turns off, and when the home screen leaves the foreground. A closed Safe MUST
  only reopen through FR-014 (triple tap and unlock).
- **FR-015**: An app's menu inside the Safe MUST offer "Remove from Safe", which inserts the app
  on the grid at its sorted place (FR-004), and "Uninstall" where allowed. Apps in the Safe MUST
  NOT be draggable: a long press there only opens the menu, and "Remove from Safe" is the only
  way out of the Safe besides Reset and uninstalling.
- **FR-016**: Reset MUST empty the Safe and place its apps on the grid with all other apps in
  sorted order. Undo Reset MUST restore the Safe's contents along with the rest of the pre-reset
  home screen.
- **FR-017**: The Safe's contents MUST be saved with the home screen layout and survive restarts
  and app updates.
- **FR-018**: Uninstalled apps MUST leave the Safe; newly installed apps MUST never go to the
  Safe.
- **FR-019**: Putting an app to the Safe and removing it from the Safe MUST count as user
  changes (they end the Undo Reset window of feature 007).

### Key Entities

- **Safe**: a single hidden folder named "Safe". Holds a list of apps with the date each was
  added. Always exists; may be empty. Not placed on any page or in the dock.
- **Folder app entry**: an app inside a folder (or the Safe) plus the date it was added, which
  decides its order.
- **Order rule**: vendor-by-package-name, then others by name (FR-004); replaces the
  package-name order for non-vendor apps from feature 007.
- **Default dock**: phone, messages, browser, camera (FR-005).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In 20 consecutive returns home from an open app, a screen recording shows one window
  animation (Android's) and no full-screen card from Klarheit every time, followed by one bounce
  of the launch icon when it is on the shown page.
- **SC-002**: From any page, a double tap on empty space shows page 1 within 0.5 seconds of the
  second tap, every time in 20 tries; 20 triple taps open the Safe and never change the page.
- **SC-003**: After Reset, 100% of non-vendor apps on the grid are in alphabetical order by name
  and 100% of vendor apps are before them in package-name order.
- **SC-004**: After Reset on a device with a camera app, the dock's fourth icon is the camera.
- **SC-005**: An app put to the Safe disappears from the home screen within 0.5 seconds, is
  shown in the Safe after the next triple tap and unlock, and is back on the grid after Reset,
  in 10 of 10 tries; 10 of 10 cancelled unlocks leave the Safe closed.
- **SC-006**: Folders with 1–4 apps show a 2 × 2 preview and folders with 5 or more
  show a 3 × 3 preview, in 100% of cases checked.
- **SC-007**: In both navigation modes, a screenshot shows no gap between the dock surface and
  the bottom edge of the screen, and no dock border (lip or line) above that edge.

## Assumptions

- The existing long-press behaviour stays: a hold that ends without moving opens the app's menu;
  a hold followed by a move starts a drag.
- Vendor apps stay ordered by package name; only non-vendor apps switch to name order, as the
  description says "the rest of non vendor apps".
- The default camera app is the app the system picks to take a photo; the music player is no
  longer a dock default.
- Existing layouts are not re-sorted and existing docks are not changed until the next Reset;
  only new installs use the new order.
- "Edit Home Screen" remains reachable from the empty-area menu; only the app menu loses it.
- The unlock is the device's own screen lock; the launcher stores no PIN of its own. On a device
  with no screen lock the Safe has nothing to check against and opens directly.
- The Safe hides apps from the home screen only. It does not hide them from system settings, the
  system's app list or notifications, and it does not encrypt anything.
- Folder apps already present have no stored added date; their current order becomes their added
  order.
- "Remove from Safe" places the app by the feature 007 insertion rule with the new order.
- The double-tap wait needed to tell it apart from a triple tap is short (well under half a
  second).
