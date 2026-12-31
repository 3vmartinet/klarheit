# Quickstart: validating White Icon Backgrounds

Prerequisites: JDK 21 for Robolectric
(`JAVA_HOME=/Users/valentinmartinet/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`), a
free headless emulator (`-gpu host -no-window`). The Pixel receives only the final release install.

1. **Unit and screenshot tests** (about 5 min, hard timeout 15 min):
   `./gradlew :app:testDebugUnitTest` and `./gradlew :app:verifyRoborazziDebug`. Covers research R8:
   the 20-tile reference set (SC-001), settings round trip, view model, picker, menu order
   ([contract](./contracts/icon-background-contract.md) IB1–IB5, IR1–IR6); SC-003 by the
   Original → Dark → Original pixel test (T033). Existing goldens are a regression check only.
2. **Connected flow** on the emulator, with `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`:
   `IconBackgroundFlowTest` launches the real activity, opens the menu, picks each choice and checks a
   white Google icon's tile (mid-height, ~8% in from the left) changes within 1 s (SC-002, IP2). Then `build/011/restart011.sh` force-stops the launcher
   from the host, starts it again and checks the logcat marker of the loaded choice (SC-005, IP1).
3. **Visual check** with the release build on the emulator: screenshot the home grid, dock, a folder
   and the Safe for each choice in light and dark mode (`adb shell cmd uimode night yes|no`) and
   inspect them: white icons on the dark color or clear glass, colored icons unchanged, no white fringe.
4. **Palette change** (Android 12+): with "Dark" active, set a different wallpaper
   (`adb shell cmd wallpaper` or the system picker via adb), return home and confirm the dark tiles
   follow the new system color (research R4); note whether the activity was recreated
   (`adb shell dumpsys activity activities | grep -i klarheit`).
5. **Performance** (release build, emulator): `python3 -I build/011/jank011.py` pages home five times per
   choice; the median janky percentage with "Transparent" and "Dark" is at most 1 point above
   "Original"'s median (SC-004, IP3).
6. **Reboot**: `adb reboot`, unlock, confirm the choice is kept (SC-005).
7. **Finish**: install the release build on the Pixel through the Pi
   (`ssh val@192.168.50.1`, signer check first, `adb install -r`), confirm Klarheit is still the
   default home app. No tests on the Pixel.
