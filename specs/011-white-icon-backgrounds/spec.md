# Feature Specification: White Icon Backgrounds

**Feature Branch**: `011-white-icon-backgrounds`

**Created**: 2026-12-19

**Status**: Draft

**Input**: User description: "As user, I want to be able to customize the app icons background for icons having a white background. I can either turn their background transparent or dark using the system's default dark color."

## Clarifications

### Session 2026-12-19

- Q: Should the choice apply to every white-background icon at once, or per app? → A: One choice for all
  white-background icons; there are no per-app exceptions.
- Q: What is "the system's default dark color"? → A: The phone's own dark-theme background color, which
  on Android 12+ follows the wallpaper's tint and can change when the system palette changes.
- Q: When an older-style icon has its white background built into the artwork itself (a white circle or
  rounded square around the logo), should "Dark" and "Transparent" replace that built-in white too? → A: Yes:
  the white area connected to the icon's outer edge is replaced as well; white inside the logo is kept.
- Q: With "Transparent", should changed icons keep the glossy highlight and the squircle's edge? → A: Yes:
  they keep both, so they read as a clear glass tile over what is behind them.
- Q: In light mode, should "Dark" still draw changed icons on the dark color? → A: Yes: "Dark" uses the
  system's dark color in both light and dark mode.

### Owner feedback 2026-12-20

