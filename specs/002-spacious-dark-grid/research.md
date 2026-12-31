# Research: Spacious Black Home Grid

**Feature**: `002-spacious-dark-grid` | **Date**: 2026-12-10

The feature updates an unreleased launcher from a 4 × 6 grid to a 4 × 4 grid
with two-line labels, a pure-black home surface with white names, and
category-based default dock apps. Every decision below reconciles the codebase
with the clarified specification in `spec.md`, with rejected alternatives
recorded.

---

## D0 — Spec reading: 4 × 4 grid (16 grid apps/page) + 4 separate dock slots

**Decision**: `COLUMNS = 4`, `ROWS = 4`, `PAGE_CELLS = 16`. The four dock slots
remain `DOCK_SLOTS = 4` and sit outside page capacity, so a single page holds
up to **16 grid apps** (17 grid apps start page 2; with a full 4-slot dock, the
installed-app boundary is 20 apps on 1 page and 21 apps on 2 pages).

**Rationale**: Per the Session 2026-12-10 clarification, the user explicitly
selected a 4 × 4 grid (16 grid apps max per page, 17th grid app starts page 2)
with the 4-slot dock excluded from grid page capacity. Deriving `LayoutEngine`,
`HomePage` bounds, `IosGridMetrics`, `PageGrid`, and `MoveIconDialog` from
`COLUMNS`/`ROWS`/`PAGE_CELLS` keeps engine, UI, and hit testing in lockstep (gate
G1).

**Alternatives considered**:
- 3 × 5 (15 cells) — rejected: the user clarified 4 × 4 (16 grid apps max per page).
- Counting dock apps toward page 1's 16 cells — rejected: violates FR-003 ("excluded from grid page capacity").

---

## D1 — Keep current icon size and horizontal gaps; expand vertical row spacing

**Decision**: Keep the existing 4-column horizontal geometry unchanged:
`sideMargin = 0.068 × W`, `columnPitch = (W − 2 × sideMargin) / COLUMNS`,
`iconEdge = min(0.71 × columnPitch, iconCap)`. At 393 × 852, `columnPitch =
84.9 pt`, `iconEdge = 60.3 pt`, and the horizontal clear gap remains `24.6 pt`.

**Rationale**: Per the Session 2026-12-10 clarification, icons keep their current
physical size and horizontal spacing while the reduction from 6 rows to 4 rows
creates substantially more vertical spacing between rows.

**Alternatives considered**:
- Shrinking icons (~10% smaller) to widen horizontal gaps by 25% — rejected by the user in Q2.

---

## D2 — Row pitch comes from the fixed vertical band above dots and dock

**Decision**: Derive the row pitch from the vertical space between `firstRowTop`
and the page-dots/dock band:

```text
dockIconTop = H − iconEdge − 0.06H
gridBottom  = dockIconTop − 0.045H − dotDiameter − 0.012H
rowPitch    = (gridBottom − firstRowTop) / ROWS
            = (0.828H − iconEdge − dotDiameter) / 4
```

At 393 × 852: `rowPitch = 159.5 pt` (was `84.9 pt`, **+87.9%** vs 4 × 6),
`gridBottom = 685.0 pt`, `dockIconTop = 740.6 pt` (unchanged from 001).

**Rationale**: With 4 rows instead of 6, anchoring `rowPitch` to the
dots/dock band turns all freed vertical height into row spacing while
guaranteeing that four rows of icon + two-line label never collide with the
page indicator or dock on short windows.

**Alternatives considered**:
- Keeping `rowPitch = columnPitch` (84.9 pt) — rejected: wastes the vertical space freed by removing 2 rows and fails to provide extra spacing for two-line labels.
- Hard-coded row dp — rejected: breaks tablet/landscape scaling and violates the derived-metrics rule.

---

## D3 — Two-line label budget, proportional to the icon

