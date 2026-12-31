# Contract: Spacious Home Grid

> **Superseded in part (2026-12-10)** by
> [`005 home-refresh-contract.md`](../../005-classic-ios-home-refresh/contracts/home-refresh-contract.md):
> M3, M4, M6–M10, the dot position in M12 (now `dockIconTop − 0.03H`), M14 (backgrounds are now
> choosable; pure black remains the default) and M16–M18 (single-line labels, equal row/column gaps).

**Feature**: `002-spacious-dark-grid` | **Type**: UI + visual contract
**Supersedes for the changed values**: `001-ios-style-launcher/contracts/home-ui-contract.md`
**Consumers**: implementation, Compose UI tests, Roborazzi goldens, quickstart
pixel checks.

This contract is normative. Values marked *(derived)* come from one
`IosGridMetrics` object; no composable may hold a literal grid value. `W` and
`H` are the safe drawing area after cutout, status bar and navigation insets.
The reference size is **393 × 852 pt** (`density = 1`, `fontScale = 1`).

---

## 1. Visual metrics

| # | Quantity | Rule | Reference (393 × 852) |
|---|---|---|---|
| M1 | Columns × rows | **4 × 4, fixed on every form factor and orientation** | 4 × 4 (16 cells) |
| M2 | Side margin | `0.068 × W` | 26.7 |
| M3 | Column pitch | `(W − 2 × M2) / 4` *(derived)* | 84.9 |
| M4 | Icon edge | `min(0.71 × M3, iconCap)` *(derived)* | 60.3 |
| M5 | Icon corner | continuous squircle, radius `0.2237 × M4`, `cornerSmoothing = 0.6` | 13.5 |
| M6 | Row pitch | `(0.828H − M4 − M12 diameter) / 4` *(derived)* | 159.5 |
| M7 | First row top | `0.055 × H` | 46.9 |
| M8 | Label | max **2** centred lines, font `0.2324 × M4` (`0.165 × M3` at ref), line height `1.18 × font`, `4 × density` gap under the icon, **2-line height reserved on every cell** *(derived)* | font 14.0, line 16.5, block 33.1 |
| M9 | Label truncation | `softWrap = true`, `maxLines = 2`, `TextOverflow.Ellipsis`, width = `M3`, `TextAlign.Center` | — |
| M10 | Dock top | `H − M4 − 0.06H` | 740.6 |
| M11 | Dock cell width | `W / 4` | 98.25 |
| M12 | Page dots | centred; diameter `0.018W`; natural spacing `0.035W`, compacted by `dotSpacingFor(pageCount)` to stay inside `W` (floor `2 × density`); `0.045H` above dock top; active `#FFFFFF`, inactive `#FFFFFF` at 35% | 7.07 / 13.76 / bottom 702.3 |
| M13 | Dots visibility | hidden when `pageCount == 1`; always visible otherwise; full count fits inside `W` | — |
| M14 | Grid surface | **pure black `#000000`**, edge to edge, no wallpaper, gradient or tint | — |
| M15 | Fill order | `CellIndex` `0..15` row-major, top-left anchored, no auto-compaction | — |
| M16 | Label clearance | `M6 − M4 − labelGap − 2 × lineHeight × fontScale`; must be ≥ `4 × density` everywhere and ≥ 10% of M4 at reference | **62.2** (min 6.0) |
| M17 | Font-scale safety | metrics receive `density` and `fontScale`; `iconCap` prevents row overlap at 200% | fontScale 2 at ref → icon 60.3, clearance 29.1 |
| M18 | Short landscape | same 4 × 4; `iconCap` shrinks icon to fit two-line block + clearance above dots and dock | 852 × 393 (fs 1) → icon 38.7, row 67.9, clearance 4.0 |

**Height cap** (M4/M17/M18):

```text
k       = 2 × 1.18 × 0.2324 × fontScale
iconCap = (0.828H − dotDiameter − 4 × (labelGap + minClearance))
          / (4 × (1 + k) + 1)
M4      = min(0.71 × M3, iconCap)
```

`labelGap = minClearance = 4 × density` on every size. Labels are converted with
base density (`sp = px / density`) so system `fontScale` applies, and rendered
with `minLines = maxLines = 2`, `softWrap = true`, `TextOverflow.Ellipsis`,
`TextAlign.Center`, `includeFontPadding = false`, `LineHeightStyle(trim =
None)`, and `useShadow = false` on the `#000000` home grid (keeping `useShadow =
true` as the default for `FolderOverlay`) so `2 × lineHeight × fontScale` is a
hard upper bound on the text box.

