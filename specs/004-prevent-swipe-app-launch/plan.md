# Implementation Plan: Prevent Accidental App Launch During Page Swipes

**Branch**: `004-prevent-swipe-app-launch` | **Date**: 2026-12-10 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/004-prevent-swipe-app-launch/spec.md`

## Summary

Eliminate accidental app launches and folder openings when a horizontal swipe, boundary overscroll, snap-back swipe, vertical drag, or multi-touch gesture starts on an app or folder icon. The implementation fixes two root causes identified in [research.md](./research.md):
1. Replace the unguarded `changedToUpIgnoreConsumed()` fallback and missing pre-hold slop check in `slotGestures` (`Gestures.kt`) with the explicit gesture arbitration state machine defined in [data-model.md](./data-model.md) and [gesture-arbitration-contract.md](./contracts/gesture-arbitration-contract.md), cancelling both pending taps and pending long-presses as soon as displacement exceeds `touchSlop`, an ancestor consumes the pointer, or multi-touch occurs.
2. Bridge horizontal scroll and fling gestures from the stationary `DockRow` container in `HomeSurface.kt` directly to `HorizontalPager`'s `PagerState` (respecting RTL layout direction, `editMode`, and active drag state), so swipes starting on dock icons turn home pages without launching the docked app.

## Technical Context

**Language/Version**: Kotlin 2.5.0 (JVM 17 target, compiled/tested with JDK 21)  
**Primary Dependencies**: Jetpack Compose (BOM `2026.12.00`), `androidx.compose.foundation` (`HorizontalPager`, `PagerState`, `ScrollableDefaults`, `pointerInput`, `awaitEachGesture`), Material 3, AndroidX Activity Compose, Kotlinx Coroutines 1.11.0  
**Storage**: N/A (transient touch-gesture state only; existing DataStore layout persistence unchanged)  
**Testing**: JUnit 4.13.2, Google Truth 1.4.5, Robolectric 4.18.1 + Compose `createComposeRule` (`app/src/test`), AndroidX Compose UI Test / Espresso (`app/src/androidTest`), Roborazzi 1.81.0 golden tests  
**Target Platform**: Android (`minSdk = 29`, `targetSdk = 36`, `compileSdk = 37.1`)  
**Project Type**: Mobile app (`:app` single Android launcher module + `:benchmark`)  
**Performance Goals**: Zero perceptible tap-launch latency; page settle `<= 300 ms` (`220 ms` tween or instant under reduced motion); no dropped frames during paging  
**Constraints**: Preserve existing `300 ms` hold / `8 dp` drag timing (`001` `home-ui-contract.md §2`), preserve accessibility (`semantics { onClick }`, TalkBack, 48 dp touch targets, RTL, 200% font scale), pass `:app:checkNoWidgetSupport` and `verifyRoborazziDebug`  
**Scale/Scope**: Touch gesture detector (`Gestures.kt`), home surface dock-to-pager scroll bridge (`HomeSurface.kt`), and regression/acceptance tests across `app/src/test` and `app/src/androidTest`

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- `.specify/memory/constitution.md` is currently an unfilled template (`[PROJECT_NAME] Constitution`) with no project-specific gates defined.
- Existing repository invariants verified and preserved:
  - No widget support (`:app:checkNoWidgetSupport`).
  - Existing interaction contract timings (`300 ms` hold / `8 dp` drag / `<= 300 ms` page settle).
  - Existing visual layout and Roborazzi screenshot goldens remain unchanged.
- **Gate Result**: PASS (pre-research and post-design).

## Project Structure

### Documentation (this feature)

```text
specs/004-prevent-swipe-app-launch/
├── plan.md                                     # This file (/speckit-plan command output)
├── research.md                                 # Phase 0 output (/speckit-plan command)
├── data-model.md                               # Phase 1 output (/speckit-plan command)
├── quickstart.md                               # Phase 1 output (/speckit-plan command)
├── contracts/
│   └── gesture-arbitration-contract.md         # Phase 1 output (/speckit-plan command)
└── tasks.md                                    # Phase 2 output (/speckit.tasks command - NOT created by /speckit.plan)
```

### Source Code (repository root)

```text
app/
├── src/
│   ├── main/kotlin/dev/klarheit/launcher/ui/
│   │   ├── components/
│   │   │   ├── Gestures.kt                     # Touch arbitration state machine (slotGestures)
│   │   │   ├── AppIcon.kt                      # Consumer of slotGestures (grid, dock, folder)
│   │   │   └── FolderIcon.kt                   # Consumer of slotGestures (grid, dock)
│   │   ├── home/
│   │   │   ├── HomeSurface.kt                  # HorizontalPager + DockRow horizontal scroll forwarding
│   │   │   ├── PageGrid.kt                     # Grid cell layout (unchanged gesture wiring)
│   │   │   └── DockRow (in HomeSurface.kt)     # Stationary dock row wired to pagerState scroll
│   │   └── folder/
│   │       ├── FolderOverlay.kt                # Multi-page folder HorizontalPager (uses AppIcon)
│   │       └── FolderGrid.kt                   # Folder 3x3 icon grid (uses AppIcon)
│   ├── test/kotlin/dev/klarheit/launcher/ui/
│   │   └── IconSwipePagingTest.kt              # JVM Robolectric Compose swipe, dock, folder & tap arbitration tests
│   └── androidTest/kotlin/dev/klarheit/launcher/
│       ├── HomePagingTest.kt                   # Swipe-on-icon, dock-swipe, boundary & flick tests
│       ├── TapLaunchTest.kt                    # Stationary & micro-jitter tap launch tests
│       └── DragInteractionTest.kt              # 300 ms hold & 8 dp drag regression tests
```

**Structure Decision**: Single Android `:app` module layout matching the existing repository structure. All pointer arbitration lives in `ui/components/Gestures.kt`, dock horizontal scroll bridging lives in `ui/home/HomeSurface.kt`, and verification spans both JVM Robolectric Compose tests (`app/src/test`) and instrumented Compose tests (`app/src/androidTest`).

## Complexity Tracking

No constitution violations or architectural complexity exceptions required.
