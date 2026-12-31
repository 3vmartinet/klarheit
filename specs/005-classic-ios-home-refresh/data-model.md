# Data Model: Classic iOS Home Screen Refresh

**Feature**: `005-classic-ios-home-refresh` | **Date**: 2026-12-10

## 1. HomeBackground (persisted)

The user's chosen launcher background.

| Field | Type | Rules |
|---|---|---|
| value | enum `HomeBackground { BLACK, IOS6, IOS4 }` | Default `BLACK`. Unknown or missing stored values decode to `BLACK`. |

- **Storage**: Preferences DataStore file `settings`, key `home_background` (string = enum name).
- **Source of truth**: `SettingsRepository.background: Flow<HomeBackground>`, collected only by
  `HomeViewModel` into `HomeUiState.background` (research.md §R5, amended). The latest value is
  read on every start (FR-014, SC-007).
- **Asset mapping**:
  - `BLACK` → solid `#000000`, no image.
  - `IOS6` → `R.drawable.wallpaper_ios6` (2048 × 2048 source, center crop).
  - `IOS4` → `R.drawable.wallpaper_ios4` (1920 × 2880, upscaled from 640 × 960, center crop).
- **Transitions**: Any value → any value, via the background picker. The change applies on the
  next frame and the write is persisted asynchronously. A failed write keeps the in-memory choice
  for the session and logs to `AppDiagnostics`.

## 2. EmptyAreaMenuState (transient UI state, held in `HomeSurface`)

It is held with `rememberSaveable` inside `HomeSurface`, not in the ViewModel, using a custom `Saver` that stores the anchor as two floats (`Offset` can't go in a Bundle). The class and its Saver live in `ui/home/EmptyAreaMenu.kt`. That way stateless test
harnesses that render `HomeSurface` with fixed state and `HomeActions` (for example
`DragInteractionTest.TestHome`) still open the menu. Only its outcomes reach the ViewModel, through
`HomeActions.onEditModeChanged(true)` and `HomeActions.onBackgroundChosen`.

| Field | Type | Rules |
|---|---|---|
| anchor | `Offset?` | Root position of the long-press. `null` means the menu is closed. |
| pickerOpen | `Boolean` | True while the background bottom sheet is shown. |

**State machine**:

```text
Closed ──long-press empty (not edit mode)──▶ MenuOpen(anchor)
MenuOpen ──"Edit Home Screen"──▶ Closed + editMode = true
MenuOpen ──"Background"──▶ PickerOpen
MenuOpen ──tap outside / back──▶ Closed
PickerOpen ──tap thumbnail──▶ PickerOpen (background applied + persisted)
PickerOpen ──back / swipe down──▶ Closed
```

A long-press on empty space while `editMode == true` does not open the menu.

## 3. IosGridMetrics (derived, not persisted). Changed fields

All values are in pixels and derived from `W × H` (the safe drawing area), `density` and
`fontScale`. The normative formulas and reference values are in
[contracts/home-refresh-contract.md](./contracts/home-refresh-contract.md).

| Field | Change |
|---|---|
| `iconEdge` | `min(0.7125 · columnPitch, iconCap, equalCap)` with the new `iconCap` and `equalCap` (contract N3/N4; was `0.71 ×` the inset pitch). |
| `labelFontSize` | `0.178 · iconEdge` (was `0.2324 · iconEdge`). |
| `labelLineHeight` | `1.18 · labelFontSize`. A single line is now reserved (was two). |
| `columnGap` | **new**: `columnPitch − iconEdge`. |
| `rowGap` | **new**: `min(columnGap, (dotsTop − minGap − 4·tile) / 4)`. |
| `firstRowTop` | `rowGap` (was `0.055 · H`). |
| `rowPitch` | `iconEdge + labelGap + labelLineHeight·fontScale + rowGap`. |
| `dockIconTop` | `H − 0.02H − labelLineHeight·fontScale − labelGap − iconEdge`. |
| `dotsBottom` | `dockIconTop − 0.03H`. |
| `labelClearance` | Redefined for single-line labels as `rowPitch − iconEdge − labelGap − labelLineHeight·fontScale` (= `rowGap`). It was the two-line clearance. |
| `shelf*` | **new**: `shelfBackY`, `shelfFrontY`, `shelfLipHeight`, `shelfBackInset`, `reflectionHeight`. `shelfBackY` and `shelfFrontY` are measured **from `dockIconTop`** (the dock row's top), so the absolute contract values S1/S2 are `dockIconTop + shelf*Y`. |
| `pressedScrimAlpha` | **new constant**: `0.35`. |

Unchanged: `columnPitch = dockCellWidth = W/4`, `gridLeft = 0`, `labelWidth = 0.94 · columnPitch`,
RTL mirroring, and 4 × 4 capacity.

## 4. LaunchRequest (transient)

| Field | Type | Rules |
|---|---|---|
| app | `InstalledApp` | Must be enabled and not suspended (existing checks). Requests made while `editMode` is true are dropped (contract T7). |
| sourceBounds | `android.graphics.Rect` (window px, relative to the root `ComposeView`) | The icon tile's bounds at tap time, from `positionInWindow`. `HomeScreen`'s tap lambda wraps it with the current root view as `LaunchSource(view, boundsInView)` and passes that to the ViewModel, which never stores a View (contract T4). |
| tappedAtUptimeMs | `Long` | Uptime of the up event (`PointerInputChange.uptimeMillis`, passed from `slotGestures` through the tap callback). Used by the re-launch guard and the latency check. |

**Re-launch guard**: A second request for the same `AppKey` within 500 ms of the previous **successful launch** is
dropped. Ignored requests (role not held, edit mode, disabled or suspended) do not arm the guard.

**Accessibility path**: The semantics `onClick` action (TalkBack, 004 G9) supplies the tile's current
bounds and `SystemClock.uptimeMillis()` as `tappedAtUptimeMs`, and is subject to the same guard.