**Acceptance**: goldens at 393 × 852, 412 × 915, 360 × 800, and 800 × 1280, plus
`home_longnames_393x852` and `home_font_scale_200_393x852`, match these
proportions within 1 pt. No cell, label, dot, or dock element overlaps another.

---

## 2. Colour contract

| Surface / element | Colour | Notes |
|---|---|---|
| Home background | `#000000` (`HomeBlack`) | both system light and dark mode; edge to edge |
| App and folder names on the home grid | `#FFFFFF` (`HomeLabel`) | both modes; 21:1 contrast |
| Edit-mode `"Done"` button text | `#FFFFFF` (`HomeLabel`) | legible over `#000000` in both modes |
| Page dots (active) | `#FFFFFF` (`HomeLabel`) | fixed, not `onSurface` |
| Page dots (inactive) | `#FFFFFF` at 35% | fixed |
| System status/navigation icons | light on home; auto on role screen | `SystemBarStyle.dark(TRANSPARENT)` when `isDefaultLauncher`, `SystemBarStyle.auto(TRANSPARENT, TRANSPARENT)` on `RoleScreen` |
| Window background (pre-Compose) | `#000000` | avoids any light/tinted flash |
| Open folder popup, context menus, dialogs, snackbars, role screen | `MaterialTheme` | unchanged; not part of the black/white home surface |
| Apps inside open folder popup | theme `onSurface` / `onBackground` | unchanged one-line labels (`maxLines = 1`) |

The black/white pair keeps a contrast ratio ≥ 4.5:1 (actual 21:1).

---

## 3. Label contract

1. A name that fits on one line stays on one centred line.
2. A name that does not fit on one line wraps to a second centred line.
3. A name that does not fit in two lines is ellipsised on the second line; a
   third line is never measured or drawn.
4. Every home-grid cell reserves the height of two lines (`minLines = 2` and
   explicit box clearance), so rows never shift when names differ.
5. The clear gap between the lowest glyph and the next row's icon is at least
   `4 × density` at every supported size and font scale (up to 200%), and at
   least 10% of `M4` at the reference size.
6. Folder icons on the home grid follow rules 1–5. Apps inside the open folder
   popup keep their existing theme colour and one-line labels.

---

## 4. Screen rules

| State | Screen |
|---|---|
| Light system theme | black home, white names, white dots, light system-bar icons |
| Dark system theme | black home, white names, white dots, light system-bar icons |
| 16 grid apps + 4 dock | one page, dots hidden |
| 17 grid apps + 4 dock | two pages, dots visible and accurate |
| Page > 0 restored | same page restored; dots reflect it |
| Landscape | 4 × 4 shrunk via `iconCap`, two-line labels, no overlap with dots/dock |
| 200% font scale | two lines still fit with `>= 4 dp` clearance; no row overlap |
| Folder open | popup keeps system `MaterialTheme` card and 1-line labels; home behind stays black |
| Not default launcher | role screen unchanged (`MaterialTheme` surface, `SystemBarStyle.auto` system icons) |

---

## 5. Interaction contract (unchanged from 001)

All gestures keep their 001 behaviour: tap launch, 300 ms long-press menu,
8 pt drag threshold, edge auto-page at 450 ms, page settle ≤ 300 ms, drop/swap,
folder creation, dock move, back handling, accessible **Move icon** dialog.
Only the page capacity (`16`), row-major range (`0..15`), and initial dock
defaults change.

---

## 6. Test-facing contract

| Contract area | Automated check |
|---|---|
| M1–M12, M16–M18 | `IosGridMetricsTest` at 393 × 852, 852 × 393, fontScale 2 |
| M14, colour pair | `ContrastTest` white-on-black (`21:1`); `darkTheme = true` & `FolderOverlay` theme/1-line check; pixel sampling in quickstart V3 |
| M8–M9, label rules | `home_longnames_393x852` golden + Compose bounds assertion |
| M13 | `HomePagingTest` boundary at 20/21 installed apps; dot width test |
| M15 | `IosGridMetricsTest.cellAt` for `0..15`, `16` = null, RTL mirror cell `0` vs `3` |
| Font scale / landscape | `IosGridMetricsTest` + `ResponsiveLayoutScreenshotTest` |
| Dock defaults | `DockAppResolverTest` + `LayoutEnginePackTest` |
| Capacity / persistence | `LayoutEnginePackTest`, `LayoutSnapshotTest` (16-cell bounds, 100-app round-trip) |
| Gestures | `DragInteractionTest`, `AccessibleMoveTest` (`move_to_1_15`), `TapLaunchTest` |
| Performance | existing `:benchmark` suite (p99, settle, startup) |