- Find Hub, Passwords, Maps, Brave and Flow kept white parts inside the logo under "Dark" and
  "Transparent" (the Maps pin's hole, Brave's lion face, the bicycle's wheels). The owner wants those
  replaced too. Now every white area of a white-background icon is replaced, enclosed areas included.
  Only specks smaller than 0.05% of the tile (glints inside a colored logo) stay. Consequence: white
  drawn as part of a logo (Calendar's "31", Brave's face) also takes the dark color or turns clear.
  This replaces the 2026-12-19 rule "white inside the logo is kept".

### Analyze-and-fix 2026-12-19

- FR-007 no longer lists "folder previews": folder icons draw per-app color squares, not icon artwork,
  so there is nothing white to change there.
- FR-003 now says how "uniformly white" is judged: every side of the icon's outline must be almost
  entirely white, so a white tile crossed by a colored band is left unchanged.
- SC-004 now states its statistic and tolerance, because five emulator runs are too noisy for "no more".
- Known limitation added to the edge cases: an older icon whose white shape has a baked-in gray drop
  shadow keeps that shape, because the shadow separates it from the outer white.
- A saved "Dark" or "Transparent" must not flash white icons at launch (FR-008).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Darken white icon backgrounds (Priority: P1)

The home screen is dark, and icons with a white background stand out as bright squares. The user chooses
"Dark", and every icon whose background is white is shown on the system's default dark color instead, with
its symbol, gloss and label unchanged.

**Why this priority**: Bright white tiles on a dark home screen are the problem the user wants solved,
and a dark plate keeps the familiar squircle tile while fixing it.

**Independent Test**: With a mix of icons on white, colored and dark backgrounds, choose "Dark" and compare
screenshots of the home grid, dock and an open folder before and after: only the white-background icons
change.

**Acceptance Scenarios**:

1. **Given** icon backgrounds are set to "Original" and a white-background icon is on the home grid, **When**
   the user chooses "Dark", **Then** that icon's tile is drawn on the system's default dark color with its
   symbol unchanged, and icons with non-white backgrounds look exactly as before.
2. **Given** "Dark" is chosen, **When** the user opens a folder, looks at the dock, drags an icon or opens
   the Safe, **Then** white-background icons appear on the dark color there too.
3. **Given** "Dark" is chosen, **When** the launcher restarts or the phone reboots, **Then** the choice is
   kept.

---

### User Story 2 - Make white icon backgrounds transparent (Priority: P2)

The user chooses "Transparent", and white-background icons lose their white tile background: the symbol
sits on a clear glass tile (gloss and edge highlight kept) through which the home background shows.

**Why this priority**: A second look the user explicitly asked for; it builds on the same detection and
setting as story 1.

**Independent Test**: Choose "Transparent" over each home background (black and both wallpapers) and check
that white-background icons show the home background through the tile while the symbol stays fully
visible and other icons are unchanged.

**Acceptance Scenarios**:

1. **Given** a white-background icon, **When** the user chooses "Transparent", **Then** its tile shows the
   home background (or the folder or Safe panel it sits on) where the white background was, and its symbol
   is drawn unchanged.
2. **Given** "Transparent" is chosen, **When** the user switches the home background, **Then** the affected
   icons show the new background without any further action.

---

### User Story 3 - Choose and revert the option (Priority: P3)

The user can find the setting, see the three choices ("Original", "Transparent", "Dark"), see which is
active, and go back to "Original" at any time.

**Why this priority**: Needed to make stories 1 and 2 usable and reversible, but carries no visual change
of its own.

**Independent Test**: Long-press empty home space, open the icon background option, switch between the
three choices and check each one applies at once and the active one is marked.

**Acceptance Scenarios**:

1. **Given** the home screen, **When** the user long-presses empty space, **Then** the menu offers an
   "Icon Backgrounds" entry next to "Background".
2. **Given** the icon background choice is open, **When** the user picks a choice, **Then** it applies
   immediately, the choice is marked as active, and picking "Original" restores every icon exactly as it was.

---

### Edge Cases

- An icon whose white background also contains a dark symbol (for example a black logo on white): with
  "Dark", the symbol may lose contrast against the dark plate. The choice applies to all white-background
  icons alike; there is no per-app exception, so the user returns to "Original" if a symbol becomes hard
  to read.
- Off-white or very light gray backgrounds (for example #F5F5F5) count as white; a light pastel with a
  clear hue (for example light yellow) does not.
- Icons whose background is only partly white (white with a colored band, including a band across the
  middle, or a gradient) are not changed.
- White enclosed by the logo (the Maps pin's hole, Brave's lion face, a bicycle's wheels, Calendar's "31")
  is replaced like the outer white; only tiny near-white glints inside a colored logo stay
  *(2026-12-20; previously enclosed white stayed white)*.
- Icons drawn on the launcher's own neutral fallback plate, loading placeholders and suspended (dimmed)
  apps keep their current look.
- A newly installed or updated app follows the active choice as soon as its icon appears.
- Reset (from the same menu) restores the layout only; like the home background, the icon background
  choice is kept.
- With "Transparent", a white symbol over a white area of a wallpaper may be hard to see; the launcher does
  not correct this.
- An older icon whose white shape has a baked-in gray drop shadow: the shadow ring separates the shape
  from the outer white, so the shape is kept white (known limitation; only edge-connected white changes).
- Icon packs, themed (monochrome) system icons and notification badges are outside this feature.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The launcher MUST offer an icon background setting with three choices: "Original" (default),
  "Transparent" and "Dark".
- **FR-002**: The setting MUST be reachable from the long-press menu on empty home space, as an
  "Icon Backgrounds" entry next to "Background", and MUST show which choice is active.
- **FR-003**: The launcher MUST classify an icon as having a white background when its background is
  uniformly white or near-white (very light and without a visible hue) across the tile, judged on its
  outline: each of the four sides of the icon's outline MUST be at least 90% near-white. Partly white,
  banded, gradient or tinted backgrounds MUST NOT be classified as white. This includes older-style icons whose
  white background is built into the artwork (a white circle, rounded square or other shape around the
  logo): their white background is the white or near-white area connected to the icon's outer edge, and
  "Dark" and "Transparent" MUST replace that area too, so no white shape remains on the tile. White areas
  enclosed by the logo (holes, inner shapes) MUST be replaced as well; only near-white specks smaller than
  0.05% of the tile MUST be kept *(changed 2026-12-20, owner feedback; was "white inside the logo MUST be
  kept")*.
- **FR-004**: With "Dark", each white-background icon MUST be drawn on the system's default dark color in
  place of white, with its symbol, size, position, glossy overlay and label unchanged. The system's
  default dark color is the phone's own dark-theme background color, which on Android 12+ follows the
  wallpaper's tint; when the system palette changes, the affected icons MUST follow it without the user
  choosing again. "Dark" MUST use this dark color whether the phone is in light or dark mode. On a system
  that offers no such color, a neutral near-black is used.
- **FR-005**: With "Transparent", each white-background icon MUST be drawn without its white background,
  so the surface behind it (home background, dock, folder or Safe panel) shows through the squircle, with
  its symbol, size, position and label unchanged. The glossy overlay and the squircle's edge highlight MUST
  stay, so the icon reads as a clear glass tile like its neighbours.
- **FR-006**: Icons that are not classified as white MUST look exactly as they do today under every choice.
- **FR-007**: The chosen look MUST apply everywhere app icon artwork appears: home pages, the dock and its
  reflection, open folders, the Safe, and drag previews. (Folder icons show per-app color squares, not
  artwork, and are unchanged.)
- **FR-008**: Changing the choice MUST update every visible icon at once, without restarting the launcher
  or changing the layout, and MUST be kept across launcher restarts and reboots. At launch, icons MUST
  appear directly in the saved look, never first in "Original".
- **FR-009**: Choosing "Original" MUST restore every icon to its exact current appearance.
- **FR-010**: Changing the choice MUST NOT change the home layout, folders, the Safe, the home background
  or any other setting, and MUST NOT add any permission or network access.

### Key Entities

- **Icon background choice**: the user's saved preference: Original, Transparent or Dark. One value for the
  whole launcher; there are no per-app overrides.
- **White-background icon**: an installed app's icon whose background meets the white rule of FR-003;
  determined from the icon itself, not stored by the user.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In a reference set of at least 20 icons (at least 8 white-background, 4 near-white, 8 colored
  or dark), 100% of the white and near-white icons change with "Dark" and "Transparent", and none of the
  colored or dark ones do.
- **SC-002**: After a choice change, every visible icon shows the new look within 1 second.
- **SC-003**: Switching back to "Original" gives home, dock and folder screenshots identical to those taken
  before the first change.
- **SC-004**: Home scrolling with "Dark" or "Transparent" active is as smooth as with "Original": over five
  paging runs each on the emulator with the release build, the median janky-frame percentage with
  "Dark" or "Transparent" is at most 1 percentage point above the median with "Original".
- **SC-005**: The choice survives a launcher restart and a phone reboot in 100% of checks.

## Assumptions

- "Original" is the default, so nothing changes until the user picks another choice.
- "White background" is decided by the launcher from the icon's own artwork; the user does not pick which
  icons count as white.
- The glossy overlay stays on "Dark" tiles.
- The empty-area menu has room for the new entry, because "Edit Home Screen" was removed from it on
  2026-12-19.
- Performance checks run on the emulator; the Pixel only gets the final release install, per the owner's
  device rule.
