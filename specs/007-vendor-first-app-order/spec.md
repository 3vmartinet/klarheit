# Feature Specification: Vendor-First App Order

**Feature Branch**: `007-vendor-first-app-order`

**Created**: 2026-12-11

**Status**: Draft

**Input**: User description: "The app grid shall order the vendor's app first, ordered by alphabetical package name, the rest of the apps are order also by alphabetical package name"

## Clarifications

### Session 2026-12-11

- Q: What counts as a "vendor app"? → A: Apps whose package name belongs to Android, Google or Google Mobile Services (GMS): package names starting with `android.`, `com.android.` or `com.google.` (GMS packages are `com.google.android.gms*`, already covered by `com.google.`).
- Q: What happens to a home screen the person has already arranged? → A: Nothing changes on its own. A **Reset** action (formerly called "Sort Apps"), started by the person, re-sorts the grid (after a confirmation).
- Q: Where does an app installed later go? → A: At its sorted position, with the apps after it moving one cell on.
- Q: What happens to folders when the person runs the action? → A: It is called **Reset**, and it deletes every folder; their apps go back to the grid in the sort order.
- Q: What happens to the dock on Reset? → A: The dock is reset too, to the same preferred apps as on a fresh install (Phone, Messages, browser, and so on); the apps it held before go to the grid in the sort order.
- Q: When a new app is inserted at its sorted position, how far do the items after it shift? → A: Every item after it moves on, and all empty cells after the insertion point are closed (the rest of the grid is re-packed).
- Q: Analysis 2026-12-11: which changes end the Undo Reset window, how are cells counted, and what about edge states? → A: Removing an app from a folder ends it; uninstalls never do, even when started from the launcher. Spec cells and pages count from 1. Reset is hidden while the stored home screen comes from a newer version (read-only), and is not offered during a drag or with a folder open. A layout changed by an older build in between drops the undo copy. Wording "sort" for the action is replaced by "Reset".
- Q: Can a Reset be undone? → A: Yes: an "Undo Reset" entry in the empty-area menu restores the previous home screen until the next change to the home screen.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Reset the home screen on request (Priority: P1)

The person long-presses an empty area of the home screen and picks **Reset**. After
confirming, the home screen is laid out as on a fresh install: every folder is deleted, the dock
gets its preferred apps again, and all other apps, including those that were in folders or in the
dock, are re-arranged on the grid: the vendor apps (Android, Google and GMS packages) come first, starting at
page 1, cell 1, sorted alphabetically by package name. All other apps follow, also sorted
alphabetically by package name. The person gets the phone's own apps in one predictable block at the start, and every
other app in a stable order that does not change when an app is renamed or the phone language
changes.

**Why this priority**: This is how a person who already uses the launcher gets the new order.
Without it, the order would only be seen on a fresh home screen.

**Independent Test**: On a hand-arranged home screen with a folder, run Reset and confirm. Read the grid row
by row, page by page, and compare it with the list of installed package names.

**Acceptance Scenarios**:

1. **Given** vendor apps `com.google.android.calendar` and `com.google.android.GoogleCamera` and
   other apps `com.brave.browser` and `com.tpcstld.twozerogame` on the grid, **When** the person
   runs Reset and confirms, **Then** the grid reads `com.google.android.calendar`,
   `com.google.android.GoogleCamera` (case is ignored, so "calendar" sorts before
   "googlecamera"), `com.brave.browser`, `com.tpcstld.twozerogame`.
2. **Given** a vendor block that does not fill a page, **When** the home screen is reset, **Then** the
   first other app takes the next free cell right after the last vendor app, with no page break.
3. **Given** apps whose shown names and package names sort differently (for example "2048" with
   package `com.tpcstld.twozerogame`), **When** the home screen is reset, **Then** the position follows
   the package name.
4. **Given** the Reset confirmation is shown, **When** the person cancels, **Then** nothing
   moves.
5. **Given** a folder "Tools" holding `com.android.chrome` and `com.whatsapp`, **When** the home
   screen is reset, **Then** the folder no longer exists and both apps are on the grid at their
   sort positions, each exactly once.
6. **Given** the person had put Spotify and a folder in the dock, **When** the home screen is
   reset, **Then** the dock holds the preferred apps (Phone, Messages, browser, ...) as on a fresh
   install, Spotify and the folder's apps are on the grid at their sort positions, and the
   preferred dock apps do not appear in the grid.

7. **Given** a Reset was just done, **When** the person long-presses an empty area, **Then** the
   menu offers **Undo Reset**, and choosing it restores the previous home screen exactly: pages,
   cells, folders with their names and contents, and the dock.
