# Feature Specification: Icon Drag Reorder Feedback

**Feature Branch**: `009-drag-reorder-feedback`

**Created**: 2026-12-18

**Status**: Draft

**Input**: User description: "The user shall be able to re-order an app icon by long-pressing it, and moving it to another place on the grid or dock. While the app icon is being dragged, it shall only be shown as the draggable widget, the original widget vanishes for the time that drag is active (there is never 2 of the same app icon shown at once). Currently, dropping the icon onto another icon creates a folder: this behavior shall be kept. However, when the dragged icon renains nearby another icon (let's say about 50% overlap) for half to 1 second, an empty space shall replace the overlapped icon, in order to indicate the user that the icon being dragged could be dropped here. Meanwhile, the overlapped icon shows at the initial position of the dragged icon. While a drag is in progress, all icons from the grid animate with a smooth shaking pendulum animation, as iOS does when icons are being re-ordered (the animation stops when re-ordering has complete, by dropping the app icon under drag)"

## Clarifications

- 2026-12-31: The requirement that the original icon vanishes while it is dragged (only the drag image shows it) is delivered by feature 013 User Story 3 (specs/013-landscape-vertical-dock, FR-010–FR-012).

### Session 2026-12-18

- Q: Should app and folder icons in the dock also sway during a drag, or only the tiles on the home grid pages? → A: Both home-grid and dock tiles sway; the drag preview and icons inside an open folder stay still.
- Q: If a drag has already completed a dwell swap with one icon and the person then drops the dragged icon quickly on a different app icon, what should happen to the earlier swap and its empty space? → A: Keep the earlier swap; the new folder is created with the newly targeted icon, the displaced icon stays at the dragged icon's initial position, and the previous empty space stays empty.
- Q: Should folder tiles take part in the dwell swap, or is the dwell swap limited to app icons while folders keep their existing drop rules? → A: Dwell swap applies to app icons over app icons and folder tiles over app icons; an app hovered over a folder keeps add-to-folder behavior.
- Q: When an app is dragged out of an open folder over the home grid, should the dwell swap and empty space also apply, or should folder drag-out keep its current drop behavior without swapping? → A: The dwell swap also applies to apps dragged out of a folder: the overlapped grid or dock app moves into the dragged app's place in the folder, its former position becomes the empty space, and releasing drops the dragged app there; cancelling restores the folder and grid.
- Q: When does sway start for a drag that begins inside an open folder, given that FR-011 and FR-012 said a drag starts swaying on pick-up? → A: Sway starts once the dragged app leaves the folder panel over the home screen, matching the existing folder drag-out rule; home-grid and dock tiles stay still while the drag preview is still over the folder panel (FR-011, FR-012, US3).

## Terms

- **Tile**: any app icon or folder icon shown on a home grid page or in the dock.
- **App icon**: an app tile (as opposed to a folder tile).
- **Drag preview**: the single lifted copy of the dragged tile that follows the finger while a drag is active. (The app intentionally has no home-screen widgets; "widget" in the request refers to this dragged icon.)
- **Initial position**: the grid cell or dock slot the dragged tile occupied when the drag started; for an app dragged out of an open folder, its place inside that folder.
- **Dwell**: keeping the drag preview over another app icon, overlapping it by at least about half of its area, for a continuous waiting period.
- **Empty space (placeholder)**: the empty grid cell or dock slot replacing the most recently overlapped app icon after a dwell swap; it marks where the dragged icon will land if released.
- **Home grid**: the home pages of app and folder tiles. The dock is the fixed four-slot row at the bottom.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Reorder icons with one drag preview (Priority: P1)

A person long-presses an app icon (or a folder tile), moves it to another place on the home grid pages or in the dock, and drops it. While the tile is being dragged, the person sees only the lifted drag preview that follows their finger; the tile's original place shows no copy of it, so the same tile is never displayed twice at once. Dropping on an empty cell or dock slot places the tile there. Dropping an app icon onto another app icon still creates a folder, as it does today.

**Why this priority**: it states the core reordering interaction the request builds on and fixes the duplicate display of the dragged tile.

