# Contract: Icon Drag Reorder Feedback (009)

Each row is a behaviour a test pins. Test tags in `code` style are the ones UI tests use;
`TileSwayAngle` is the new semantics key exposing a tile's current sway rotation in degrees.

## Drag preview and existing drops (D)

| ID | Given / When | Then |
|----|--------------|------|
| D1 | An app icon on a grid page is lifted for a drag | `drag_ghost` exists; the app's `icon_` node does not exist anywhere on the grid/dock; its initial `cell_p_c` holds no tile or label; working layout has source cell empty. |
| D2 | An app icon in the dock is lifted for a drag | `drag_ghost` exists; the dock slot contains no icon node; the rest of the dock/grid stays. |
| D3 | A folder tile is lifted for a drag | `drag_ghost` exists; `folder_<id>` node is absent from its grid/dock slot; the cargo folder's apps are unchanged and restored on cancel. |
| D4 | An app is dragged out of an open folder | Its source folder cell shows no copy (no duplicate icon); `drag_ghost` exists; overlay remains open until `leftFolder` becomes true, then `folder_overlay_hidden`. |
| D5 | Quick drop on an empty grid cell, another page, or an empty dock slot from a grid slot or folder | Lifted tile lands there; source becomes empty; no other app lost/duplicated; result saved once. |
| D6 | Quick drop app on app (before dwell) | Creates a folder at the target place (page cell or dock slot, including on a full dock) with apps `[target, dragged]`; existing folder naming from the dragged app and working-layout target app; no swap/placeholder created. |
| D7 | Quick drop app on folder (including after >600 ms) | App appended to folder (including a docked folder on a full dock); no dwell swap; empty target placeholder never appears. |
| D8 | Quick drop folder tile on app/folder before dwell | Existing folder-over-X swap positions (page-grid cells and page↔dock; DockSlot→DockSlot keeps existing no-op/refusal); no dwell swap/placeholder. |
| D9 | Folder drag-out quick drop on free cell/dock/app/folder/own folder | Existing 006 outcomes unchanged: free cell places app and removes emptied source folder; dock places app; app creates new folder; folder merges; own folder refuses/restores. |
| D10 | Hold and release without moving | Existing item/folder menu opens; no drag session, preview or sway starts. |
| D11 | Drag starts while another drag is active | Second start is ignored; only one preview/session exists. |
| D12 | Quick drop between dock slots without swaps (app on an empty dock slot not the placeholder; folder on any dock slot) | Existing no-op/refusal: layout unchanged, no app lost/duplicated. App-on-dock-app/folder still creates/appends even if the dock is full. |

## Dwell swap (W)

