# UI Contract: Home Grid Polish, Zoom Launch and Folder Drag-Out

Normative values for feature 006. This contract supersedes the matching rows of
`specs/005-classic-ios-home-refresh/contracts/home-refresh-contract.md` (N1–N16, T4). Rows not
named here stay in force. `W` is the safe-area width and `icon` the icon edge, both in px.
Tolerances are ±1 px unless stated.

## G — Grid and margins

| ID | Rule | Spec |
|---|---|---|
| G1 | `ROWS = 5`, `COLUMNS = 4`, `PAGE_CELLS = 20` | FR-017 |
| G2 | `sideInset = 0.0194 × W`; `pitch = (W − 2·sideInset) / 4`, which also sets the dock cell width | FR-019, FR-020 |
| G3 | `icon = min(0.7125 × pitch, iconCap, equalCap)`. The caps are 005 N4 with every hard-coded `5` (rows + dock) replaced by `ROWS + 1` and the `4 × columnPitch` term by `ROWS × columnPitch` | FR-020 |
| G4 | Screen edge → nearest grid or dock icon edge = `1.5 × 0.14375 × W/4` while `icon = 0.7125 × pitch` (always true in portrait on phones). Landscape: the same `sideInset` is added | FR-019, SC-005 |
| G9 | `dockSlotAt(x)` and `cellAt(x)` subtract `sideInset` before dividing by the pitch; x within `sideInset` of either edge maps to the outer slot | FR-020 |
| G5 | Portrait: row gap = top gap = column gap. Landscape: row gap = top gap ≤ column gap (005 rule) | FR-021 |
| G6 | `labelFont = 0.164 × icon`; single line, ellipsis, white, shadow (005 N5–N7 otherwise) | FR-022 |
| G7 | Dock slot `i` icon left = `sideInset + i·pitch + (pitch − icon)/2`. RTL mirrors `i`. The shelf stays full width | FR-020 |
| G8 | Persisted v1 layouts keep every (page, cell). Cells 16–19 start empty. The snapshot version is 2 | FR-018, SC-004 |

## IC — Icon chrome (every app or folder tile: grid, dock, folder, ghost, placeholder)

| ID | Rule | Spec |
|---|---|---|
| IC1 | Rim: squircle stroke `max(1 dp, 0.014 × icon)`, inside the tile outline | FR-012 |
| IC2 | Rim brush: white α 0.85 at the top-left and bottom-right corners, α 0.20 at the top-right and bottom-left, interpolated around the outline. The lighting is not mirrored under RTL | FR-012, Q3 |
| IC3 | Raised shadow: squircle, black α 0.40, offset y `0.06 × icon`, blur `0.18 × icon`, x offset 0 (amended 2026-12-11, owner review variant V2; was α 0.60, blur 0.10). Pressed keeps the ratios α × 0.58, offset ÷ 3, blur × 0.4. Label: shadow α 0.80, offset y `0.04 × icon`, blur `0.06 × icon`, drawn unclipped on API 31+; icon-to-label gap 6 dp (was 4 dp) | FR-013 |
| IC4 | Pressed: shadow α 0.35, offset y `0.02 × icon`, blur `0.04 × icon`; rim α × 0.45; gloss α × 0.5 where a gloss exists (app tiles; folder tiles have none and folder preview mini-tiles get no chrome); the 005 scrim (α 0.35) also applies | FR-014, Q1 |
| IC5 | Raised → pressed transition 60 ms, pressed → raised 160 ms (`FastOutSlowIn`); 0 ms under reduced motion | FR-014, FR-015 |
| IC6 | The chrome is draw-only: hit areas, drag and drop and alignment are identical with and without it. Shadows are never clipped by cell or dock bounds | FR-016 |

## D — Page dots

| ID | Rule | Spec |
|---|---|---|
| D1 | Diameter `0.0225 × W` (+25% over 005) | FR-023 |
| D2 | Edge-to-edge gap `0.028 × W` (−20%), compacted by `dotSpacingFor` when needed | FR-023, FR-025 |
| D3 | Raised bead: shadow (offset y `0.12 d`, blur `0.15 d`, α 0.5), radial body, top specular highlight (α 0.6) | FR-024, Q4 |
| D4 | Current page: opaque white body (white → `#D9D9D9`). Other pages: translucent body (α 0.45 → 0.25) with a 0.5 dp rim | FR-024 |

## F — Folder drag-out

| ID | Rule | Spec |
|---|---|---|
| F1 | Inside an open folder, icons use the `slotGestures` arbitration (004 timings: 300 ms hold, 8 dp). Hold-and-move starts a drag without changing edit mode; hold-and-release opens the menu | FR-001, FR-003 |
| F2 | When the pointer leaves the panel bounds inflated by 24 dp, the folder scrim and panel fade to α 0 over 150 ms (0 under reduced motion) and stop hit-testing. The dragged gesture stays alive. The source cell stays composed at α 0; the overlay's Back handling is off while hidden, and Back cancels the drag. | FR-001 |
| F3 | Drop resolution uses the same resolver as home-grid drags (page cell, dock slot, edge-dwell paging at 450 ms). While `leftFolder` is false there is no drop target, and releasing cancels. Edge-dwell paging also waits for `leftFolder`. | FR-002 |
| F4 | Drop outcomes: research R4 and the data-model engine table | FR-002, FR-004, FR-005 |
| F5 | A refused or cancelled drop leaves the layout unchanged. If the folder is still open, the overlay comes back to α 1 | FR-004 |
| F6 | An app's context menu inside a folder lists **Remove from Folder** and places the app in the first free cell | FR-006 |
| F7 | Every successful change is persisted through the existing layout store | FR-007 |

## L — Launch

| ID | Rule | Spec |
|---|---|---|
| L1 | Launch from a tap uses the strategy chosen in research R1 (S1/S2/S3), from the tapped tile's bounds. The pivot is within half an icon of the icon centre (S3: 9 × 20 pivot grid) | FR-008, SC-003 |
| L2 | No slide-in from an edge whenever S1–S3 is in effect | FR-009 |
| L3 | The launch call still happens synchronously on tap-up (005 T3). Choosing the strategy adds ≤ 1 ms | FR-010 |
| L4 | Global animator or transition scale 0, read fresh at each tap by `MotionSettings` → `ActivityOptions` are omitted | FR-011 |
| L5 | A launch from a folder leaves the folder open | FR-011c |

## R — Return

| ID | Rule | Spec |
|---|---|---|
| R1 | After a launch, the first launcher window-focus gain consumes the `LaunchRecord` once | FR-011a |
| R2 | Shrink: a full-window rounded card (icon colour, centred icon) shrinks into the recorded bounds over 300 ms, `FastOutSlowIn`. Its corner radius goes from 0 to the squircle radius. Touches are not blocked | FR-011a |
| R3 | Fade instead when the R2 validity rule in research fails. No card at all when there is no launch record (apps the launcher did not open) | FR-011b |
| R4 | Animator **or** transition scale 0 (same `MotionSettings` read as L4, at the moment the record is consumed) → no card | FR-011 |
| R5 | For a folder origin, the folder is shown open on return and the card shrinks into the icon inside it | FR-011c |