**Independent Test**: long-press an icon and drag it to an empty grid cell, to another page and into or out of the dock; check that only the drag preview is visible during the drag, that the tile lands where it was dropped, and that a quick drop onto another app icon still creates a folder.

**Acceptance Scenarios**:

1. **Given** an app icon on a home grid page, **When** the person long-presses it, moves it to an empty grid cell and releases, **Then** the icon occupies that cell, its original cell stays empty, and the icon was shown only as the drag preview for the whole drag.
2. **Given** an app icon on a home grid page, **When** the person long-presses it and drags it during the drag, **Then** the tile is displayed exactly once (the drag preview following the finger) and its initial cell contains no tile or label.
3. **Given** an app icon on the grid, **When** the person drags it into an empty dock slot and releases, **Then** the icon occupies that dock slot and its original grid cell becomes empty.
4. **Given** an app icon in the dock, **When** the person drags it to an empty grid cell and releases, **Then** the icon occupies that cell and its dock slot becomes empty.
5. **Given** a home grid with several pages, **When** the person drags an icon to another page and releases it on an empty cell, **Then** the icon occupies that cell on that page and its original cell becomes empty.
6. **Given** a drag in progress, **When** the person cancels it (for example with Back) or the drag is interrupted (for example a screen rotation), **Then** the drag preview disappears, the tile is shown again at its initial position, and the layout is unchanged.
7. **Given** app icons A and B, **When** the person drags A onto B and releases before the dwell time of User Story 2 completes, **Then** a folder containing A and B is created at B's place, exactly as before.
8. **Given** a folder tile on the grid and an app icon being dragged, **When** the person releases the app icon on the folder (whether quickly or after holding it there), **Then** the app is added to the folder, exactly as before.
9. **Given** a drag that ended with a tile in a new place, **When** the device restarts or the app updates, **Then** the new arrangement is kept.

---

### User Story 2 - Hover-dwell swap shows where the icon will land (Priority: P1)

While dragging an app icon or a folder tile, the person keeps it over an app icon with about half of the tiles overlapping for half a second to one second. The overlapped app icon moves to the place where the dragged tile started, and an empty space replaces it, showing the person that the dragged tile can be dropped there. Releasing drops the dragged tile into that empty space. If the person keeps dragging over another app icon and waits again, that icon moves into the current empty space and a new empty space appears at its former place, so there is always exactly one empty space marking the landing place. Dragging an app icon over a folder keeps the existing "add to folder" behavior instead of swapping.

**Why this priority**: it is the main new reordering behaviour requested and is needed to make reordering on a full grid and across the dock usable.

**Independent Test**: drag an icon over another app icon, hold it there for about half a second to a second, check that the overlapped icon moves to the dragged icon's original place and an empty space appears where the overlapped icon was, then release and check the dragged icon lands in that empty space.

**Acceptance Scenarios**:

