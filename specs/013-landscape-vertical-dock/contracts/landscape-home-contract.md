# Contract: Landscape Home, Folder Previews and Single Drag Image (013)

Normative for tests. Pixels are safe-area pixels unless "physical". "Landscape" = safe area wider than
tall. Portrait rules of features 005/006/012 stay in force except where this contract says otherwise.
Supersedes, in landscape only: 006 G1 (5 rows), 005/006 dock placement at the bottom, 006 D1–D4 dot
row placement (bead look unchanged), 012 G1–G4 divider position/orientation (look unchanged).
Supersedes in both orientations: 008 FR-006's letter tiles in folder previews.

## Landscape geometry (L)

| ID | Rule |
|----|------|
| L1 | The grid has exactly 4 rows and C columns (e.g. 852 × 393 → 6, 1280 × 800 → 5, 560 × 360 → 4), C = clamp(⌊gridAreaWidth / portraitColumnPitch⌋, 4, 6), where portraitColumnPitch is the portrait column pitch of a window whose width is the full window's short side S. |
| L2 | The dock is one column of 4 slots at the start edge (left; right in RTL); slot k's icon top equals grid row k's icon top (± 1 px); slot order top → bottom = portrait start → end. No dock icon, label or hit area lies outside that start-edge column. |
| L3 | Order from the start edge: dock column, divider line, dots column, grid area, with no overlaps (the divider line is the highlight + seam strip at `dockDividerX`; the band's inner shadow may lie over the dock column up to `dockInsetX`, L6); all inside the safe area except the divider band (L6). |
| L4 | Landscape `iconEdge` ≤ the device's portrait `iconEdge`; 4 rows with labels fit at 200% font scale without clipping. |
| L5 | Dots: one vertical line, beads as 006 D3/D4, diameter `0.0225·S` and spacing `0.028·S` (S = the full window's short side), i.e. within 1 dp of the device's portrait dots and never scaled by the window width; centred on the dots column and vertically centred in the safe height; spacing compacted so all dots fit the safe height. |
| L6 | Divider (012 look): a vertical band at `dockDividerX`: 1.5 dp highlight on the grid side, 1 dp seam on the dock side, inner shadow 0.30 → 0.10 at 45% → 0 ending at the dock icons' horizontal middle; spans the physical top to bottom edge under vertical safe-area insets; mirrored in RTL; nothing drawn on the grid side of the highlight. |
| L7 | Wider than 6 columns' worth: still 6 columns, extra width widens the pitch. Narrower than 4 columns at portrait pitch: 4 columns, icons capped at `ICON_RATIO·pitch`. |
| L8 | Hit testing: `cellAt` and `dockSlotAt` return the landscape cell/slot whose rect contains the point; cell rects and slot rects never overlap. |

## Page mapping (M)

| ID | Rule |
|----|------|
| M1 | C ≥ 5: landscape page i shows portrait page i; portrait cell k ↔ landscape cell k (k < 20). C = 6: landscape cells 20–23 are empty and never drop targets. |
| M2 | C = 4: portrait page p → landscape page (p, 0) with cells 0–15, followed by (p, 16) with cells 16–19 only when one of them is occupied; continuation cell k ↔ portrait cell 16 + k. |
| M3 | A drop on landscape (page, cell) is saved as `SlotLocation.Page(portraitPageOf(page), portraitCellOf(page, cell))`; unmapped cells are no target. |
| M4 | Rotation never writes the layout; after N rotations the saved layout equals the starting one; every item is visible exactly once per orientation. |
| M5 | After a rotation the visible page is `firstLandscapePageOf(p)` (to landscape) or `portraitPageOf(page)` (to portrait), p being the page in view. The pager is re-synced from the ViewModel only when `portraitPageOf(pagerPage) != currentPage`; Back and double tap use the landscape pager index. |
| M6 | Every page cell identifier emitted in landscape (drag source, long-press, launch origin, test tag) is in portrait terms: `(portraitPageOf(page), portraitCellOf(page, cell))`. |
| M7 | Every page number the drag pipeline and the ViewModel receive is a portrait page (`hover.page` / `portraitPageOf(pagerPage)`); edge dwell clamps to the landscape page count; the dots and the dock pager gesture use the landscape page count. |
| M8 | When the `LandscapePages` list changes (a continuation appears or disappears, pages added or removed) the pager keeps showing the same `LandscapePage` (portrait page + offset) at its new index, or `firstLandscapePageOf(currentPage)` when it no longer exists. |
| M9 | Unmapped landscape cells (6-column cells 20–23, continuation cells 4–15) carry no `cell_` identifier, are not drag sources or drop targets, and behave as empty space. |

## Paging (P)

| ID | Rule |
|----|------|
| P1 | Landscape: swipe up → next page, swipe down → previous; the page moves vertically; horizontal swipes never change the page. Snap distance 1, 220 ms settle (snap with reduced motion), as portrait. |
| P2 | Landscape edge dwell: a dragged item held 450 ms within 36 dp of the grid area's top/bottom pages up/down; RTL does not flip it. |
| P3 | Portrait paging is unchanged (horizontal). |

## Drag image (D) — both orientations

| ID | Rule |
|----|------|
| D1 | From drag start to drop/cancel, the dragged app/folder is drawn only as the drag ghost: its source cell, dock slot or folder tile is fully transparent (pixels equal the background), label included. |
| D2 | A drag out of a folder also removes the app from that folder icon's preview while the drag lasts. |
| D3 | After a valid drop the item is drawn once at the target; after a cancel or rejected drop it is drawn once at the source. A rotation during a drag always cancels it (never drops), even though the source composable is disposed. |
| D5 | Hidden sources expose no semantics while hidden (one accessible node for the dragged item: the ghost or none). |
| D4 | The source keeps receiving the running gesture (the drag never ends because its source was hidden). |

## Folder previews (F) — both orientations

| ID | Rule |
|----|------|
| F1 | Each occupied preview tile shows the app's icon bitmap (IconLoader, current icon style) clipped to the tile squircle; no text glyph is drawn in any folder icon. |
| F2 | Tile count, size, gap, inset and order unchanged (2 × 2 for 1–4 apps, else 3 × 3, row-major). While an app is dragged out of the folder, the preview is computed from the remaining apps (compacted; grid size by the remaining count). |
| F3 | Until the bitmap is loaded the tile shows `placeholderColor(packageName)`; afterwards the 011 rule applies (transparent behind edited icons). Empty tiles: white α 0.08. |
| F4 | The same previews are used on pages, in the dock and in the drag ghost. |

## Label protection (LP) — both orientations (added 2026-12-30, amended after round-4 analysis)

| ID | Rule |
|----|------|
| LP1 | With an image background (iOS 6, iOS 4) on API ≥ 31, every name drawn by `HomeSurface` over the image (page apps and folders, dock) draws a centred dark halo under the text in addition to the drop shadow (the halo copy exposes no semantics: one text node per name); names in `FolderOverlay` and `SafeOverlay`, on Black and on API 29–30 draw no halo (`IconLabel` output identical to the pre-013 label). |
| LP2 | Ring gain: mean Rec.601 luma (sRGB values) of the pixels 1–2 dp outside the strokes is ≥ 20% lower than in the unprotected render, on the iOS 4 and iOS 6 images (stroke mask from a render of the text alone). |
| LP3 | Subtle: pixels more than 4 dp from any stroke equal the unprotected render (± 2 levels), ellipsised labels included; no box, band or hard edge. |
| LP4 | Changing the background toggles the halo on the next frame; the halo alpha follows `textAlpha` (0 hides it). |
