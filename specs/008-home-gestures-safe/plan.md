# Implementation Plan: Home Gestures, Safe and Ordering Fixes

**Branch**: `008-home-gestures-safe` | **Date**: 2026-12-11 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/008-home-gestures-safe/spec.md`

## Summary

1. **Safe** (US1, P1). `HomeLayout` gets a `safe: List<AppKey>` (oldest first), stored in the
   layout snapshot, which moves to **schema v3** ([R1](./research.md#r1-safe-storage)).
   - `LayoutEngine.putToSafe` = `removeApp` (same cell rules as an uninstall) + append to `safe`.
     `removeFromSafe` = take out of `safe` + `insertSorted`.
   - Reset builds a fresh layout, so the Safe is empty afterwards. The Undo copy is a whole
     snapshot, so Undo Reset brings the Safe back with everything else.
   - Opening: a triple tap on empty space asks for the device unlock through the platform
     `BiometricPrompt` (biometric or device credential), run by `MainActivity` because the view
     model must not hold the activity. With no screen lock set, it opens directly
     ([R2](./research.md#r2-safe-unlock)).
   - The Safe closes when an app launches from it, when it is closed, and on activity `ON_STOP`
     (screen off, another app in front). `ON_STOP` does not cancel an unlock in progress.
   - The Safe panel is the folder panel in a "safe" mode: title "Safe", no rename, no drag, an
     empty message, and a menu with "Remove from Safe" and "Uninstall".
2. **App menu** (US1). `IconContextMenu`:
   - App info, Remove from Folder (in folders), Move icon, Uninstall (only when the app can be
     uninstalled, [R3](./research.md#r3-uninstallable-apps)), Put to Safe.
   - "Edit Home Screen" leaves this menu; it stays in the empty-area menu.
3. **Return animation** (US2, P1). Measured on the emulator ([R4](./research.md#r4-double-exit-animation)):
   Android plays its own go-home transition, then Klarheit draws a full-screen card that shrinks
   into the icon.
   - The card (`ReturnZoomOverlay`) is removed.
   - The launch record now yields `ReturnAnimation.Bounce(origin)`. The icon at that origin
     (grid icon, dock icon, or its icon in the folder, which stays open) plays one scale bounce
     (≤ 1.15×, ≤ 400 ms).
4. **Double and triple tap** (US3, P2). A pure `TapSequence` classifier in `ui/home/`
   ([R5](./research.md#r5-telling-double-from-triple-taps)):
   - It is fed by `onTap` from the existing empty-cell, band and empty-dock-slot tap detectors.
   - A double tap is decided only when the triple-tap window has passed, then calls
     `animateScrollToPage(0)` with a 100 ms tween (snap with reduced motion; amended from 150 ms, research R5). A triple tap starts the Safe unlock.
5. **Order by name** (US4, P2). `AppOrder.comparator` becomes a factory
   ([R6](./research.md#r6-name-order)):
   - vendor apps by package name;
   - then the others by label with a `java.text.Collator` (device locale, `SECONDARY` strength:
     case is ignored, accents still count);
   - ties by package name, user serial, class name.

   The view model passes it, built from the current labels, to `reset`, `insertSorted` and
   `reconcile`.
6. **Camera in the dock** (US4). `DockCategory.MUSIC_PLAYER` is replaced by `CAMERA`
   ([R7](./research.md#r7-default-camera)):
   - first choice: the default handler of `MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA`;
   - fallback: any handler of that intent or of `ACTION_IMAGE_CAPTURE`.

   `<queries>` gets both intents.
7. **Folder preview** (US5, P3). `FolderIcon` uses a 2 × 2 grid when the folder holds 1–4 apps
   and 3 × 3 otherwise. Folder apps are already kept in the order they were added
   ([R8](./research.md#r8-folder-order-is-already-added-order)): appended on add, packed on
   removal, and drops inside a folder are ignored. No data change is needed.
8. **Dock to the bottom edge** (US6, P3). `DockShelf` draws its front face down to the screen's
   bottom edge: it draws past its measured bounds by the navigation-bar inset, and its size
   stays the same. The icons stay where they are ([R9](./research.md#r9-dock-under-the-navigation-bar)).

## Technical Context

**Language/Version**: Kotlin 2.5.0 (JVM 17 target; tests need JDK 21 for Robolectric SDK 36)

**Primary Dependencies**:

- Jetpack Compose (BOM `2026.12.00`), Material 3.
- Platform `android.hardware.biometrics.BiometricPrompt` and `KeyguardManager` (API 29+).
- `java.text.Collator`.
- No new library.

**Storage**:

- DataStore `layout`. `layout_snapshot` goes to v3 (adds `safe`); v2 decodes as v3 with an
  empty Safe.
- `pre_reset_snapshot` keeps the same encoding as `layout_snapshot`, so from now on it is v3.

**Testing**:

- JUnit 4.13.2, Truth 1.4.5, Robolectric 4.18.1, Roborazzi (folder goldens re-recorded),
  AndroidX Compose UI Test.
- Device checks on the **emulator** (emulator-5554, Medium_Phone_API_37.0) with a PIN set by
  `adb shell locksettings set-pin`.

**Target Platform**: Android (`minSdk 29`, `targetSdk 36`, `compileSdk 37.1`).

- Device checks run on the emulator.
- The Pixel 10 gets only the final release install.

**Project Type**: single-module Android app (`:app`).

**Performance Goals**:

- Double tap → page 1 starts within 0.5 s (SC-002).
- Put to Safe → icon gone within 0.5 s (SC-005).
- The bounce is ≤ 400 ms.

**Constraints**:

- A non-system launcher cannot change Android's go-home transition (R4).
- No PIN of our own is stored (spec assumption).
- Older builds read a v3 snapshot as `NewerVersion` (read-only, 006/007 behaviour), so they
  never drop the Safe.

**Scale/Scope**: about 150 apps; the Safe typically holds a handful of apps; one Safe.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is still the unfilled template, so it sets no gates. The
owner's standing rules act as gates instead:

| Gate | How this plan meets it |
|------|------------------------|
| Tests have hard timeouts, progress markers and a watchdog | JVM runs capped at 9 min and connected runs at 20 min, both with a monitor. New tests log `SAFEFLOW step=` / `TAPS step=` markers. |
| Verify with automation, not manual taps | Connected Compose tests drive the Safe with a fake authenticator. The emulator check uses `locksettings` plus `adb input text` for the real PIN prompt, and a screen recording for the return. |
| Device testing on the emulator | All connected and adb checks target `emulator-5554`. |
| Pixel is the owner's daily launcher | The Pixel is not touched except the final release install. |
| Leave a fresh release build on the Pixel | Final task. |

Post-design re-check: pass. Nothing needs justifying.

## Project Structure

### Documentation (this feature)

```text
specs/008-home-gestures-safe/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── home-008-contract.md
├── checklists/requirements.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/kotlin/dev/klarheit/launcher/
├── layout/
│   ├── AppOrder.kt            # comparator(labelOf, locale): vendor by package, others by name
│   ├── HomeLayout.kt          # + safe: List<AppKey>; validate covers it
│   ├── LayoutEngine.kt        # + putToSafe, removeFromSafe; removeApp/allApps/reset cover safe
│   ├── LayoutSnapshot.kt      # v3: + safe: List<AppKeyRecord>
│   └── LayoutMigration.kt     # v1/v2 → v3 (empty safe)
├── model/InstalledApp.kt      # + canUninstall
├── data/source/LauncherAppsSource.kt   # fills canUninstall from ApplicationInfo flags
├── platform/
│   ├── DockAppResolver.kt     # MUSIC_PLAYER → CAMERA
│   └── SafeAuthenticator.kt   # new: interface + BiometricPrompt implementation (used by MainActivity)
├── ui/home/
│   ├── TapSequence.kt         # new: pure double/triple tap classifier
│   ├── PageGrid.kt            # onTap from empty cells and band → TapSequence
│   ├── HomeSurface.kt         # pager scroll to 0; Safe panel; no ReturnZoomOverlay
│   ├── IconContextMenu.kt     # Put to Safe replaces Edit Home Screen; Uninstall gated
│   ├── HomeViewModel.kt       # Safe state, putToSafe/removeFromSafe, onHomeHidden, order factory
│   ├── SafeUnlockDriver.kt    # new: runs the authenticator for MainActivity and SafeFlowTest
│   ├── HomeUiState.kt         # safeOpen, ReturnAnimation.Bounce
│   ├── ReturnZoomOverlay.kt   # deleted
│   └── DockShelf.kt           # front face to the bottom edge
├── ui/folder/FolderOverlay.kt, FolderGrid.kt   # safe mode: title, no drag, empty text
├── ui/components/FolderIcon.kt, AppIcon.kt     # 2 × 2 preview; bounce
└── MainActivity.kt            # runs the Safe unlock; ON_STOP → viewModel.onHomeHidden()
app/src/main/AndroidManifest.xml               # queries: camera intents; USE_BIOMETRIC

app/src/test/kotlin/dev/klarheit/launcher/      # JVM tests (see tasks)
app/src/androidTest/kotlin/dev/klarheit/launcher/SafeFlowTest.kt, HomeTapsTest.kt
```

**Structure Decision**: the existing single `:app` module. The new pure logic (`TapSequence`,
the `AppOrder` factory and the Safe transitions in `LayoutEngine`) has no Android types, so it
is tested on the JVM.

## Complexity Tracking

No violations.