8. **Given** a Reset was done and the person then moved an icon (or made any other change to the
   home screen), **When** they long-press an empty area, **Then** Undo Reset is no longer
   offered.
---

### User Story 2 - A new app goes to its sorted place (Priority: P2)

When the person installs an app, it appears at the position where it belongs in the order: among
the vendor apps if it is a vendor app, otherwise among the other apps, by package name. Every item
after it moves on, and the empty cells after it are closed, so the rest of the grid is packed.

**Why this priority**: It keeps a sorted grid sorted without the person running Reset again.

**Independent Test**: On a sorted grid, install an app whose package name sorts in the middle of the
other apps. Check that it sits between its neighbours in package-name order, that nothing before it moved,
and that every item after it keeps its relative order with no empty cell left after it.

**Acceptance Scenarios**:

1. **Given** a sorted grid with `com.brave.browser` at page 1, cell 8 and
   `com.tpcstld.twozerogame` at cell 9, **When** `com.example.notes` is installed, **Then** it
   takes cell 9 and `com.tpcstld.twozerogame` moves to cell 10, and every later item moves one
   cell on.
2. **Given** the cells after the insertion point are full up to the end of the page, **When** an
   app is inserted, **Then** the last item of that page moves to the first cell of the next page
   (and so on), and a new page is added only when the packed items no longer fit.
3. **Given** a newly installed vendor app (for example `com.google.android.apps.docs`), **When** it
   is installed, **Then** it goes into the vendor block at its package-name position.
4. **Given** the person had left empty cells after the insertion point (on the same or a later
   page), **When** an app is inserted, **Then** all of them are closed: the items after the new app
   fill the cells in reading order with no gaps, and pages left empty are removed.
5. **Given** a folder lies after the insertion point, **When** an app is inserted, **Then** the
   folder moves with the other items like an app, keeping its relative order and its contents.
6. **Given** empty cells before the insertion point, **When** an app is inserted, **Then** they stay
   empty; only the part of the grid from the new app on is packed.

---

### User Story 3 - A fresh home screen starts in vendor-first order (Priority: P3)

On first start, or after the home screen is reset, the apps are laid out in the same
vendor-first, package-name order as Reset produces.

**Why this priority**: Rarely seen by an existing user, but it keeps a fresh home screen
consistent with Reset and with how new apps are inserted.

**Independent Test**: Start the launcher with no saved home screen and read the grid as in
User Story 1.

**Acceptance Scenarios**:

1. **Given** no saved home screen, **When** the launcher starts, **Then** the dock gets its
   preferred apps as today and the grid reads vendor apps first, then other apps, each group in
   package-name order.

---

### Edge Cases

- Package names that differ only in letter case: the comparison ignores case first, then uses the
  exact characters, so the order is the same on every phone.
- The same package in the personal and the work profile: both are placed, the personal one first.
- No vendor apps installed: all apps are sorted as other apps.
- Only vendor apps installed: the grid is only the vendor block.
- An app on an arranged (unsorted) grid: a new app goes before the first grid app, in reading order
  (page by page, row by row), whose sort key comes after it. If there is none, it goes into the
  cell right after the last grid item (a pinned gap there is cleared).
- An app inside a folder or in the dock is not part of the grid order, and a newly installed app
  never goes into a folder or the dock.
- Reset with more apps than fit on the current pages: new pages are added at the end. Pages
  left empty after sorting are removed (the existing empty-page rule).
- An app is installed or uninstalled between Reset and Undo Reset: the system's own changes do not
  end the undo window; the restored home screen drops uninstalled apps and inserts new apps as in
  FR-007.
- The launcher restarts or the phone reboots after a Reset: Undo Reset is still offered until the
  next change.
- Reset while a folder is open or an icon is being dragged: the action is not offered until
  the drag or folder ends.
- The stored home screen was written by a newer version of the launcher (read-only): Reset is
  not offered, so the newer home screen is never overwritten.
- An older version of the launcher changed the home screen after a Reset: Undo Reset is no
  longer offered, because the saved copy no longer matches.
- An app whose package starts with `com.google` but not `com.google.` (for example a third-party
  `com.googlefan.app`): it is not a vendor app; the prefix match includes the dot.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The system MUST classify an app as a **vendor app** when its package name starts with
  `android.`, `com.android.` or `com.google.` (this includes GMS, `com.google.android.gms*`), and
  every other app as an **other app**. The match is on whole name segments (the trailing dot is
  part of the prefix) and ignores case.
