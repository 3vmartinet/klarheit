# Data & Gesture State Model: Prevent Accidental App Launch During Page Swipes

**Feature**: `004-prevent-swipe-app-launch` | **Date**: 2026-12-10  
**Spec**: [spec.md](./spec.md)

This feature introduces no persistent data entities, storage schemas, or layout model changes. Its core domain model is the **transient per-touch gesture state machine** inside icon touch arbitration (`slotGestures`) and its interaction with horizontal page scrolling.

---

## 1. Transient Entity: Icon Touch Gesture (`GesturePhase`)

Represents the lifecycle of a single pointer sequence starting with a touch-down on an `AppIcon` or `FolderIcon`.

| Field / Attribute | Type / Domain | Description |
|---|---|---|
| `primaryPointerId` | Pointer identifier | The initial finger pointer tracked from touch-down (`awaitFirstDown`) |
| `downPosition` | 2D offset `(x, y)` | Initial touch coordinates relative to the icon bounds |
| `downTimestampMs` | Milliseconds | Timestamp of initial touch-down used for the 300 ms hold threshold |
| `totalDisplacement` | 2D delta `(dx, dy)` | Cumulative movement vector from `downPosition` across pointer moves |
| `touchSlopPx` | Positive float | Movement tolerance (`LocalViewConfiguration.current.touchSlop`, ~8 dp) distinguishing tap jitter from a swipe/drag |
| `phase` | Enum (`Pending`, `Cancelled`, `LongPressed`, `Dragging`, `Completed`) | Current arbitration phase for the active gesture |

---

## 2. State Transitions & Validation Rules

```text
  [Touch Down]
       │
       ▼
  ┌─────────┐   move > touchSlopPx (before 300 ms)   ┌───────────┐
  │ Pending ├───────────────────────────────────────►│ Cancelled │
  └────┬────┘   OR pointer consumed by ancestor      └─────┬─────┘
       │        OR multi-touch (>1 pointer pressed)        │
       │        OR pointer cancelled / missing             │ pointer up
       │                                                   ▼
       │                                              (no-op: no tap,
       │                                               no long-press,
       │                                               no drag)
       ├──► pointer up (unconsumed, <= touchSlopPx, < 300 ms) ──► [Completed: Tapped] -> onTap()
       │
       └──► elapsed >= 300 ms (still unconsumed & <= touchSlopPx)
                │
                ▼
         ┌─────────────┐  pointer up (no drag)  ┌─────────────────────────────┐
         │ LongPressed ├───────────────────────►│ Completed: ContextMenuFired │ -> onLongPress()
         └──────┬──────┘                        └─────────────────────────────┘
                │
                │ move > dragSlop (8 dp)
                ▼
         ┌──────────┐   pointer up / cancel     ┌─────────────────────┐
         │ Dragging ├──────────────────────────►│ Completed: DragDone │ -> onDragEnd()
         └──────────┘                           └─────────────────────┘
```

### Invariants Derived from Functional Requirements

- **FR-001 (Tap suppression on movement)**: Once `hypot(totalDisplacement.x, totalDisplacement.y) > touchSlopPx` while `phase == Pending`, `phase` transitions irreversibly to `Cancelled`. Even if the finger later moves back over the original `downPosition` before lifting, `phase` remains `Cancelled` and `onTap()` MUST NOT execute.
- **FR-002 / FR-003 (Ancestor consumption & boundary/snap-back swipes)**: If `change.isConsumed` becomes `true` while `phase == Pending`, or if on pointer-up `change.changedToUp()` is `false` (meaning an ancestor pager/scrollable consumed the up or drag), `phase` transitions to `Cancelled` and `onTap()` MUST NOT execute.
- **FR-004 (Stationary tap preservation)**: If `phase == Pending`, `change.changedToUp()` is `true` (not consumed), `hypot(totalDisplacement) <= touchSlopPx`, and `elapsed < 300 ms`, `onTap()` fires immediately upon release.
- **FR-005 (Hold & drag arbitration)**: `LongPressed` may only be entered when `phase == Pending`, `elapsed >= 300 ms`, `hypot(totalDisplacement) <= touchSlopPx`, and `!change.isConsumed`. Early movement `> touchSlopPx` transitions `Pending -> Cancelled`, suppressing both `onTap()` and `onLongPress()`/`onDragStart()`.
- **FR-006 (Multi-touch & interruption safety)**: If `event.changes.count { it.pressed } > 1` while `phase == Pending`, or if the gesture exits via cancellation/disappearance before normal `changedToUp()`, `phase` becomes `Cancelled` (with `onHoldEnd()`/`onDragEnd()` cleanup only if `LongPressed`/`Dragging` had already started).

---

## 3. Dock-to-Pager Scroll Coupling

| Participant | State / Precondition | Behaviour |
|---|---|---|
| `DockRow` horizontal scroll bridge | `!editMode && drag == null && pageCount > 1` | Forwards horizontal drag and fling gestures (respecting `LayoutDirection.Rtl`) to `HorizontalPager`'s `PagerState`; dock items remain visually stationary |
| `DockRow` icon `slotGestures` | User swipes horizontally on a dock icon | `DockRow`'s `scrollable` modifier consumes the horizontal drag; icon `slotGestures` sees `change.isConsumed` / `> touchSlopPx`, enters `Cancelled`, and never calls `onTap()` |
