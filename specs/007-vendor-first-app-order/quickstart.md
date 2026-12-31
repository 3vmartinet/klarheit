# Quickstart: Validate Vendor-First Order, Reset and Undo Reset

Contract IDs refer to [contracts/reset-order-contract.md](./contracts/reset-order-contract.md);
the entities are in [data-model.md](./data-model.md).

## Prerequisites

```sh
export JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home
export ANDROID_SERIAL=57021FDCR0068L   # Pixel 10; an emulator may also be attached
```

The Pixel is the owner's daily launcher:

- The installed release build is not debuggable, and the guard needs `run-as`. Run
  `./gradlew :app:installDebug` before every `backup` (same signing key, data kept).
- Pair each `backup` with one `restore`; the guard refuses a second backup.
- Never run `pm clear`.

## 1. JVM tests (about 3 min; time-out at 9 min)

```sh
./gradlew :app:testDebugUnitTest --tests '*AppOrderTest' --tests '*LayoutEngineResetTest' \
  --tests '*LayoutEngineInsertSortedTest' --tests '*ReconciliationTest' \
  --tests '*LayoutRepositoryPreResetTest' --tests '*HomeViewModelResetTest'
./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug     # full suite, goldens unchanged
```

Expected: all pass. The tests cover O1–O3, M1–M7, R1–R4, U1–U6, I1–I5 and V1–V2.

## 2. Connected tests on the Pixel (ResetFlowTest alone about 4 min, time-out 10 min; full suite about 8 min, time-out 20 min)

```sh
./gradlew :app:installDebug
scripts/device-data-guard.sh backup
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  -Pandroid.testInstrumentationRunnerArguments.class=dev.klarheit.launcher.ResetFlowTest
#   (T022 runs the same command without the class filter: the full suite)
adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher   # safety net
scripts/device-data-guard.sh restore
# Run the last two lines whatever the test result (trap … EXIT), then report the test status.
```

`ResetFlowTest` uses an in-memory store and its own seeded layout (vendor and other
packages, one folder), so it never touches the real home screen. It does the following:

1. Long-presses an empty area and checks the Reset entry (M1).
2. Cancels and checks nothing moved (M4).
3. Confirms and reads the grid's `icon_<stableId>` tags in cell order:
   - vendor apps first, in package order (R2);
   - 0 folders (R1).
4. Opens the menu again, chooses Undo Reset and checks that the pre-reset `pages`, `dock` and
   `folders` are back (U1, V2).
   (It first waits for Undo Reset to be offered: the copy is stored asynchronously, and it waits
   for the restored layout and the cleared flag the same way.) Then checks Undo Reset is no
   longer offered (U4: the Undo itself ends it).
5. Resets again, waits for Undo Reset, drags one app onto another (a user change), waits for the store write, and checks
   that Undo Reset is gone (U4: a move ends it).

## 3. Device check of the real home screen (manual-free, via adb)

1. Install the debug build (`./gradlew :app:installDebug`), then `scripts/device-data-guard.sh backup`.
2. Run Reset on the installed launcher with `uiautomator` / `adb shell input` (long-press an
   empty cell, tap "Reset", tap "Reset" in the dialog). Read `RESET elapsedMs=` from
   `adb logcat` (SC-005). Then dump the layout:
   `adb exec-out run-as dev.klarheit.launcher cat files/datastore/layout.preferences_pb > build/007/after_reset.pb`.
   Decode `layout_snapshot` and compare the grid order with
   `adb shell cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.LAUNCHER`,
   sorted by O2 (R2, SC-001).
3. Kill the process with `adb shell am force-stop dev.klarheit.launcher`, press HOME, and check
   that Undo Reset is still offered (U3).
4. Install the probe APK built in `build/007/sortprobe/` (a no-code app, package
   `com.example.sortprobe`, one launcher activity, linked with `aapt2` and signed with
   `apksigner` using the debug key). Check that it sits between its neighbours and that nothing before it
   moved (I1–I3, SC-004). Uninstall it.
5. Choose Undo Reset and check that the folders and dock are back (U1, SC-007).
6. Restore the data guard backup. Build and install the **release** APK
   (`./gradlew :app:assembleRelease`; `adb install -r …/app-release.apk`) and confirm that
   `dev.klarheit.launcher` holds the home role.

## Expected outcome

- Every contract row is covered by a passing test or by a device check above.
- The owner's home screen is restored afterwards.
- A fresh release build is left on the Pixel.