- **FR-002**: The **sort order** MUST be: vendor apps before other apps; within each group, the
  package name in ascending order ignoring case, then the exact package name, then the personal
  profile before the work profile. It MUST NOT depend on the app's shown name or the phone
  language.
- **FR-003**: The empty-area long-press menu MUST offer a **Reset** entry next to Edit Home
  Screen and Background, announced by screen readers as "Reset".
- **FR-004**: Reset MUST ask for confirmation, naming the effect (all folders are deleted, the dock
  returns to its default apps and the home screen apps are re-arranged). Cancelling MUST change nothing.
- **FR-005**: On confirmation, the system MUST lay out the home screen exactly as a fresh home
  screen (FR-008): delete every folder, fill the dock with its preferred apps, and arrange every
  other app (including those that were in folders or in the dock) in the sort order, starting at
  page 1, cell 1, filling cells row by row and page by page with no gaps.
- **FR-006**: After Reset, pages left empty MUST be removed and pages needed for overflow MUST be
  added at the end, so there are no gaps before the last app.
- **FR-007**: A newly installed app MUST be inserted on the grid before the first grid item that
  is an app, in reading order, whose sort key comes after it; if there is none, after the last grid
  item. From the insertion cell on, the new app and every later grid item (apps and folders) MUST
  be packed into consecutive cells in their existing reading order, closing every empty cell after
  the insertion point, continuing onto later pages and adding a page only when needed. Cells
  before the insertion point MUST NOT change. Pages left empty MUST be removed.
- **FR-008**: A fresh home screen (no saved layout, or after a reset) MUST fill the dock with its
  preferred apps as today and lay out the remaining apps in the sort order.
- **FR-009**: An existing home screen MUST NOT be re-ordered by the update itself; only Reset,
  Undo Reset (FR-011), new installs (FR-007) and the existing removal rules change it.
- **FR-010**: After every change (Reset, Undo Reset, insert, fresh layout), each app MUST be on the home screen
  exactly once across pages, dock and folders, and the arrangement MUST persist across restarts and
  reboots.
- **FR-011**: After a Reset, the empty-area menu MUST offer **Undo Reset** (announced as "Undo
  Reset"), which restores the home screen exactly as it was before the Reset (pages, cells, folders
  with names and contents, dock). It MUST be offered until the person's next change to the home
  screen (a move, a folder change, removing an app from a folder, another Reset, or the Undo
  Reset itself), including across restarts. App installs and uninstalls, including uninstalls
  started from the launcher's icon menu, do not end it; the restored home screen is
  reconciled with them (removed apps dropped, new apps inserted per FR-007).

### Key Entities

- **App classification**: vendor app or other app, derived from the package name (FR-001).
- **Sort key**: classification, then package name (case-insensitive, then exact), then profile
  (personal first) (FR-002).
- **Reset action**: a confirmed, person-started return to the fresh home screen: no folders, the
  default dock, and every other app on the grid in the sort order (FR-003 to FR-006).
- **Pre-reset home screen**: the saved copy of the home screen from just before the last Reset,
  kept until the next person-made change and used by Undo Reset (FR-011).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: After Reset, 100% of vendor apps come before every other grid app, and both
  groups read in package-name order when checked row by row against the installed package list.
- **SC-002**: After Reset, 0 folders remain, the dock equals the dock of a fresh install on the same
  phone, and every app that was in a folder or in the dock is on the grid exactly once at its sort
  position.
- **SC-003**: Changing the phone language or renaming an app moves 0 apps.
- **SC-004**: A newly installed app appears between its two package-name neighbours; nothing
  before it moves, and after it there are 0 empty cells and the items keep their relative order.
- **SC-005**: Reset on a home screen with 150 apps completes in under 1 second from
  confirmation to the sorted grid being shown.
- **SC-006**: After any Reset, Undo Reset or install, every app is on the home screen exactly once (0 missing,
  0 duplicates), also after a restart.
- **SC-007**: Undo Reset, offered right after a Reset (also after a restart), restores 100% of
  cells, folders and dock slots to their pre-reset state.

## Assumptions

- Pages and cells in this spec are counted from 1 ("page 1, cell 1" is the first cell).

- "Alphabetical package name" means ascending order of the package identifier, ignoring case
  (for example `com.brave.browser` before `com.google.android.calendar`), not the shown name.
- Google apps the person installed from the store (for example `com.google.android.apps.docs`)
  count as vendor apps, because the rule is by package name (Q1).
- A fresh home screen uses the new order (US3); the Q2 answer covers only existing home screens.
- The 5 × 4 grid, the dock's preferred-app rule, folders and pages from feature 006 stay as they
  are.
- Hidden or non-launchable components are not shown, as today.