**Decision**: `labelFontSize = 0.2324 × iconEdge` (which equals `0.165 × columnPitch`
when `iconEdge = 0.71 × columnPitch`), `lineHeight = 1.18 × labelFontSize`,
reserved label block = `2 × lineHeight × fontScale` on every cell (even for
single-line names), and `labelGap = 4 × density` below the icon. The gap
replaces 001's `0.0102 × W` so landscape does not inflate it to 8.7 pt. At
393 × 852 (`fontScale = 1`): font `14.0 pt`, line height `16.5 pt`, block
`33.1 pt`, and clear vertical distance to the next row's icon = **`62.2 pt`**
(SC-004 requires ≥ `6.0 pt` at reference).

The label is rendered with `minLines = maxLines = 2`, `softWrap = true`,
`TextOverflow.Ellipsis`, `TextAlign.Center`, `includeFontPadding = false`, and
`LineHeightStyle(trim = None)`, so `2 × lineHeight × fontScale` is a hard upper
bound on the text box.

**Rationale**: Preserves the 001 label size while allowing two centred lines and
keeping all rows aligned on a single grid baseline regardless of individual
name lengths.

**Alternatives considered**:
- Measuring per-label height dynamically — rejected: rows would shift unevenly and layout would depend on text measurement order.
- Not reserving two lines — rejected: single-line rows and two-line rows would sit on inconsistent vertical spacing.

---

## D4 — Metrics are font-scale aware

**Decision**: `IosGridMetrics` takes `density: Float = 1f` and
`fontScale: Float = 1f`, and caps `iconEdge` so the scaled two-line block +
`minClearance` (`4 × density`) always fits within `0.828H − dotDiameter`:

```text
k        = 2 × 1.18 × 0.2324 × fontScale
iconCap  = (0.828H − dotDiameter − ROWS × (labelGap + minClearance))
           / (ROWS × (1 + k) + 1)
iconEdge = min(0.71 × columnPitch, iconCap)
```

Numeric verification:
- Portrait `393 × 852`, `fontScale = 2.0`: `iconCap = 71.0 pt > 60.3 pt`, so
  `iconEdge` stays `60.3 pt`, `rowPitch = 159.5 pt`, two-line block = `66.1 pt`,
  and clearance = **`29.1 pt`** (well above `4 pt`).
- Landscape `852 × 393`, `fontScale = 1.0`: `iconEdge = iconCap = 38.7 pt`,
  `rowPitch = 67.9 pt`, two-line block = `21.2 pt`, clearance = **`4.0 pt`**.
- Landscape `852 × 393`, `fontScale = 2.0`: `iconEdge = iconCap = 29.6 pt`,
  `rowPitch = 70.1 pt`, two-line block = `32.5 pt`, clearance = **`4.0 pt`**.

**Rationale**: 001 used `Density.toSp()`, which cancels `fontScale`. Converting
with base density (`sp = px / density`) respects the user's accessibility font
scale, and the `ROWS = 4` `iconCap` guarantees zero overlap even in short
landscape windows at 200% font scale.

**Alternatives considered**:
- Cancelling `fontScale` as in 001 — rejected: breaks accessibility text scaling.
- Letting labels clip at 200% in landscape — rejected: violates SC-003/SC-004.

---

## D5 — Label rendering: two centred lines, ellipsis on the second

**Decision**: `IconLabel` accepts `maxLines: Int = 1`, `minLines: Int = 1`, and
`color: Color = MaterialTheme.colorScheme.onBackground`. Home grid calls
(`AppIcon` and `FolderIcon` on `PageGrid`) pass `maxLines = 2`, `minLines = 2`,
and `color = HomeLabel`. Calls inside `FolderGrid` (open folder popup) keep the
defaults (`maxLines = 1`, `minLines = 1`, theme `onBackground`/`onSurface`).
Parameterize `useShadow: Boolean = true` on `IconLabel`: pass `useShadow = false`
on the pure-black home grid so `#FFFFFF` text renders cleanly on `#000000`,
while keeping `useShadow = true` inside `FolderOverlay` over the themed popup card.

