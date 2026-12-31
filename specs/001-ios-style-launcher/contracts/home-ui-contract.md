# Contract: Home Screen UI

> **Superseded in part (2026-12-10)** by
> [`005 home-refresh-contract.md`](../../005-classic-ios-home-refresh/contracts/home-refresh-contract.md):
> the label rules (now single-line TeX Gyre Heros Bold, contract N5/N6) and the "Long-press empty
> area → Enter Edit Home Screen" row (now opens a menu with Edit Home Screen and Background, E1–E2).

**Feature**: `001-ios-style-launcher` | **Type**: UI + visual contract
**Consumers**: implementation, Compose UI tests, Roborazzi golden tests, manual
visual review against a reference iPhone.

This contract is normative for pixel-level behaviour. Values marked *(tunable)*
live in one `IosGridMetrics` object and are validated by golden images.

---

## 1. Visual metrics

All values derive from the **safe drawing area** `gridWidth × gridHeight`
(after cutout, status bar and navigation/gesture insets). No absolute dp values
are allowed in composables.

| # | Quantity | Rule | Reference (393 × 852 pt) |
|---|---|---|---|
| M1 | Columns × rows | 4 × 6, fixed on every form factor and orientation | 4 × 6 |
| M2 | Side margin | `0.068 × gridWidth` | 26.7 pt |
| M3 | Column pitch | `(gridWidth − 2 × M2) / 4` | 84.9 pt |
| M4 | Icon edge | `0.71 × M3` *(tunable)* | 60.3 pt |
| M5 | Icon corner | continuous squircle, radius `0.2237 × iconEdge`, `cornerSmoothing = 0.6` | 13.5 pt |
| M6 | Row pitch | `M3` | 84.9 pt |
| M7 | First row top | `gridTop + 0.055 × gridHeight` | ~47 pt below safe top |
| M8 | Label | 1 line, max 2 allowed heights, `0.165 × M3` font, 18% alpha-safe shadow, 4 pt gap under icon *(tunable)* | ~14 pt |
| M9 | Label truncation | `TextOverflow.Ellipsis`, `maxLines = 1`, width = `M3` | — |
| M10 | Dock top | `dockIconTop` = `gridBottom − M4 − 0.06 × gridHeight` | y ≈ 745 |
| M11 | Dock cell width | `gridWidth / 4` | 98 pt |
| M12 | Page dots | centred, `dotDiameter = 0.018 × gridWidth`, spacing `0.035 × gridWidth`, `0.045 × gridHeight` above dock top; active dot = full on-surface, inactive = 35% alpha | — |
| M13 | Page dots visibility | hidden when `pageCount == 1`, always visible otherwise (no auto-hide) | — |
| M14 | Grid surface | flat colour/very subtle wallpaper; no shadows, gradients or tint behind icons | — |
| M15 | Fill order | `CellIndex` 0..23 row-major, anchored top-left, no auto-compaction | — |

**Acceptance**: golden images at 393 × 852, 412 × 915, 360 × 800, and 800 × 1280
(tablet) must match the reference proportions within 1 dp; the "identical or
nearly identical" judgement (SC-002) is recorded against these goldens by a
panel of 10 iOS-familiar reviewers, with at least 9 concurring.

---

## 2. Interaction contract

| Gesture | Preconditions | Result |
|---|---|---|
| Tap icon | not in edit mode, no drag armed | Launch app (FR-016). Disabled app → snackbar, stay |
| Tap folder | closed folder | Open folder overlay, scale-in from the folder cell (≈ 220 ms) |
| Tap outside folder card / back | folder open | Close overlay, restore page |
| Swipe horizontally | not dragging, folder closed | Page change; dock unaffected; clamped at ends with rubber-band, never past last page |
| Swipe horizontally | folder open | Folder mini-grid page change |
| Long-press (300 ms) icon, release without move | not in edit mode | Context menu: **App info**, **Uninstall**, **Edit Home Screen** (FR-015) |
| Hold + move > 8 dp after 300 ms | any | Begin drag; no context menu (FR-008) |
| Drag over another cell | dragging | Target cell highlighted; ghost follows finger; haptic on pickup and on target change |
| Drag to screen edge, hold 450 ms | dragging | Auto-advance one page, then continue drag |
| Drop on empty cell | dragging | Item moves; the source cell becomes a gap (FR-009) |
| Drop on occupied cell | dragging | Items swap (iOS behaviour); no gap |
| Drop on app | dragging an app | Create folder at target, both apps inside (FR-010) |
| Drop in dock | dragging, dock slot free/occupied | Move or swap; a 5th icon is rejected with a snackbar |
| Drag from dock | dragging | Dock slot empties only after a successful drop elsewhere |
| Long-press folder | closed | Menu: **Rename**, **Delete** (apps return to the first free cells) |
| Long-press empty area | not edit mode | Enter **Edit Home Screen** (jiggle) mode; "Done" exits |
| Back press | page > 0 | Go to page 0 |
| Back press | page 0 / edit mode / folder open | Exit edit mode or close folder; otherwise consume (never leave a blank home) |
| Tap role banner | not default launcher | Request `ROLE_HOME`; re-check on resume |

**Drag timing constants** (single object, tunable): long-press `300 ms`,
movement threshold `8 dp`, edge auto-page dwell `450 ms`, page settle `≤ 300 ms`
(SC-005).

**No widget affordances**: no long-press option, menu entry, dialog, gesture,
empty-cell action or settings screen may offer widgets, widget previews, stacks
or resizing (FR-014).

---

## 3. State → screen rules

| State | Screen |
|---|---|
| `isDefaultLauncher == false` | Role explanation screen (launcher grid not interactive behind it); single primary button + "Open system home settings" fallback |
| `layout.pages.isEmpty()` | Never: minimum one page is guaranteed |
| `apps` empty and layout empty | Empty grid page + dock + (hidden) dots; no error UI, no spinner after load |
| `apps` loading | Neutral placeholder icons (no spinner over the grid) |
| Page > 0 restored after process death | Same page restored from `SavedStateHandle`, dots correct |
| Folder open while its last member is uninstalled | Overlay closes; grid updates; no crash |
| Drag active while rotation/config change | Drag cancelled, layout unchanged, no partial move |
| Suspended app | Icon at 40% alpha + small badge; tap → snackbar naming the profile |

---

## 4. Accessibility contract

- Each icon is a single focusable element: `contentDescription = label`, role
  Button, with the work-profile suffix ("work profile") when applicable.
- Minimum touch target 48 × 48 dp; visual icon may stay at M4.
- TalkBack order matches `CellIndex` order, then dock, then dots.
- Drag has a non-gesture alternative: context menu → **Move icon** → choose page
  and position via an accessible list. This is in scope for P3.
- Large font (200%) and largest display size: labels stay `maxLines = 1`, cells
  never overlap; icons keep M4.
- Colour contrast of labels ≥ 4.5:1 against the grid surface; the launcher uses a
  translucent scrim behind labels when the wallpaper is bright (toggle in
  settings is out of scope).
- Reduced-motion setting: folder open/close and page settle animations become
  instantaneous.
