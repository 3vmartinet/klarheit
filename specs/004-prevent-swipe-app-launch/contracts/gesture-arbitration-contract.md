# Contract: Icon Touch Arbitration & Dock-Pager Routing

**Feature**: `004-prevent-swipe-app-launch` | **Type**: UI interaction contract  
**Extends**: [home-ui-contract.md §2](../../001-ios-style-launcher/contracts/home-ui-contract.md)  
**Consumers**: `slotGestures`, `HomeSurface`, `DockRow`, `PageGrid`, `FolderGrid`, Compose UI tests, instrumented tests.

---

## 1. Gesture Arbitration Rules (`slotGestures`)

| # | Input Gesture (starting on `AppIcon` or `FolderIcon`) | Threshold / Condition | Required Outcome |
|---|---|---|---|
| G1 | Stationary tap or tap with slight jitter | `elapsed < 300 ms`, cumulative displacement `<= touchSlop`, unconsumed on lift | Invoke `onTap` immediately on pointer up |
| G2 | Horizontal swipe (slow, normal, or fast flick) on grid or folder icon | Displacement `> touchSlop` or pointer consumed by pager | Cancel tap & pending long-press; pager scrolls/settles; `onTap` MUST NOT fire |
| G3 | Boundary overscroll swipe (page 0 outward or last page outward) | Displacement `> touchSlop` or pointer consumed by pager | Page stays clamped; `onTap` MUST NOT fire on pointer up |
| G4 | Partial / snap-back swipe (including reversing back onto icon before lift) | Displacement exceeded `touchSlop` at any point before lift | Page settles back; `onTap` MUST NOT fire on pointer up |
| G5 | Vertical or diagonal drag without holding stationary first | Displacement `> touchSlop` before `300 ms` | Cancel both `onTap` and pending `longPressed` / `dragStart`; no app launch, no context menu, no drag pickup |
| G6 | Multi-touch or cancelled pointer during press | `> 1` pointer pressed while pending, or pointer cancelled | Cancel pending tap & pending long-press; `onTap` MUST NOT fire |
| G7 | Stationary hold (`>= 300 ms`) then release | Displacement stayed `<= touchSlop` until `300 ms` | Haptic + `onHoldStart`; `onLongPress` on release; no `onTap` |
| G8 | Stationary hold (`>= 300 ms`) then drag (`> 8 dp`) | Displacement stayed `<= touchSlop` until `300 ms`, then moved `> 8 dp` | Haptic + `onHoldStart` → `onDragStart` / `onDrag` / `onDragEnd`; no `onTap`, no `onLongPress` |
| G9 | TalkBack / accessibility semantic click | Semantic `onClick` action | Invoke `onTap` directly (unaffected by pointer `touchSlop`) |

---

## 2. Dock Horizontal Swipe Contract (`HomeSurface` / `DockRow`)

| Precondition | Gesture on `DockRow` (including over dock icons) | Required Behaviour |
|---|---|---|
| `!editMode && drag == null && pageCount > 1` | Horizontal swipe (`> touchSlop`) | `DockRow` forwards horizontal scroll + fling to home `PagerState` (respecting RTL direction); home grid pages transition or clamp/bounce at boundaries; dock icons remain visually stationary; docked icon's `onTap` is suppressed (G2–G4) |
| `!editMode && drag == null && pageCount == 1` | Horizontal swipe (`> touchSlop`) on dock icon | Home stays on page 0; docked icon's `onTap` is suppressed (G3) |
| `editMode == true` | Horizontal swipe (`> touchSlop`) on dock icon | Home stays on current page (`userScrollEnabled == false`); docked icon's `onTap` and pending long-press are suppressed unless stationary `>= 300 ms` |
| Hold `>= 300 ms` stationary on dock icon, then drag | Hold-and-drag | Enters `Dragging` (`onDragStart` / `onDrag` / `onDragEnd`) without scrolling home pages horizontally |

---

## 3. Open Folder Swipe Contract (`FolderOverlay` / `FolderGrid`)

- When a folder has `> 1` page (`> 9` apps), horizontal swipes starting on an `AppIcon` inside `FolderGrid` page `FolderOverlay`'s `HorizontalPager` without firing `onTapApp` (`G2`–`G4`).
- Intentional taps (`G1`) inside `FolderGrid` continue to launch the app and close the folder.
