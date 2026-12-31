# Quickstart: validating 008

The owner's rules apply:

- every run has a hard timeout, grep-able progress markers and a watchdog;
- devices: the emulator (`emulator-5554`, AVD `Medium_Phone_API_37.0`);
- the Pixel only gets the final release install.

```sh
export JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home
export ANDROID_SERIAL=emulator-5554
```

## 1. JVM tests and goldens (about 3 min, cap 9 min)

```sh
timeout 540 ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug > build/008/unit.txt
```

- Expected: everything passes.
- The folder-preview and dock goldens are re-recorded once with `recordRoborazziDebug`, then
  checked by eye (2 × 2 for 1–4 apps; shelf to the bottom edge).

## 2. Connected tests (about 4 min, cap 20 min)

Boot the emulator if it is not running:

```sh
emulator -avd Medium_Phone_API_37.0 -no-boot-anim &
```

Then run the suite:

```sh
timeout 1200 ./gradlew :app:connectedDebugAndroidTest > build/008/connected.txt
```

- Watch `adb logcat -s SafeFlowTest HomeTapsTest` for `SAFEFLOW step=` and `TAPS step=`.
- Expected: every test passes. `SafeFlowTest` uses a fake authenticator.

## 3. Emulator checks → `build/008/device-check.md`

1. Run `./gradlew :app:installDebug`, then
   `adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher`.
2. **Order and dock**: Reset from the empty-area menu. Then dump the layout with
   `build/007/layout_dump.py`:
   - the vendor block comes first;
   - the other apps follow in label order (labels from `cmd package` / the uiautomator dump);
   - dock slot 4 is the camera (contract O2, O6).
3. **Double tap** (20 times for SC-002, then 20 triple taps that open the Safe and must not
   change the page):
   swipe to page 2, then double-tap an empty cell. Send the taps in one shell,
   because separate `adb shell` calls take 100–300 ms each:
   `adb shell 'input tap X Y; input tap X Y'`.
   - Check `taps: page0 shownMs=` under 500 in `logcat -s Klarheit`.
   - Check with a uiautomator dump that page 1 shows ("Page 1 of 2").
   - Triple taps use the same one-shell form with three taps. With no screen lock yet, the
     Safe opens directly. Check `taps: Triple` and the Safe in a dump, press Back to close it,
     and check the page is unchanged.
4. **Safe with a real PIN** (first `trap 'adb shell locksettings clear --old 1234' EXIT` and
   `adb shell svc power stayon true`, so a killed step never leaves the PIN or the keyguard
   behind; `svc power stayon false` at the end):
   1. `adb shell locksettings set-pin 1234`.
   2. Put an app to the Safe with long press and the menu.
   3. Triple-tap empty space.
   4. Type the PIN with `input text 1234`, then `keyevent ENTER`.
   5. The Safe shows the app. Launch it, press Home, triple-tap again: the PIN is asked again.
   6. Cancel the prompt with Back: the Safe stays closed.
   7. Reset: the app is back on the grid. Undo Reset: it is in the Safe again.
   8. SC-005: repeat Put to Safe → unlock → check listed → Reset 10 times, reading
      `SAFE put elapsedMs=` from `logcat -s Klarheit` (must be under 500), and find apps by
      content-desc in uiautomator dumps. Then do 10 Back-cancels that leave the Safe closed.
   9. Finally `adb shell locksettings clear --old 1234`.
   10. Choose Uninstall on a user app. The system uninstall dialog shows (check
      `dumpsys activity activities`). Press Back: the app stays installed.
5. **Return animation**:
   1. Launch Clock from the grid and record a gesture Home with `screenrecord`, as in research
      R4.
   2. Make a contact sheet with `ffmpeg`.
   3. Expect one system window animation, no full-screen card, then a short bounce of the
      Clock icon.
   4. Each clip is 5 s (`--time-limit 5`), and its sheet samples 1.0–4.0 s, because the home
      screen appears about 1.5 s after Home.
   5. Repeat 20 times with
      `OUT=build/008 RUNS=20 ROTATED=0 SKIP_GUARD=1 scripts/record-launches.sh` (one short
      clip per return), after updating its tally to `Bounce`/`None` and adding the `OUT` and
      `SKIP_GUARD` overrides (SC-001; T039 step 5).
6. **Dock edge**: take screenshots in gesture mode and in 3-button mode, switching modes with
   `cmd overlay enable com.android.internal.systemui.navbar.threebutton` and back to
   `…gestural`. The shelf must reach the bottom edge.
7. **Folder preview**: make folders of 2 and 6 apps by dragging, then screenshot them.

## 4. Release on the Pixel

First back up the v2 layout, using the pre-008 debug APK saved in T001:

```sh
ANDROID_SERIAL=57021FDCR0068L adb install -r build/008/pre008-debug.apk
ANDROID_SERIAL=57021FDCR0068L scripts/device-data-guard.sh backup
```

Then build and install the release:

```sh
./gradlew :app:assembleRelease
ANDROID_SERIAL=57021FDCR0068L adb install -r app/build/outputs/apk/release/app-release.apk
ANDROID_SERIAL=57021FDCR0068L adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher
```

The owner's existing v2 layout migrates to v3 on its first save. Nothing is re-sorted.
