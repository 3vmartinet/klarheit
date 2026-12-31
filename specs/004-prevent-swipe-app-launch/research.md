# Research: Prevent Accidental App Launch During Page Swipes

**Feature**: `004-prevent-swipe-app-launch` | **Date**: 2026-12-10  
**Spec**: [spec.md](./spec.md)

## 1. Root Cause of Accidental App Launches on Icon Swipes

### Decision
Replace the unguarded pointer-up tap fallback in `slotGestures` (`app/src/main/kotlin/dev/klarheit/launcher/ui/components/Gestures.kt`) with an explicit touch-gesture state machine that tracks pointer displacement against `touchSlop`, ancestor consumption, and multi-touch cancellation before allowing `onTap()` or `longPressed` to fire.

### Rationale
Inspection of `Gestures.kt` (lines 62–115) shows two defects that cause swipes originating on an app or folder icon to launch apps or trigger unintended holds:
1. **Ignored pointer consumption on lift**: Line 83 checks `if (change.changedToUpIgnoreConsumed())` and invokes `tap()` whenever `!dragging && !longPressed`. When an ancestor `HorizontalPager` consumes a horizontal drag, `changedToUpIgnoreConsumed()` still returns `true` on finger release (or `change.isConsumed` is only checked on intermediate events at line 94, not if the pager consumes the final move/up frame or if the swipe happened on an edge/boundary).
2. **No pre-long-press movement cancellation**: `total` pointer displacement is only compared against `slop` (`8.dp`) *after* `longPressed` becomes `true` (line 100). Prior to `300 ms`:
   - Any fast swipe or boundary overscroll on the first/last page, snap-back swipe, or vertical swipe where the pointer lifts before an ancestor consumes the event reaches line 89 and calls `tap()`.
   - Any slow swipe lasting `>= 300 ms` in a non-consumed direction (e.g., vertical drag) arms `longPressed = true` mid-swipe, triggering haptic feedback and a context menu or icon drag even though the finger already left the tap tolerance zone.
   - Multi-touch events (`> 1` pressed pointer) do not cancel pending tap/long-press state.