| ID | Given / When | Then |
|----|--------------|------|
| W1 | Drag app A over grid app B with ≥50% overlap continuously for 600 ms | B moves to A's initial cell; B's former cell becomes the empty placeholder; working layout shows B at source and nothing at B's cell; `state.drag.placeholder` equals B's former cell. |
| W2 | Release A while over the placeholder after W1 | A lands in the placeholder; B stays at A's initial cell; no folder is created; one save; no placeholder remains. |
| W3 | Move A away, below 50% overlap, or to another app before 600 ms; then release on B | No swap/placeholder; quick drop follows D6/D7/D8; timer restarted for any new target. |
| W4 | After W1, drag A over app C and dwell 600 ms | C moves into the current placeholder (B's former cell); C's former cell becomes the new single placeholder; B stays at A's initial cell. |
| W5 | After any swap, hover over no app icon (empty/band) for >600 ms | No layout change; placeholder stays where it is. |
| W6 | After W1, hover over B (now at A's initial cell) for 600 ms | B moves back to its original cell; A's initial cell becomes the placeholder (swap undone). |
| W7 | Drag app from dock over grid app, grid app over dock app, or dock app over dock app, and dwell | Target app moves to dragged app's initial dock/grid/dock slot; target's former slot becomes placeholder; release places dragged app there. |
| W8 | Drag folder tile F over app A and dwell 600 ms | A moves to F's initial cell; F's former cell becomes placeholder; release places F there with folder contents unchanged. |
| W9 | Drag app over folder tile for any duration | No swap/no placeholder; release adds app to folder (D7). |
| W10 | Drag folder tile over folder tile | No dwell swap; existing D8 drop rules on release. |
| W11 | Dwell with two app icons ≥50% overlapped | Greater overlap wins; exact tie picks the icon whose rect contains the preview centre (pointer); final deterministic fallback grid then dock/lower index. |
| W12 | Boundary: 49% overlap or <600 ms continuous | No swap; exactly 50% and 600 ms continuous swaps. |
| W13 | Edge-page during drag (including a grid-source drag turned two or more pages away), then dwell on an app there | Drag stays active with its source gesture owner composed; visible page app can swap; changing page alone never completes a swap; off-screen targets are not considered. |
| W14 | Folder-source drag while still inside the folder panel overlaps grid apps | No drop target, no dwell candidate/swap until `leftFolder` is true. |
| W15 | Folder-source drag after leaving panel: dwell over grid/dock app B | B moves into dragged app A's exact place in the folder (folder tile stays in its cell); B's former grid/dock slot becomes placeholder; release places A there and folder stays with B; folder app order puts B in A's place. |
| W16 | Cancel after W15 | Folder contains A at its original place/order again, B is back at its former slot, grid/dock unchanged. |
| W17 | Any sequence of 5 completed swaps | Exactly one placeholder (`hole`), every non-dragged item appears once, no folder/app lost or duplicated; release on placeholder places dragged item there. |

## Commit, cancel and persistence (C)

| ID | Given / When | Then |
|----|--------------|------|
| C1 | After W1, quick drop A on another app C (before C's dwell, including B now at A's initial cell) | New folder at C's place contains `[C, A]` with its name derived from A and the working-layout target app C (not committed-layout occupants); B stays at A's initial cell; previous placeholder stays empty; no app lost/duplicated. |
| C2 | After W1, drop A on a folder | A appended to folder; B stays at A's initial cell; previous placeholder stays empty. |
| C3 | After W1, drop dragged folder tile on app/folder | Target moves into current hole; folder lands at target; no placeholder remains; no item lost. |
| C4 | After W1, drop A on an empty page cell or an existing-rule-allowed dock slot other than the placeholder | A lands there; B stays at initial; previous placeholder stays ordinary empty slot; saved. |
| C5 | No swaps; drop A back at its initial cell | Layout/window unchanged; no duplicate; no unnecessary save required. |
| C6 | Cancel (Back, rotation, `ON_STOP`/screen off, gesture cancellation) with or without swaps | Layout content identical to pre-drag (pages, dock, folders, safe); preview/placeholder gone; source tile visible again; no save. |
| C7 | Refused/null drop (release on band, existing-rule refusal such as a page item/folder tile move onto a full dock, folder-source own folder tile) | All swaps discarded; pre-drag layout restored; existing "The dock is full" snackbar when target is a full dock and no change was committed; no app lost. |
| C8 | Successful drop with swaps | Saved once user-initiated through layout repository; fresh repository/restart/app update reads same arrangement (pages, dock, folders); revision bumped once. |
| C9 | Installed apps reconcile/uninstall/new app during drag | Active drag cancelled first (swaps discarded, pre-drag restored), then existing reconcile rules apply on committed layout. |
| C10 | `onDragUpdate` during drag | Committed/persisted layout unchanged; only displayed working layout and pointer/hover update. |
| C11 | Reset/Safe/edit guards | Reset blocked while drag active; Safe apps never dragged; entering edit mode cancels any active drag/session, restores the pre-drag layout (discarding swaps) and saves nothing; existing rules preserved. |

## Sway (Y)

| ID | Given / When | Then |
|----|--------------|------|
| Y1 | Any grid/dock tile drag starts | All app/folder tiles on visible grid page(s) and dock sway: `TileSwayAngle` magnitude between 0.5° and 3° peak (max 2°), full cycle ≈600 ms (1.5–2 cycles/s). |
| Y2 | Sway runs across tiles | Phases are staggered/deterministic per slot so tiles are not synchronised; grid and dock both sway. |
| Y3 | Drag preview, placeholder, open-folder tiles/Safe | `drag_ghost` not swaying; placeholder has no tile; `FolderGrid` icons have zero sway. |
| Y4 | Folder-source drag | No sway while `leftFolder` false (inside panel); grid+dock sway immediately once `leftFolder` true. |
| Y5 | Edge-page to a new page while dragging (including a grid-source drag two or more pages away) | Drag stays active; newly visible page tiles sway; offscreen source pages kept composed do not sway; dock tiles keep swaying throughout. |
| Y6 | Drop or cancel ends drag (outside edit mode) | Sway stops; all tiles are upright (`TileSwayAngle == 0`) and still within 0.3 s (150 ms return). |
| Y7 | System animations off (`reducedMotion`) | Zero tile rotation for the entire drag; preview, dwell swap, placeholder, drop and cancel still work unchanged. |
| Y8 | Sway active while hovering/drop target changes | Cell/slot layout, hit-testing, drop target resolution and saved layout unchanged; sway never moves where tiles land. |
| Y9 | Edit mode without drag | Existing edit-mode jiggle remains; during a drag sway overrides it; drag preview never jiggles. |

## Persistence and compatibility (P)

| ID | Given / When | Then |
|----|--------------|------|
| P1 | Layout snapshot format | Still schema v3; existing v1/v2/v3 fixtures decode unchanged; no new persisted field. |
| P2 | Existing home behaviours | Tap launch, swipe paging, edge paging (450 ms), long-press menus, folder open/close, Move icon, Safe, Reset/Undo pass existing tests. |
| P3 | No-widget constraint | `:app:checkNoWidgetSupport` passes; no widget/AppWidget APIs introduced. |
