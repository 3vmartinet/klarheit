---

description: "Task list for preventing accidental app launches during page swipes"
---

# Tasks: Prevent Accidental App Launch During Page Swipes

**Input**: Design documents from `/specs/004-prevent-swipe-app-launch/`  
**Prerequisites**: [plan.md](./plan.md) (required), [spec.md](./spec.md) (required), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/gesture-arbitration-contract.md](./contracts/gesture-arbitration-contract.md), [quickstart.md](./quickstart.md)

**Tests**: Included per user-story `Independent Test` criteria and `SC-001`–`SC-004` in [spec.md](./spec.md), targeting both JVM Robolectric Compose tests (`app/src/test`) and instrumented Android UI tests (`app/src/androidTest`).

**Organization**: Tasks are grouped by user story (`US1` → `US2` → `US3`) to enable independent implementation and verification of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks in the same phase)
- **[Story]**: Which user story this task belongs to (`[US1]`, `[US2]`, `[US3]`)
- Exact repository file paths are included in every task description.

---

## Phase 1: Setup (Baseline Verification)

**Purpose**: Confirm the existing build, JVM unit tests, and Roborazzi screenshot baseline pass before changing touch handling.

- [X] T001 Verify baseline debug build, JVM unit tests, and Roborazzi goldens pass via `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:verifyRoborazziDebug --console=plain` against `app/build.gradle.kts`

---

## Phase 2: Foundational (Core Touch Arbitration State Machine)

**Purpose**: Establish the shared `GesturePhase` touch state machine in `slotGestures` that blocks accidental taps across all icon consumers (`AppIcon`, `FolderIcon`, `PageGrid`, `DockRow`, `FolderGrid`).

**⚠️ CRITICAL**: No user story work can be verified until this phase is complete.

- [X] T002 Refactor `slotGestures` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/Gestures.kt` to implement the `GesturePhase` state machine from `data-model.md` using `GesturePhase.primaryPointerId`, `GesturePhase.downPosition`, `GesturePhase.downTimestampMs`, `GesturePhase.totalDisplacement`, `GesturePhase.touchSlopPx` (from `LocalViewConfiguration.current.touchSlop`), and `GesturePhase.phase` (`Pending`, `Cancelled`, `LongPressed`, `Dragging`, `Completed`), transitioning irreversibly to `Cancelled` when `hypot(totalDisplacement) > touchSlopPx` or `change.isConsumed` before `300 ms`

**Checkpoint**: Core `slotGestures` arbitration compiles and cancels pending taps on movement or ancestor consumption.

---

## Phase 3: User Story 1 - Swiping Between Pages Starting on an App Icon (Priority: P1) 🎯 MVP

**Goal**: Horizontal page swipes (slow drags, normal swipes, and fast flicks, in LTR and RTL) starting directly on any grid app icon or folder icon switch pages cleanly without launching the app or opening the folder.

**Independent Test**: Populate multiple home pages with apps and folders, swipe horizontally left and right starting directly on top of an app icon and on top of a folder icon, and verify the active page changes while zero apps launch and zero folders open.

### Implementation for User Story 1

- [X] T003 [US1] Harden pointer-up tap gating in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/Gestures.kt` to require unconsumed `change.changedToUp()` (replacing `changedToUpIgnoreConsumed()`) with `GesturePhase.phase == Pending` (`data-model.md`: `GesturePhase.phase`, `GesturePhase.totalDisplacement`, `GesturePhase.touchSlopPx`) so `HorizontalPager` drags and fast flicks satisfy contract `G2` across `AppIcon` and `FolderIcon`

### Tests for User Story 1

- [X] T004 [P] [US1] Create `app/src/test/kotlin/dev/klarheit/launcher/ui/IconSwipePagingTest.kt` with JVM Robolectric Compose tests verifying slow drags, normal swipes, and fast flicks starting on grid app icons and folder icons—across portrait, landscape, and RTL configurations—advance pages without invoking `onTapApp` or `onTapFolder`
- [X] T005 [P] [US1] Add instrumented swipe-on-icon and swipe-on-folder-icon paging tests (verifying page advances and `launched == null`) in `app/src/androidTest/kotlin/dev/klarheit/launcher/HomePagingTest.kt`