Using `LocalViewConfiguration.current.touchSlop` (matching Android's standard `8 dp` drag threshold used by `HorizontalPager` and `contracts/home-ui-contract.md §2`) to transition any pre-hold gesture with `hypot(total.x, total.y) > touchSlop` into a permanently cancelled state (`MovedCancelled`) guarantees:
- Horizontal swipes, fast flicks, boundary overscrolls, partial snap-back swipes, and vertical/diagonal drags can never fire `onTap()` upon finger release—even if the user reverses back onto the icon before lifting.
- Slow swipes starting on an icon cannot arm `longPressed` after moving past `touchSlop`.
- Stationary taps with natural micro-jitter (`<= touchSlop` and `< 300 ms`, unconsumed) still launch immediately upon release.

### Alternatives Considered
- **Compose `combinedClickable` + `detectDragGesturesAfterLongPress`**: Rejected because `slotGestures` handles tap, stationary 300 ms context menu, and 300 ms + drag pickup within a single continuous gesture stream (required by `DragInteractionTest` and `home-ui-contract.md §2` so the user does not have to lift and re-press to drag).
- **Checking only `change.changedToUp()` (without `hypot(total) > touchSlop`)**: Rejected because boundary overscroll, snap-back, or orthogonal drags may not have their final pointer-up consumed by an ancestor, which would still fire `onTap()`.

---

## 2. Routing Dock-Originated Horizontal Swipes to Home Page Paging

### Decision
Attach horizontal scroll forwarding (bound to the same `pagerState` and `PagerDefaults.flingBehavior` used by `HorizontalPager`) to the stationary `DockRow` container in `HomeSurface.kt` when `!state.editMode && state.drag == null && state.pageCount > 1`, using `ScrollableDefaults.reverseDirection(LocalLayoutDirection.current, Orientation.Horizontal, reverseScrolling = false)` for automatic LTR/RTL parity.

### Rationale
In `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt`:
- `HorizontalPager` (lines 150–212) wraps `PageGrid`, while `DockRow` (lines 214–253) sits in an overlaid sibling `Box` above `HorizontalPager` so dock icons remain visually fixed across pages.
- Because `DockRow` is not inside `HorizontalPager`, horizontal touch drags starting on a dock icon never reach `HorizontalPager`.
- `PagerState` implements `ScrollableState`. Binding `Modifier.scrollable(...)` on the `DockRow` container directly to `pagerState` with the same `flingBehavior` lets Compose's standard `Scrollable` machinery arbitrate `touchSlop`, consume horizontal drags, drive smooth page scrolling/snapping/boundary clamping, and respect `rtl` and `reducedMotion`—while keeping `DockRow` stationary on screen and feeding `change.isConsumed` back to `slotGestures` on dock icons.

### Alternatives Considered
- **Moving `DockRow` inside `HorizontalPager`**: Rejected because items inside `HorizontalPager` scroll horizontally with pages, which violates the fixed-dock requirement (`FR-002` and `home-ui-contract.md`).
- **Custom raw `detectHorizontalDragGestures` calling `pagerState.dispatchRawDelta`**: Rejected because `Modifier.scrollable(state = pagerState, flingBehavior = ...)` reuses Compose's built-in fling velocity, nested scroll, and RTL reversal directly without reimplementing snap/fling physics.

---

## 3. Open Folders, Edit Mode, and Accessibility Parity

### Decision
- **Open folders (`FolderOverlay.kt` / `FolderGrid.kt`)**: Keep `FolderGrid` delegating to `AppIcon` -> `slotGestures` inside `FolderOverlay`'s `HorizontalPager`. Updating `slotGestures` automatically prevents accidental app launches during multi-page folder swipes while preserving tap-to-launch inside folders.
- **Edit mode (`state.editMode == true`)**: Keep `HorizontalPager` (`userScrollEnabled = !state.editMode && state.drag == null`) and `DockRow` horizontal scrolling disabled in edit mode; `slotGestures` still cancels tap/long-press on early movement `> touchSlop` while preserving stationary 300 ms hold + drag reordering.
- **Accessibility**: `AppIcon` and `FolderIcon` expose `semantics(mergeDescendants = true) { onClick { ... } }` independently of pointer gesture arbitration, so TalkBack and semantic `performClick()` remain unaffected.

### Rationale
Centralizing touch arbitration in `slotGestures` avoids duplicating gesture state across `PageGrid`, `DockRow`, `FolderGrid`, `AppIcon`, and `FolderIcon`.

### Alternatives Considered
- **Separate gesture detectors for grid, dock, and folder icons**: Rejected because it duplicates touch-slop and long-press timing logic and increases regression risk.

---

## 4. Verification Strategy

### Decision
Verify all requirements using both fast JVM Compose UI tests (`app/src/test`, Robolectric + `createComposeRule`) and instrumented Android UI tests (`app/src/androidTest`, `HomePagingTest`, `DragInteractionTest`, `TapLaunchTest`), covering:
1. Horizontal swipes (slow drag, normal swipe, fast flick) starting directly on grid app icons, folder icons, and dock icons (LTR & RTL).
2. Boundary overscrolls on page 0 and the last page starting on an icon.
3. Short/partial swipes `> touchSlop` that snap back to the starting page (including reversing direction back onto the icon before lift).
4. Vertical/diagonal drags and slow swipes `> touchSlop` before 300 ms (verifying neither tap nor context menu/drag fires).
5. Multi-page open folder swipes starting on an icon inside `FolderOverlay`.
6. Intentional taps (stationary and with sub-slop micro-jitter `<= touchSlop`), 300 ms stationary context menu, and 300 ms + drag reordering regression checks.
7. Multi-touch cancellation while pressing an icon.
8. Existing JVM unit tests and Roborazzi golden screenshot verification (`verifyRoborazziDebug`) to confirm zero visual or layout regressions.