Also fix `FolderIcon.kt` so `Spacer(Modifier.height(4.dp))` is inside `if (showLabel)`
and pass `showLabel = false` when `FolderIcon` is rendered in `DockRow`, matching
`AppIcon`.

**Rationale**: Matches FR-005, FR-006, and FR-015 (home grid icons and folders
use two-line centred white labels; open folder popup keeps one-line theme
labels).

**Alternatives considered**:
- Two-line white labels inside `FolderOverlay` — rejected by the user in Q5.

---

## D6 — Fixed black/white home colours; theme kept for popups, dialogs, and role screen

**Decision**: Add `HomeBlack = Color(0xFF000000)` and `HomeLabel = Color(0xFFFFFFFF)`
in `Color.kt`. Apply `HomeBlack` to `HomeSurface`'s background, `HomeLabel` to
grid `AppIcon` and `FolderIcon` labels, the edit-mode `"Done"` `TextButton`, and
`PageDots` (active `100%`, inactive `35%`). Keep `MaterialTheme` on `FolderOverlay`,
`IconContextMenu`, `FolderContextMenu`, `MoveIconDialog`, snackbars, and
`RoleScreen`.

**Rationale**: Satisfies FR-008, FR-009, FR-010, and the Q5 / Assumptions scope
without unexpectedly darkening dialogs, menus, or the role prompt. Fixing
`PageDots` and `"Done"` to `HomeLabel` prevents them from becoming invisible
black-on-black in light mode.

**Alternatives considered**:
- Forcing `darkColorScheme` everywhere — rejected: alters dialogs, menus, open folder overlay, and role screen beyond scope.

---

## D7 — Black window background and forced light system-bar icons

**Decision**: Set `launcher_background` in `colors.xml` to `#000000` and update
`MainActivity` to call `enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))`.

**Rationale**: Eliminates any `#0B0B0F` pre-Compose window flash and guarantees
light status-bar and navigation-bar icons over the always-black home screen even
when the system is in light mode (FR-011).

**Alternatives considered**:
- Default `enableEdgeToEdge()` (`SystemBarStyle.auto`) — rejected: renders dark system icons over black in light mode.

---

## D8 — Initial dock defaults: telephone, SMS, web browser, music player

**Decision**: Add a clean dock-default resolution seam (`DockAppResolver`) on top
of `LauncherAppsSource` / `PackageManager` and pass `preferredDock: List<AppKey?>`
into `LayoutEngine.initialise(installed, preferredDock)`.

Resolution order for slots `0..3` (**telephone**, **SMS**, **web browser**, **music player**):
1. Query the system default app for that category (`RoleManager` / `TelecomManager` / `Telephony.Sms` / `PackageManager.resolveActivity(..., MATCH_DEFAULT_ONLY)`, ignoring the `"android"` disambiguation stub).
2. If no system default is set or launchable, fall back to the first matching installed app for that category (`queryIntentActivities` or `ApplicationInfo.CATEGORY_AUDIO` for music).
3. Match resolved packages back to real `AppKey` entries in the installed-app list (preferring the current user profile, avoiding duplicates across dock slots).
4. In `LayoutEngine.initialise`, fill each slot `i` with `preferredDock[i]` if present in `installed` and unused; then fill any remaining `null` dock slots left-to-right with the next unused apps from `installed` (excluding already-docked apps); then chunk the remaining grid apps by `PAGE_CELLS = 16`.

Declare the needed `<intent>` entries in `AndroidManifest.xml` `<queries>` (`ACTION_DIAL`, `ACTION_SENDTO` `smsto:`, `CATEGORY_APP_MESSAGING`, `ACTION_VIEW` `https:`, `CATEGORY_APP_BROWSER`, `CATEGORY_APP_MUSIC`). No runtime or manifest permissions are added.

**Rationale**: Per Q1 and Q3 clarifications, first-launch initialization puts
telephone, SMS, web browser, and music player in the dock in order, preferring
user defaults and falling back cleanly to category matches and then remaining
installed apps. Keeping resolution outside `LayoutEngine` preserves pure JVM
unit testability (gate G2) and keeps `LayoutEngine.initialise(apps)` backward
compatible when `preferredDock` is omitted.