**Checkpoint**: User Story 1 is independently functional and testable (MVP complete).

---

## Phase 4: User Story 2 - Intentional App and Folder Taps Remain Reliable (Priority: P2)

**Goal**: Stationary taps and everyday taps with minor natural finger drift within `touchSlop` launch apps and open folders immediately and reliably across grid, dock, and open folder icons.

**Independent Test**: Tap app icons and folder icons across home pages, the dock, and open folders—both stationary and with slight sub-slop finger jitter—and verify every intentional tap opens the expected app or folder on the first attempt.

### Implementation for User Story 2

- [X] T006 [US2] Verify sub-slop tap firing (`GesturePhase.phase == Pending`, `GesturePhase.totalDisplacement <= GesturePhase.touchSlopPx`, elapsed `< 300 ms` from `GesturePhase.downTimestampMs` per `data-model.md`) in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/Gestures.kt` and confirm semantic `onClick` accessibility (`G9`) remains intact in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/components/FolderIcon.kt`

### Tests for User Story 2

- [X] T007 [P] [US2] Add JVM Robolectric Compose tests in `app/src/test/kotlin/dev/klarheit/launcher/ui/IconSwipePagingTest.kt` verifying stationary taps and sub-slop micro-jitter taps (`<= touchSlop`) launch apps and open folders across home grid, dock, and open-folder icons (`G1`, `G9`)
- [X] T008 [P] [US2] Add instrumented sub-slop micro-jitter tap launch test alongside the existing click test in `app/src/androidTest/kotlin/dev/klarheit/launcher/TapLaunchTest.kt`

**Checkpoint**: User Stories 1 and 2 both pass independently.

---

## Phase 5: User Story 3 - Boundary Swipes, Cancelled Swipes, and Non-Tap Gestures (Priority: P3)

**Goal**: Boundary overscrolls, partial snap-back swipes, dock-originated horizontal swipes (which drive home page scrolling while keeping the dock visually fixed), multi-page open folder swipes, vertical/diagonal drags, and multi-touch cancellations never trigger accidental launches, while stationary 300 ms long-press menus and 8 dp hold-and-drag reordering remain unaffected.

**Independent Test**: On page 0, the last page, middle pages, dock row, and multi-page open folders, execute outward boundary swipes, snap-back swipes, dock horizontal swipes, vertical drags, multi-touch interruptions, and 300 ms hold/drag reordering; verify zero unintended launches or menus occur during moving gestures and all hold/drag interactions pass.

### Implementation for User Story 3

- [X] T009 [P] [US3] Wire horizontal scroll and fling forwarding (`Modifier.scrollable` bound to `pagerState` with `PagerDefaults.flingBehavior` and `ScrollableDefaults.reverseDirection` for RTL, enabled when `!state.editMode && state.drag == null && state.pageCount > 1`) onto the stationary `DockRow` container in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` per `contracts/gesture-arbitration-contract.md` §2
- [X] T010 [P] [US3] Enforce multi-touch cancellation (`> 1` pressed pointer), system cancellation cleanup, and irreversible pre-hold movement cancellation of pending `LongPressed`/`Dragging` (`data-model.md`: `GesturePhase.phase`, `GesturePhase.totalDisplacement`, `GesturePhase.touchSlopPx`, `GesturePhase.downTimestampMs`) in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/Gestures.kt` (`G5`–`G8`)

### Tests for User Story 3

- [X] T011 [P] [US3] Add JVM Robolectric Compose tests in `app/src/test/kotlin/dev/klarheit/launcher/ui/IconSwipePagingTest.kt` covering boundary overscrolls (`G3`), partial snap-back swipes including reversing back onto the icon (`G4`), dock horizontal swipes turning pages without launching (`§2`) in portrait and landscape, multi-page `FolderOverlay` swipes (`§3`), vertical/slow pre-hold movement suppressing long-press (`G5`), multi-touch cancellation (`G6`), and 300 ms hold/drag regression checks on dock and folder icons (`SC-004`)
- [X] T012 [P] [US3] Add instrumented dock-swipe, boundary-overscroll, and snap-back tests in `app/src/androidTest/kotlin/dev/klarheit/launcher/HomePagingTest.kt` and add pre-300 ms movement suppression plus grid, dock, and folder hold/drag regression checks in `app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt`

