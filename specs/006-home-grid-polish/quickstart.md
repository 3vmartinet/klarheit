# Quickstart: Validating Feature 006

**Contract**: [contracts/home-polish-contract.md](./contracts/home-polish-contract.md) |
**Data model**: [data-model.md](./data-model.md)

## Prerequisites

- JDK 21 for Robolectric tests:
  `export JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`
  (see memory: jdk21-for-robolectric).
- The Pixel 10 is connected over adb. **It runs Klarheit as the daily launcher.** Wrap every
  device step in the data guard and never run `pm clear` or the full benchmark.
- `ffmpeg` on the host for frame extraction.

## 1. Unit and screenshot tests (≈ 4–6 min, hard timeout 15 min)

**Baseline (T001, 2026-12-11)**: `:app:assembleDebug :app:testDebugUnitTest` passed, with 119 tests and 0
failures (the known-flaky `HomeViewModelLaunchTest` case passed too).

```bash
./gradlew :app:testDebugUnitTest --console=plain 2>&1 | tee build/006-unit.log
grep -E "FAILED|tests completed" build/006-unit.log
```

Expected:

- `IosGridMetricsTest` passes G1–G7 at 411 × 870 dp, 360 × 740 dp, landscape 915 × 393 dp and
  font scale 2.0.
- `LayoutEngineFolderOutTest` passes all engine rows in the data model.
- `LayoutSnapshotTest` passes v1 → v2 with identical cells.
- `ReturnAnimationDecisionTest` passes the shrink-versus-fade rule (research.md §R2).
- Roborazzi goldens are re-recorded once, on purpose, then verify clean.

## 2. Instrumented tests (≈ 3–5 min, hard timeout 12 min)

```bash
scripts/device-data-guard.sh backup
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --console=plain \
  2>&1 | tee build/006-android.log
scripts/device-data-guard.sh restore
```

Expected:

- `FolderDragOutTest`: drag to a cell, a page, the dock and onto an app; cancel; Remove from
  Folder.
- `TapLaunchTest` (instrumented): the launch callback fires synchronously on tap-up. The folder-stays-open check, the L4 null options and the `pendingLaunch` origins are in the JVM `ui/home/TapLaunchTest` (§1).
- Shrink-versus-fade decisions are unit-tested in `ReturnAnimationDecisionTest` (§1).

## 3. Launch and return recordings (manual-free, ≈ 8 min for the 60 counted runs, hard cap 20 min)

```bash
adb shell settings get global animator_duration_scale   # note and restore afterwards
adb shell screenrecord --time-limit 5 /sdcard/006-launch.mp4 &
sleep 1; adb shell input tap <iconCenterX> <iconCenterY>; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 2
adb pull /sdcard/006-launch.mp4 && ffmpeg -i 006-launch.mp4 -vf fps=60 frames/%03d.png
```

Get the icon centres from `uiautomator dump`. Expected:

- The first launch frames show a small window centred on the icon (L1), with no edge slide (L2).
- After going home, a card shrinks into the same icon (R2).

For the counted runs (SC-003, SC-003a: 30 launches and 30 returns), use `scripts/record-launches.sh`, which writes `build/006/launch_tally.txt`. Repeat from the dock, from a folder (the folder is still open on return, R5) and with a rotation while the app is in front (fade, R3).

## 4. Visual review

Take screenshots on Black, iOS 6 and iOS 4, idle and with a finger held on an icon
(`adb shell input motionevent DOWN x y`, screenshot, then `UP`). Check:

- rim and shadow on every tile (IC1–IC3);
- a visibly sunk pressed tile (IC4);
- beads for page dots (D3, D4);
- 5 rows and 1.5× side margins (G1, G4);
- unchanged positions of the existing layout (G8).

### Results (2026-12-11, Pixel 10, Android 17, inside the data guard)

- **US1 (FR-007)**: a folder dragged out on device keeps its one app after a restart;
  `FolderDragOutTest` 7/7, SC-002 50 drags in 18.6 s.
- **US2 launch spike (T016)**: S1–S3 are all ignored by the Android 17 shell (default open
  transition), so the launch keeps the system slide (S4, research §R1 "Spike result"). SC-003 is
  not reachable for a third-party launcher on this platform.
- **US2 return (T022, `scripts/record-launches.sh`)**: 30/30 returns shrank into the icon (grid
  corners and dock), including 5 runs rotated and back while the app was in front (the window
  size is unchanged, so the bounds stay valid). The Fade fallback for a changed window size is
  covered by `HomeViewModelLaunchTest`. Tally: `build/006/launch_tally.txt`.
- **US3 (T028)**: `build/006/press_idle.png` / `press_down.png`: rim and shadow on every tile;
  the held tile darkens and its rim, gloss and shadow dim.
- **US4 (T034)**: `build/006/home_5rows.png` against `baseline_home.png`: every icon keeps its
  row and column, row 5 is empty, the margins are wider; the stored layout was re-saved as
  `"version":2`.
- **US5 (T037)**: `build/006/dots.png`: diameter ≈ 24 px and gap ≈ 30 px at 1080 px
  (contract 24.3 / 30.2 px); beads with a highlight, current page opaque.
- **TalkBack (T039)**: the context menu of an app inside a folder exposes "Remove from Folder"
  with the label "Remove <app> from folder <folder>" (uiautomator dump, `build/006/a11y_menu.xml`).
  TalkBack speech itself was not recorded.
- **RTL (T039)**: `settings put global debug.force_rtl 1` does not push a configuration change to
  a running process, so the device screenshot stayed LTR; RTL is covered by the `home_rtl` and
  `dock_rtl` goldens and the RTL cases of `IosGridMetricsTest` (G9, I3).
- **200% font (T039)**: `build/006/font200_home.png`: labels ellipsise, no overlap.
- Backgrounds iOS 6 and iOS 4 were checked in the goldens only (the device uses Black).
