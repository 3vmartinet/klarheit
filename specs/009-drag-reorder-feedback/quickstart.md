# Quickstart: validating 009

The owner's rules apply:

- every run has a hard timeout, grep-able progress markers and a watchdog;
- devices: the emulator (`emulator-5554`, AVD `Medium_Phone_API_37.0`);
- the Pixel only gets the final release install.

```sh
export JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home
export ANDROID_SERIAL=emulator-5554
mkdir -p build/009
```

## 1. JVM tests, goldens and no-widget check (about 4 min, cap 9 min)

```sh
timeout 540 ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug :app:checkNoWidgetSupport > build/009/unit.txt 2>&1
```

- Expected: everything passes, including the new pure tests
  `DragReorderTest`, `DwellResolverTest`, `HomeViewModelDragTest`, `SwayTest`.
- Markers to grep while running: `DREORDER step=`, `DWELL step=`, `SWAY step=`.
- Existing idle/dock/folder goldens should not change: sway only runs during a drag and
  drag-state goldens are captured with reduced motion or a fixed clock. If a golden changes,
  re-record once with `./gradlew :app:recordRoborazziDebug` and inspect the diff by eye before committing.

## 2. Connected tests (about 5 min, cap 20 min)

Boot the emulator if it is not running:

```sh
emulator -avd Medium_Phone_API_37.0 -no-boot-anim &
adb wait-for-device
```

Then run:

```sh
timeout 1200 ./gradlew :app:connectedDebugAndroidTest > build/009/connected.txt 2>&1
```

- Watch `adb logcat -s DragReorderFeedbackTest DragInteractionTest FolderDragOutTest` for
  `DREORDER step=` / `DWELL step=` / `SWAY step=`.
- Expected: all tests pass, including:
  - single preview: source icon absent while `drag_ghost` is visible (grid, dock, folder
    drag-out); quick drops keep existing outcomes (D1–D12);
  - dwell timing: no swap at 590 ms, swap by 610 ms with ≥50% overlap; moving away/below
    threshold/changing target resets the timer; tie-break and placeholder rules (W1–W17);
  - swap chains, swap-back, dock↔grid, folder-over-app, folder drag-out swap and cancel;
    quick drops after swaps keep earlier swaps and the previous placeholder stays empty;
  - cancellation via Back, configuration change, `ON_STOP`/`onHomeHidden`, gesture cancel
    restores exact pre-drag content; refused drops restore pre-drag (C1–C11); a grid-source
    drag edge-paged two or more pages stays active and can dwell-swap/drop on the new page
    (W13);
  - sway semantics: every visible grid/dock app/folder tile has `TileSwayAngle` within
    ±2°, phases differ, drag preview/folder-overlay tiles stay 0, angle returns to 0 within
    300 ms after drop/cancel, and reduced motion gives 0 throughout while dwell/drop still
    work (Y1–Y9);
  - existing 006/008 suites (`FolderDragOutTest`, `DragInteractionTest`, `SafeFlowTest`,
    `ResetFlowTest`, etc.) still pass.

## 3. Emulator checks → `build/009/device-check.md`

1. Install and set as home:
   ```sh
   ./gradlew :app:installDebug
   adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher
   ```
2. **Recordings of drag basics** (SC-001/002/003, 10–20 short clips):
   - Record `screenrecord --time-limit 6 /sdcard/009_<n>.mp4` while running the drag tests
     or scripted `input` drags on the emulator, pull the clips to `build/009/clips/`, and
     extract frames with `ffmpeg`.
   - Check every frame of each drag: the dragged tile appears once as the preview (ghost)
     and zero times at its source; quick moves land correctly; a dwell of about 600 ms
     moves the overlapped icon to the source, shows an empty slot where it was, and release
     lands the dragged tile in that empty slot.
   - Record/check 20 dwell trials (swap between 0.5–1.0 s), 20 early releases (<0.5 s, folder
     created), 5-swap chains with exactly one placeholder, 10 dock↔grid swaps, 10 cancelled
     drags (Back/rotation/Home/ON_STOP) restoring the layout, 10 folder-tile-over-app dwell
     trials vs 10 app-over-folder holds (no swap, added to folder), and 10 folder drag-out
     dwell/cancel trials. Automation via connected tests supplies the exact counts and
     timing; recordings confirm the visual result.
3. **Sway recordings** (SC-007/008):
   - Record 10 drags with animations on, extract frames at ~100 ms steps, and verify:
     grid and dock tiles rotate smoothly around their centres with measurable 0.5–3°
     amplitude and non-synchronised phases; the drag preview and open-folder tiles do not
     rotate; all tiles are upright and still within 0.3 s of drop/cancel.
   - Turn system animations off (with a trap to restore them):
     ```sh
     trap 'adb shell settings put global animator_duration_scale 1; adb shell settings put global transition_animation_scale 1' EXIT
     adb shell settings put global animator_duration_scale 0
     adb shell settings put global transition_animation_scale 0
     ```
     Record 10 drags: zero tile rotation, while dwell swap, placeholder, quick-drop folder
     creation and cancel all still work. Restore both scales to `1` before continuing.
4. **Persistence**:
   - Do a drag with a swap chain and a folder drag-out swap, note the final arrangement, then
     `adb shell am force-stop dev.klarheit.launcher` and press Home (or `adb reboot`).
   - Verify the same arrangement (pages, dock, folders including displaced apps) is shown.
   - Reinstall the debug APK with `adb install -r` and verify the arrangement survives.
   - Confirm the layout snapshot is still v3: dump with the existing layout inspection
     method and check `version: 3` with no new fields.
5. **No-regression spot checks**: edge paging during drag still works, including a grid-source
   drag edge-paged two or more pages away without cancelling; a newly shown page sways; tap
   launch, folder open/close, Move icon, Safe restrictions and Reset/Undo Reset behave as
   before.

## 4. Release on the Pixel

The Pixel is not touched until here. The stored layout format is unchanged (v3), so no
migration is expected; back up the layout first as a guard:

```sh
ANDROID_SERIAL=57021FDCR0068L scripts/device-data-guard.sh backup
./gradlew :app:assembleRelease
ANDROID_SERIAL=57021FDCR0068L adb install -r app/build/outputs/apk/release/app-release.apk
ANDROID_SERIAL=57021FDCR0068L adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher
```

Verify the existing arrangement is shown and one drag with a dwell swap + drop persists
after pressing Home, then confirm the release is left installed on the Pixel.
