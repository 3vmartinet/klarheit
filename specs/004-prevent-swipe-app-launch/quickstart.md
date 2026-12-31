# Quickstart: Prevent Accidental App Launch During Page Swipes

**Feature**: `004-prevent-swipe-app-launch` | **Date**: 2026-12-10  
**Contract**: [gesture-arbitration-contract.md](./contracts/gesture-arbitration-contract.md) | **Model**: [data-model.md](./data-model.md)

Runnable validation path verifying that swipes starting on grid, folder, or dock icons never accidentally launch apps while preserving intentional taps, long-press context menus, and hold-and-drag reordering.

---

## 1. Prerequisites

| Requirement | Value | Verify |
|---|---|---|
| JDK | **21** (required for Robolectric SDK sandbox) | `java -version` |
| Android SDK | `compileSdk = 37` (minor 1), `minSdk = 29` | `ls "$ANDROID_HOME/platforms"` |
| Device/emulator | Optional for JVM tests; API 29+ device/emulator for `androidTest` | `adb devices` |
| Gradle | Wrapper only (`./gradlew`) | `./gradlew --version` |

```bash
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 21)}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
java -version
```

---

## 2. Build & Automated Verification

```bash
./gradlew :app:assembleDebug --console=plain
./gradlew :app:testDebugUnitTest --console=plain
./gradlew :app:verifyRoborazziDebug --console=plain
./gradlew :app:checkNoWidgetSupport --console=plain
```

Expected: `BUILD SUCCESSFUL`.
- Unit/JVM Compose tests verify tap-vs-swipe arbitration (`G1`–`G8`), dock horizontal swipe paging (`HomeSurface`), open-folder paging, boundary overscroll, snap-back, vertical drags, and multi-touch cancellation.
- Existing Roborazzi golden screenshots pass with zero diffs.

If an Android device or emulator is connected, also run the instrumented UI tests:

```bash
./gradlew :app:connectedDebugAndroidTest --console=plain
```

Expected: `HomePagingTest`, `TapLaunchTest`, `DragInteractionTest`, and `AccessibleMoveTest` all pass.

---

## 3. End-to-End Validation Scenarios (Device / Emulator)

Install the debug build and open Klarheit as the home screen:

```bash
./gradlew :app:installDebug --console=plain
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

1. **V1 — Grid & folder icon page swipes (US1, SC-001)**: Ensure at least 2 home pages and a folder tile exist. Touch down directly on a grid app icon and swipe horizontally (slow drag, normal swipe, and quick flick). Repeat starting on a folder icon and in RTL layout mode. **Expected**: Page switches cleanly; zero apps launch and zero folders open.
2. **V2 — Dock horizontal swipe paging (US3, SC-001/SC-002)**: Touch down directly on a docked icon and swipe left/right. **Expected**: Home grid pages scroll between pages while the dock stays fixed in place, and the docked app never launches.
3. **V3 — Boundary & snap-back swipes (US3, SC-002)**: On page 1, swipe right starting on an icon; on the last page, swipe left starting on an icon; on any page, drag halfway across an icon and slide back before releasing. **Expected**: Page stays put and zero apps launch.
4. **V4 — Stationary taps, context menus, and drag-to-reorder (US2/US3, SC-003/SC-004)**: Briefly tap an app icon (including with tiny finger jitter), hold an icon stationary for `>= 300 ms` to open its context menu, and hold `>= 300 ms` then drag to move an icon. **Expected**: All three gestures work on the first attempt with zero regressions.