1. **Given** app A at grid cell 1 and app B at grid cell 2, **When** the person drags A so the drag preview overlaps B by at least half for the dwell time (between 0.5 and 1 second) without leaving, **Then** B is shown at cell 1 (A's initial position) and cell 2 becomes an empty space.
2. **Given** that state, **When** the person releases A, **Then** A lands in cell 2, B stays in cell 1, no folder is created, and the result is kept after a restart.
3. **Given** app A being dragged over app B, **When** the person moves away before the dwell time has elapsed, **Then** B stays where it was and no empty space appears; releasing A on B afterwards creates a folder as in User Story 1.
4. **Given** A has already swapped with B, so B is at A's initial cell and the empty space is at B's former cell, **When** the person drags A over another app C and keeps it there for the dwell time, **Then** C moves into the current empty space (B's former cell) and C's former cell becomes the new empty space.
5. **Given** A has swapped with B and the empty space is at B's former cell, **When** the person moves A elsewhere and hovers over no app icon for the dwell time, **Then** the layout does not change and the empty space stays where it is.
6. **Given** A has swapped with B, **When** the person drags A over B again (now at A's initial cell) and keeps it there for the dwell time, **Then** B moves back to its original cell and A's initial cell becomes the empty space (the swap is undone).
7. **Given** app A dragged from a dock slot over a grid app B, **When** the person dwells over B, **Then** B moves to A's dock slot and B's grid cell becomes the empty space; releasing A there places A in the grid cell and leaves B in the dock slot.
8. **Given** app A dragged from a grid cell over dock app D, **When** the person dwells over D, **Then** D moves to A's initial grid cell and the dock slot becomes the empty space; releasing A there places A in the dock slot and leaves D in the grid cell.
9. **Given** A has swapped with B and the person then drags A over another app C and releases before the dwell time, **When** the folder for A and C is created at C's place, **Then** B stays at A's initial cell and the previous empty space stays empty, with no app lost or duplicated.
10. **Given** folder tile F at grid cell 1 and app icon A at grid cell 2, **When** the person drags F over A and keeps it there for the dwell time, **Then** A moves to cell 1 and cell 2 becomes the empty space; releasing F in cell 2 places F there and leaves A in cell 1.
11. **Given** an app icon being dragged over a folder tile, **When** the person keeps it there for longer than the dwell time and then releases, **Then** no swap happens and the app is added to the folder as before.
12. **Given** folder F at grid cell 1 holding app A, and app B at grid cell 2, **When** the person opens F, drags A out over the home grid, holds it over B for the dwell time and releases there, **Then** B moves into A's place in F, F stays at cell 1, A lands in cell 2, and cell 2 was the empty space before release.
13. **Given** that drag-out swap with B has happened, **When** the person cancels the drag instead of releasing, **Then** A is back in F, B is back in cell 2, and F and the grid are unchanged.

---

### User Story 3 - Grid icons shake while a drag is active (Priority: P2)

As soon as a tile is picked up for reordering from the home grid or dock — or, for a drag out of an open folder, once the dragged tile leaves the folder panel — all app and folder tiles on the home grid and in the dock sway gently side to side like a small pendulum, each slightly out of step with the others, as on iOS. The dragged tile itself and tiles inside an open folder do not shake. The moment the tile is dropped or the drag is cancelled, the shaking stops and every tile is upright again. If the device's animations are turned off, the tiles stay still.

**Why this priority**: it is the requested visual cue that the home screen is in reorder mode; reordering itself works without it.

**Independent Test**: pick up an icon on the home grid or dock and watch the home grid and dock: all tiles sway smoothly while the drag stays active (for a drag from an open folder, once the icon leaves the folder panel), the drag preview and any icons inside an open folder do not sway, everything becomes still on drop or cancel, and nothing sways when system animations are turned off.

**Acceptance Scenarios**:

1. **Given** the home screen is idle, **When** the person picks up an app icon or folder tile from the home grid or dock for a drag, **Then** every app and folder tile visible on the home grid and in the dock begins a smooth, repeating pendulum sway around its own centre, with slightly different timing between tiles.
2. **Given** a drag is active, **When** the person moves the drag preview over the grid or dock, **Then** the tiles keep swaying without moving from their cells or slots, and the drag preview does not sway.
3. **Given** a drag is active, **When** the person drops the tile or cancels the drag, **Then** the swaying stops and all tiles are upright within 0.3 seconds.
4. **Given** system animations are turned off, **When** the person drags an icon, **Then** no tile sways at all, while the drag preview, dwell swap, empty space and drop still work.
5. **Given** a drag is active, **When** the person drops the tile on a target or cancels, **Then** the swaying never changes where tiles land or which tile receives the drop.
6. **Given** an app inside an open folder, **When** the person starts dragging it out while the drag preview is still over the folder panel, **Then** the home-grid and dock tiles do not sway; once the dragged app leaves the folder panel over the home screen, they begin to sway.

---

### Edge Cases

- The dwell timer only counts continuous overlap with the same app icon. Moving off the icon, dropping below about half overlap, or moving onto a different icon resets it.
- If the drag preview overlaps two app icons at once, the target is the icon with the greater overlap; on an exact tie, the one under the centre of the drag preview.
- Releasing over an app icon before the dwell time completes keeps today's behaviour: dropping an app icon onto another app icon creates a folder; dropping onto a folder adds the app to it; dropping a folder tile onto an app icon follows its existing rules.
- Dragging an app icon over a folder never starts a dwell swap, no matter how long it stays there; releasing adds the app to the folder under the existing rule. Folder tiles over folder tiles also keep their existing drop rules (no dwell swap).
- Once a dwell swap has completed, the overlapped icon has already moved away, so releasing in that spot drops the dragged tile into the empty space rather than creating a folder or adding to a folder.
- The empty space is an ordinary empty cell or dock slot (no icon or label). Dropping the dragged icon on it places the icon there.
- Hovering over the dragged icon's initial position before any swap does nothing, because it is already empty; after the first swap that position holds the overlapped icon, so dwelling there swaps back.
- Dropping a dragged tile on an empty grid cell, another page or an empty dock slot keeps the existing move rules: dock-slot-to-dock-slot quick drops are no-ops, while a dwell swap between two docked apps creates the empty space and releasing on it places the dragged tile there. Dropping an app on a docked app or folder keeps its folder outcome even when the dock is full.
- Dragging over an empty cell or empty dock slot never starts a dwell timer and never creates an empty space; the empty cell is already a drop position under the existing move rules.
- Completed swaps stay part of the layout if the person then drops the icon somewhere else or on another page (for example on page 2), except that the dragged icon itself lands at the drop target. Cancelling the drag discards all swaps from that drag.
- Paging at a screen edge keeps working during a drag; changing page does not by itself complete a swap, and tiles on the newly shown page sway while the drag stays active, while the dock tiles keep swaying throughout.
- If the drag starts from an open folder, the existing drag-out rules (feature 006) apply and the folder closes once the icon leaves it; the single drag preview and sway apply once the icon is over the home screen. Once over the home screen, the dwell swap and empty space also apply: the overlapped app moves into the dragged app's place in that folder (the folder tile stays in its grid cell), its former grid cell or dock slot becomes the empty space, and releasing drops the dragged app there. Cancelling restores the app to the folder, the overlapped app to its former place, and the folder to its prior contents. A quick drop on a free cell keeps the existing drag-out rule that the folder is removed if its last app was dragged out.
- Apps in the Safe remain non-draggable (feature 008), so none of this feature applies to them.
- Uninstalling or disabling an app, or a new app appearing, during a drag follows the existing layout reconciliation rules.
- Screen rotation, another app coming to the front, or the screen turning off during a drag cancels the drag: all swaps are discarded, the tile returns to its initial position, and the sway stops.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Users MUST be able to reorder an app icon or folder tile by long-pressing it and dragging it to another place on the home grid pages or the dock, including between grid cells, across pages, from grid to dock and from dock to grid, as existing. A long-press that ends without moving MUST still open the item's menu rather than start a drag.
- **FR-002**: While a drag is active, the dragged tile MUST be displayed exactly once, as the drag preview following the finger. Its initial grid cell or dock slot (and its icon inside a folder being dragged out of) MUST NOT show any copy of it for the duration of the drag; there MUST never be two copies of the same dragged tile visible at once.
- **FR-003**: When the drag ends by dropping the tile, the drag preview MUST disappear, the tile MUST appear at the drop destination (or stay at its initial position if dropped back there), and no second copy MUST remain elsewhere.
- **FR-004**: Existing drop rules MUST be kept for drops made before any dwell swap: dropping an app icon on another app icon creates a folder containing both; dropping an app icon on a folder adds it to that folder; dropping on an empty grid cell, another page or an empty dock slot places the tile there; dropping a folder tile follows its existing rules.
- **FR-005**: When the drag preview of an app icon or folder tile overlaps an app icon on the home grid or in the dock by at least about 50% of the target's area continuously for the dwell time, the overlapped app icon MUST move to the dragged tile's initial position and an empty space MUST replace it at its former grid cell or dock slot. The dwell time MUST be within half a second to one second (600 milliseconds). Dragging an app icon over a folder tile MUST NOT trigger a dwell swap; existing add-to-folder rules apply. Folder tiles dragged over folder tiles also keep their existing drop rules. For an app dragged out of an open folder, its initial position is its place inside that folder: the overlapped app moves into that place in the folder, the folder tile stays in its grid cell, and the overlapped app's former grid cell or dock slot becomes the empty space.
- **FR-006**: Before the dwell time has elapsed with continuous overlap, the overlapped app icon MUST stay in its place. Moving the drag preview away, below the overlap threshold, or onto a different app icon MUST reset the dwell timer so the swap only happens after continuous overlap with one target.
- **FR-007**: After the first swap, each further completed dwell swap MUST move the newly overlapped app icon into the current empty space and make its former position the new empty space. There MUST be exactly one empty space created by swaps at any time. Hovering over the app icon now at the dragged icon's initial position and dwelling MUST swap it back, moving the empty space back to the dragged icon's initial position.
- **FR-008**: Releasing while the drag preview is over the empty space (or any empty grid cell or empty dock slot) MUST place the dragged icon there, keep the displaced icons in their new positions, and save the resulting layout like any other move. The empty space MUST no longer exist once the drag ends.
- **FR-009**: Releasing over an occupied app icon before its dwell time has completed, or releasing over a folder tile, MUST apply the existing drop rules (FR-004). Any swaps already completed earlier in the same drag MUST remain part of the resulting layout, except for the dragged tile, which goes to the new drop destination. No app or folder may be lost or duplicated.
- **FR-010**: Cancelling a drag (Back, screen rotation, interruption, or screen turning off) MUST discard all swaps made during that drag, restore the pre-drag layout (including a folder's prior contents for a drag out of a folder), show the dragged tile again at its initial position, and remove the drag preview and any empty space.
- **FR-011**: While any tile drag is active and its dragged tile is over the home screen (for a drag that starts inside an open folder, once the dragged app has left the folder panel), all app and folder tiles visible on the home grid pages and in the dock MUST sway continuously in a smooth pendulum motion around their own centres, with slightly staggered timing between tiles so they do not move in unison. The motion MUST be subtle (each tile rotating no more than about 2–3 degrees from upright, roughly 1.5–2 full left-right cycles per second) and MUST NOT move tiles out of their cells or slots or alter hit-testing, drop targets, or the layout.
- **FR-012**: The drag preview, the empty space, and tiles inside an open folder MUST NOT sway. When the drag ends by dropping or cancelling, the sway MUST stop and all tiles MUST be upright and still within 0.3 seconds; when a grid or dock drag starts, the sway MUST start as the tile is picked up, and for a drag that starts inside an open folder it MUST start once the dragged app leaves the folder panel.
- **FR-013**: When system animations are turned off (reduced motion), tiles MUST NOT sway at all during a drag. All other behaviour of this feature (drag preview, dwell swap for apps or folders over app icons, empty space, folder creation, drop, cancel) MUST still work, without animated transitions.
- **FR-014**: All existing home-screen behaviours MUST continue to work unchanged alongside this feature: tap launch, swipe paging, long-press menus, edge paging during drag, folder open/close and drag-out (feature 006, extended by FR-005 with the dwell swap when over the home screen), the "Move icon" accessible dialog, Safe restrictions (feature 008), Reset/Undo Reset rules (feature 007), and persistence and layout reconciliation across restarts and app updates.
- **FR-015**: Dwell swaps MUST work for app icons or folder tiles dragged over app icons, in both directions between the home grid and the dock, across grid cells and pages, and for apps dragged out of an open folder. The drop outcome of a drag (including completed swaps) MUST survive a restart or app update exactly like existing moves.

### Key Entities

- **Drag session**: the active drag of one tile, holding the dragged tile, its initial position, whether the drag is active, and the drag preview's current position under the finger.
- **Tile position**: a grid cell on a given home page or a dock slot.
- **Dwell target**: the app icon currently overlapped by the drag preview by at least about half of its area, together with the continuous time it has been overlapped.
- **Empty space (placeholder)**: the one grid cell or dock slot vacated by the most recent completed dwell swap, marking the drop destination while the drag stays active.
- **Working layout**: the home arrangement during a drag, including any completed swaps; committed when the tile is dropped, discarded when the drag is cancelled.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In 20 drags covering grid, dock and page moves, 100% of screen recordings show the dragged tile exactly once at every moment of the drag (as the drag preview) and zero copies at its initial position.
- **SC-002**: In 20 of 20 drags to an empty grid cell, dock slot or another page, the tile lands at the drop target with no icon lost or duplicated, and the arrangement survives a restart and an app update.
- **SC-003**: In 20 of 20 trials where the drag preview is held over another app icon with at least about 50% overlap, the overlapped icon moves to the dragged icon's initial position and its former place becomes empty between 0.5 and 1.0 seconds after the overlap begins. In 20 of 20 trials released before 0.5 seconds, no swap happens and dropping an app on an app still creates a folder.
- **SC-004**: After any sequence of 5 dwell swaps, exactly one empty space exists, no app or folder is lost or duplicated, and releasing places the dragged icon in the empty space; in 20 of 20 trials the result survives a restart.
- **SC-005**: In 10 of 10 drags between a dock slot and a grid app icon with a dwell swap, the target icon ends in the dragged icon's initial position and the dragged icon ends in the target's former position on release.
- **SC-006**: In 10 of 10 cancelled drags (Back, rotation, interruption), the layout after cancellation is identical to the layout before the drag, with every tile back in its original position.
- **SC-007**: In screen recordings of 10 drags, 100% show all visible home-grid and dock app and folder tiles swaying smoothly with a measurable pendulum rotation between 0.5 and 3 degrees and non-synchronised phases, the drag preview and any tiles inside an open folder not swaying, and every tile upright and still within 0.3 seconds after drop or cancel.
- **SC-008**: With system animations turned off, 10 of 10 drags show zero tile rotation during the drag, while all dwell swaps, empty spaces and drops still succeed.
- **SC-009**: In 20 of 20 quick drops of an app icon onto another app icon (released before the dwell time), a folder containing both apps is created exactly as before this feature.
- **SC-010**: In 10 of 10 trials dragging a folder tile over an app icon with the dwell, the app moves to the folder's initial position, the folder's former position becomes the empty space, and releasing drops the folder there; in 10 of 10 trials an app held over a folder for longer than the dwell is added to the folder on release with no swap.
- **SC-011**: In 10 of 10 drag-out trials from an open folder, dwelling over a grid or dock app moves that app into the dragged app's place in the folder and shows the empty space at the target's former position; releasing drops the dragged app there, and in 10 of 10 cancelled drag-outs the folder and grid are restored unchanged.

## Assumptions

- "Widget" in the request means the app icon tile/its dragged preview; no home-screen widget support is added (the product intentionally has none).
- The dwell duration is 600 milliseconds, inside the requested half-second to one-second window, and the overlap threshold is about 50% of the target icon tile's area. If two targets qualify at once, the one with the greater overlap is chosen, with the drag preview's centre breaking ties.
- The dwell swap applies to app icons dragged over app icons and folder tiles dragged over app icons, on the home grid and in the dock. An app icon dragged over a folder keeps its existing "add to folder" behaviour and is never swapped by dwelling; folder over folder also keeps existing drop rules (clarified 2026-12-18).
- The sway applies to app and folder tiles on the home grid pages and in the dock; the drag preview, the empty space and icons inside an open folder do not sway (clarified 2026-12-18).
- Drags that start inside an open folder keep feature 006's drag-out rules (including when the folder closes and where the app may land). Once such a drag is over the home screen, the single drag preview, sway, dwell swap and empty space rules also apply; the overlapped app takes the dragged app's place in that folder, and cancelling restores the folder unchanged (clarified 2026-12-18).
- Completed swaps remain in the layout when the person drops the dragged icon on another target or page; only cancellation restores the pre-drag layout.
- The empty space is an ordinary empty cell or dock slot with no icon or label; any existing drop-target highlight may still be shown while the drag preview is over it.
- Sway is purely visual: it does not change cell positions, drag targets, touch targets, saved layouts or accessibility actions such as "Move icon".
- Reduced motion is the device's system "animations off" setting already respected by the launcher; no separate in-app setting is added.
- Existing layouts and persistence formats continue to work; this feature changes interactions and visuals, not the saved arrangement model.
- Previously delivered behaviour (features 001–008) remains in force wherever this specification does not explicitly change it.
