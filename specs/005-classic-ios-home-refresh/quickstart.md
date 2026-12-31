# Quickstart: Validate the Classic iOS Home Screen Refresh

**Feature**: `005-classic-ios-home-refresh`

## Prerequisites

- JDK 21 for Robolectric. The shell default may be 17:
  `export JAVA_HOME=~/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`
- A device connected over adb (reference: Pixel 10, 1080 × 2424, 420 dpi), with Klarheit set as
  the default home app.
- **This is the user's own launcher.** Run `scripts/device-data-guard.sh backup` before and
  `restore` after any device run. Pass `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`
  to every connected Gradle task, and never run the full `:benchmark` suite (contract T6a).
- Wallpaper assets generated once with `scripts/prepare-wallpapers.sh` (see
  [research.md §R4](./research.md#r4-wallpaper-assets)).

## 1. Unit and screenshot tests (expected about 1–3 min; hard timeout 10 min)

```bash
timeout 600 ./gradlew :app:testDebugUnitTest --console=plain
timeout 600 ./gradlew :app:verifyRoborazziDebug --console=plain
```

**Expected outcome**:

- `IosGridMetricsTest` passes invariants I1–I5 of
  [the contract](./contracts/home-refresh-contract.md#1-grid-and-dock-metrics).
- The new `SettingsRepositoryTest` passes (default Black, round-trip, unknown value → Black).
- `EmptyAreaMenuTest` covers E1–E5.
- `TapLaunchTest` covers T1–T5, T7 and T8: the fake launcher receives one call with non-empty
  bounds, and a swipe from an icon, a tap during page settle, or an edit-mode tap produces no call.
- Roborazzi goldens are re-recorded for the new layout (`recordRoborazziDebug`, after the grid change and again after the dock shelf), then
  verified.

`HomeViewModelLaunchTest › first launch initializes dock…` was already flaky before this feature.
Rerun it alone before treating a failure as a regression.

**Baseline (T001, 2026-12-10)**: `assembleDebug` succeeded and `testDebugUnitTest` ran 94 tests
with 1 failure, the flaky test above. That is the only expected pre-existing failure.

## 2. Install and capture

```bash
timeout 400 ./gradlew :app:installDebug --console=plain
adb shell input keyevent KEYCODE_HOME
adb exec-out screencap -p > home_black.png
```

Check on `home_black.png`:

- The gap above row 1, between rows (label bottom to next icon top), and between columns are
  equal. On the Pixel 10 that is about 29.5 dp, or 78 px.
- Labels are single-line, in a Helvetica-like bold, and smaller than before. Long names end
  with "…".
- The space between the last row and the page dots is empty.
- Dock icons sit on an inclined glass shelf, with names underneath and faint reflections.

**Result (T023, Pixel 10, 2026-12-10, font scale 1.0)**: Status bar inset 173 px; first-row
icon top 251 px, so the top gap is **78 px**. The column gap (icon to icon) is **78 px**. The row
gap from the label line's bottom (494 px) to the next icon (572 px) is **78 px**. That gives
SC-003 within 1 px. Icons are 192 px (73.2 dp, was about 63 dp). Labels are Heros Bold at
13.0 dp, single line with ellipsis. The label ink (463–494 px) stays inside its one-line slot.
TeX Gyre Heros keeps Helvetica's letterforms (straight-legged R, horizontal terminals): SC-005
checked visually.

Implementation note: Compose does not clamp Heros' natural line box (about 1.46 em) to the
1.18 em `lineHeight`. `IconLabel` therefore fixes its slot to one line and centers the
unclipped glyphs in it. `HomeGridScreenshotTest` asserts the slot height.

## 3. Backgrounds

1. Long-press an empty grid cell. The menu shows **Edit Home Screen** and **Background**.
2. Choose **Background** → **iOS 6**, then capture `home_ios6.png`. Repeat with **iOS 4** and
   capture `home_ios4.png`.
3. Restart the launcher with `adb shell am force-stop dev.klarheit.launcher`, then press Home.
   The last choice is still shown. Then run `adb reboot`, `adb wait-for-device`, and wait for
   `getprop sys.boot_completed` to return 1. **Unlock the phone by hand** (app data stays encrypted
   until the first unlock). Then the choice still persists.
4. Rotate to landscape and capture. The wallpaper is cropped, not stretched, and the grid does not
   overlap the dots or dock.

Labels stay legible on the light iOS 4 background because of the shadow, and the shelf is visible
on all three backgrounds.

**Result (T042, Pixel 10, 2026-12-10)**:

- A long-press on the empty band opens the menu (Edit Home Screen, Background). Background opens
  the picker with three thumbnails, and the current one is checked.
- Tapping iOS 6 applied it behind the still-open sheet. The capture finished about 1.5 s after the
  tap, including adb and screencap overhead. The change itself is applied in memory on the next frame.
- iOS 4 applied, and a force-stop plus Home kept iOS 4 (band pixels at (179,179,180)).
- Landscape (user_rotation 1) crops the wallpaper without stretching, and the dock shelf spans the
  safe width.
- The shelf is subtler on the light iOS 4 art but still visible. Labels are legible with the shadow.
- After a reboot and a manual unlock by the user (boot completed in about 14 s, launcher focused
  about 24 s later), iOS 4 was still shown (band pixels (179,179,180)). FR-014 and SC-007 are met.

## 4. Tap-to-launch latency (SC-001)

Run the capture in 4 batches of 25 taps, so each trace stays short and its buffer never wraps:

```bash
for batch in 1 2 3 4; do
  adb shell perfetto -o /data/misc/perfetto-traces/tap$batch.pftrace -t 150s -b 64mb \
    sched gfx view wm am input --app dev.klarheit.launcher &
  PERFETTO=$!
  sleep 2
  # 25 taps across grid and dock icons: `adb shell input tap X Y`, then KEYCODE_HOME, 2 s apart.
  # Apps inside a folder take two taps: first tap the folder (it opens, nothing launches), wait
  # 500 ms, then tap the app inside. Only that second tap counts toward SC-001.
  wait $PERFETTO   # perfetto exits after -t; the file is complete only then
  adb pull /data/misc/perfetto-traces/tap$batch.pftrace
done
```

Keep each batch's taps within 150 s (25 × about 3 s, plus adb overhead, is about 100 s).

Do not record `sched`. With it, a 64 MB buffer wraps and keeps only about 8 of 25 taps; without
it, a 256 MB buffer holds all 25 (about 160 MB per batch). Analysis script used:
`scratchpad/tap_latency.py` (Perfetto trace processor 0.59.1). It measures from the launcher's
`dispatchInputEvent MotionEvent UP` slice.

**Results (T018, Pixel 10, 2026-12-10, 100 taps on Phone, Messages, Calculator and Calendar;
no folders on the user's page 1, so no two-tap folder launches)**:

| From finger lift to … | median | p95 | max | < 16 ms | < 33 ms |
|---|---|---|---|---|---|
| `klarheit:tapUp` (tap recognised) | 1.38 ms | 2.32 ms | 2.91 ms | 100/100 | 100/100 |
| `klarheit:startMainActivity` (launch call) | 2.14 ms | 3.47 ms | 5.08 ms | 100/100 | 100/100 |
| WMShell `playTransition: OPEN` | 24.80 ms | 45.78 ms | 71.50 ms | 0/100 | 76/100 |
| first composited frame of the open animation | 32.50 ms | 53.35 ms | 80.42 ms | 0/100 | 57/100 |

**SC-001 is not met as written.** The launcher's work, from lift to the launch call, takes about
2 ms. The rest is Android 16's shell transition, which waits until the target app's starting
(splash) window is drawn before `playTransition` runs. A launcher cannot shorten that. The
on-device proxy test (`ATEST/TapLaunchTest`, up event → tap callback) passed: at least 95 of
100 under 16 ms, all under 33 ms. The finger-down pressed scrim is the immediate visual
response.

**Expected outcome**: Over 100 taps, the first frame of the launch window animation (the
`wm`/`gfx` slice after `klarheit:startMainActivity`) starts within 16 ms of the input up event in at
least 95% of taps, and within 33 ms in all of them (SC-001). The automated proxy
(`ATEST/TapLaunchTest`) checks up event → launch call.

Between `scripts/device-data-guard.sh backup` and `restore`, run 100 gestures that start on icons:

- 40 swipes, each starting at an icon center read from `adb shell uiautomator dump` (icons carry the
  app label as content description), for example `input swipe CX CY CX+600 CY 150`. Fixed
  coordinates can land in the gap between icons and test nothing;
- 30 long-presses (`input swipe X Y X Y 800`), each followed by `adb shell input keyevent KEYCODE_BACK`
  to close the icon context sheet;
- 30 drags (`input motionevent DOWN X Y`, a 500 ms wait, `MOVE` to a neighbor and back, then `UP`).

After each one, `dumpsys activity activities | grep mResumedActivity` must still show the launcher,
and `dumpsys window | grep mCurrentFocus` must be the launcher's main window (sheets and dialogs have
their own). Abort at once if not. Expect 0 launches (SC-002).

**Result (T018, 2026-12-10)**: 100 gestures (40 swipes, 30 long-presses, 30 drags) started on
icon centers from `uiautomator dump`. No launches, no aborts, and the user's layout was
unchanged afterwards (`scratchpad/sc002_run.sh`).

## 5. Regression sweep

**Result (T046, 2026-12-10)**:

- Dragging the column 1 and column 4 icons straight down hovers over, and highlights, dock slot 1
  and dock slot 4 (feature 003). Each was dragged back to its origin.
- Glossy full-bleed icons render in the grid, the dock, the drag ghost and the reflections.
- With reduced motion (`animator_duration_scale` 0, saved value 1 restored afterwards), home
  renders and paging is instant.
- Full gate: 119/119 JVM tests, `verifyRoborazziDebug` and `checkNoWidgetSupport` green. 18/18
  instrumented tests pass on the Pixel 10. The baseline profile was regenerated (16,682 lines; new
  classes covered).

- Drag an icon from each column straight into the dock. It lands in the slot beneath (feature 003).
- Glossy full-bleed icons are unchanged in the grid, dock, folders and drag ghost.
- Run reduced motion: first save the current value with
  `adb shell settings get global animator_duration_scale`, then
  `adb shell settings put global animator_duration_scale 0` and repeat step 2. Write the **saved** value
  back afterwards, not `1` (`scripts/device-data-guard.sh restore` also does this).