**Checkpoint**: All three user stories are independently functional and verified.

---

## Phase 6: Polish & Cross-Cutting Verification

**Purpose**: Validate all automated checks, golden screenshots, widget gate, and end-to-end quickstart scenarios.

- [X] T013 Run full JVM unit/Compose test suite, Roborazzi golden check, and widget-free check via `./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug :app:checkNoWidgetSupport --console=plain`
- [X] T014 Execute connected instrumented UI tests (`./gradlew :app:connectedDebugAndroidTest --console=plain` when a device/emulator is attached) and verify all validation scenarios `V1`–`V4` in `specs/004-prevent-swipe-app-launch/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — starts immediately (`T001`).
- **Foundational (Phase 2)**: Depends on `T001` — blocks all user story implementation/verification (`T002`).
- **User Story 1 (Phase 3 - P1 🎯 MVP)**: Depends on `T002`; `T003` completes US1 production behaviour; `T004` and `T005` validate US1 in parallel.
- **User Story 2 (Phase 4 - P2)**: Depends on `T002` (and `T003` for final `Gestures.kt` tap gating); `T007` and `T008` validate US2 in parallel.
- **User Story 3 (Phase 5 - P3)**: Depends on `T002`; `T009` (`HomeSurface.kt`) and `T010` (`Gestures.kt`) modify separate files and can run in parallel, followed by `T011` and `T012` in parallel.
- **Polish (Phase 6)**: Depends on Phases 3, 4, and 5 (`T013`, `T014`).

### Within Each User Story

- Production gesture/surface updates precede running/passing story tests (or tests are written first in TDD style and verified green after implementation).
- Separate test files (`IconSwipePagingTest.kt`, `HomePagingTest.kt`, `TapLaunchTest.kt`, `DragInteractionTest.kt`) run in parallel `[P]` within their phase.

### Parallel Opportunities

- Phase 3: `T004` (`IconSwipePagingTest.kt`) and `T005` (`HomePagingTest.kt`) in parallel.
- Phase 4: `T007` (`IconSwipePagingTest.kt`) and `T008` (`TapLaunchTest.kt`) in parallel.
- Phase 5: `T009` (`HomeSurface.kt`) and `T010` (`Gestures.kt`) in parallel; then `T011` (`IconSwipePagingTest.kt`) and `T012` (`HomePagingTest.kt` / `DragInteractionTest.kt`) in parallel.

---

## Parallel Example: User Story 3

```bash
# Implement dock scroll forwarding and multi-touch/pre-hold cancellation in parallel:
Task: "T009 [P] [US3] Wire horizontal scroll and fling forwarding onto DockRow in app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt"
Task: "T010 [P] [US3] Enforce multi-touch cancellation and pre-hold movement cancellation in app/src/main/kotlin/dev/klarheit/launcher/ui/components/Gestures.kt"

# Run JVM and instrumented test additions in parallel after implementation:
Task: "T011 [P] [US3] Add boundary/snap-back/dock/folder/multi-touch JVM tests in app/src/test/kotlin/dev/klarheit/launcher/ui/IconSwipePagingTest.kt"
Task: "T012 [P] [US3] Add dock-swipe/boundary/snap-back and hold-drag instrumented tests in HomePagingTest.kt and DragInteractionTest.kt"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (`T001`) and Phase 2 (`T002`).
2. Complete Phase 3 (`T003`–`T005`).
3. **STOP and VALIDATE**: Confirm horizontal page swipes starting on grid/folder icons advance pages with 0% accidental launches.

### Incremental Delivery

1. Phase 2 (`T002`) → shared `GesturePhase` foundation ready.
2. Phase 3 (`T003`–`T005`) → core swipe-on-icon paging fixed (MVP).
3. Phase 4 (`T006`–`T008`) → intentional stationary and micro-jitter taps verified.
4. Phase 5 (`T009`–`T012`) → dock swipe paging, boundary/snap-back/multi-touch safety, and hold/drag preservation complete.
5. Phase 6 (`T013`–`T014`) → full regression, Roborazzi, widget-free check, and quickstart sign-off.