**Alternatives considered**:
- Hard-coding OEM package names (`com.google.android.dialer`, etc.) — rejected: brittle across Pixel/AOSP/Samsung/test environments and ignores user defaults.
- Leaving missing category slots empty — rejected by the user in Q3.
- Performing `PackageManager` calls inside `LayoutEngine` — rejected: violates pure layout core (gate G2).

---

## D9 — No legacy 4 × 6 migration (unreleased app)

**Decision**: Keep `LayoutSnapshot.CURRENT_VERSION = 1` and do **not** implement
24-cell → 16-cell repagination or version-2 migration. Update `HomeLayout.kt`
validation messages from hard-coded `0..23` to `0 until PAGE_CELLS`
(`"cell index out of 0..${PAGE_CELLS - 1}"`) so the 16-cell invariant is driven
from one constant (gate G1).

**Rationale**: Per Q4 clarification, the app is not released yet, so no real user
has a saved 4 × 6 layout to migrate. Keeping schema v1 avoids dead migration
code while `LayoutSnapshotTest` verifies 16-cell round-trips and persistence
bounds (`0..15`, rejecting `>= 16`).

**Alternatives considered**:
- Bumping to schema v2 and building a token-stream repaginator — rejected per Q4 ("No migration, not released yet").

---

## D10 — Page dots stay inside the grid width

**Decision**: `PageDots` keeps every dot (exact page count) and reduces
inter-dot spacing via `dotSpacingFor(pageCount)` when the natural row would
exceed `gridWidth` (minimum `2 × density` spacing), rather than clipping off-screen.

**Rationale**: At 16 cells per page, 500 installed apps span 32 pages (4 dock +
496 grid = 31 pages × 16 = 496). At 393 pt width, 31 dots with the default
13.76 pt spacing would overflow `gridWidth`; compacting spacing preserves SC-009.

---

## D11 — Test and golden updates

**Decision**:
- Update `IosGridMetricsTest` for `COLUMNS = 4`, `ROWS = 4`, `PAGE_CELLS = 16`,
  reference `columnPitch = 84.9`, `iconEdge = 60.3`, `rowPitch = 159.5`,
  `labelFontSize = 14.0`, `clearance = 62.2`, plus `fontScale = 2.0` and
  `852 × 393` landscape clearance tests (`>= 4 pt`).
- Update `LayoutEnginePackTest` for `PAGE_CELLS = 16`: 20 apps = 1 page (4 dock +
  16 grid), 21 apps = 2 pages (4 dock + 16 + 1), plus preferred-dock ordering and
  missing-category fallback tests.
- Add `DockAppResolverTest` (Robolectric/unit) verifying default-first,
  category-fallback, and unused-slot behavior.
- Update `LayoutSnapshotTest` cell bounds for 16-cell pages (`0..15`, out-of-range
  `16` rejected as corrupt) and 100-app persistence round-trip (`6` pages: `16×5 + 16`
  = `96` grid apps + `4` dock = `100` apps!). Wait: `4 + 96 = 100` → `96 / 16 = 6`
  exact full pages of 16!
- Add `#FFFFFF` on `#000000` (21:1) check in `ContrastTest`.
- Update `AccessibleMoveTest` (`move_to_1_15` instead of `move_to_1_23`),
  `DragInteractionTest` (empty-band `y ~ 0.84f * height`), and `HomePagingTest`
  (20 vs 21 installed apps boundary; `30` apps = `4 + 26` → 2 pages `16 + 10`).
- Re-record the 16 existing Roborazzi goldens (now 4 × 4 on pure black with
  white labels) and add `home_longnames_393x852` (proving two centred lines and
  clearance).

**Rationale**: Keeps tests aligned with the clarified 4 × 4 spec without
weakening assertions.

---

## Open questions

None. All clarifications are resolved and all Technical Context fields are concrete.
