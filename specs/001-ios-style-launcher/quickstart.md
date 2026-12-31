# Quickstart: iOS-Style App Grid Launcher

**Feature**: `001-ios-style-launcher` | **Date**: 2026-12-09

Runnable validation path from a clean checkout to a verified home screen. The
implementation itself lives in `tasks.md`; this file only says how to prove it
works. Contracts: [home-ui](./contracts/home-ui-contract.md),
[platform](./contracts/platform-contract.md),
[layout schema](./contracts/layout-snapshot.schema.json). Model:
[data-model.md](./data-model.md).

---

## 1. Prerequisites

| Requirement | Value | Verify |
|---|---|---|
| JDK | 21 (Robolectric refuses to create the SDK 36 sandbox on 17; `java -version` must report 21) | `java -version` |
| Android SDK | platform 37, build-tools 37.0.0 installed | `ls $ANDROID_HOME/platforms` |
| Environment | `ANDROID_HOME` or `local.properties` with `sdk.dir=/Users/<you>/Library/Android/sdk` | `cat local.properties` |
| Device/emulator | API 36+ (role APIs need 29+, targetSdk 36) | `adb devices` |
| Gradle | via wrapper only (9.9.3), never a global install | `./gradlew --version` |

One-time setup:

```bash
# from repository root (repo currently has no git metadata; wrapper files are committed)
printf 'sdk.dir=%s\n' "$HOME/Library/Android/sdk" > local.properties
./gradlew :app:tasks --quiet >/dev/null   # verifies JDK, SDK and AGP resolve
```

---

## 2. Build and unit-test

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Expected: `BUILD SUCCESSFUL`; the JVM suite covers the layout engine,
serialisation/migrations and the grid-metrics maths (see `data-model.md` §4).

Checked-in golden images: `app/src/test/screenshots/`.

```bash
# verify geometry against committed goldens
./gradlew :app:verifyRoborazziDebug

# regenerate goldens after an intentional metric change, then review the diff
./gradlew :app:recordRoborazziDebug
```

Expected: 4 golden variants pass (393 × 852, 412 × 915, 360 × 800, 800 × 1280)
with an empty layout, 20 apps, and 28 apps (24 grid + 4 dock).

---

## 3. Install and become the home app

```bash
./gradlew :app:installDebug
adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

Expected: the launcher appears as the home screen; the role screen is skipped on
this path. To test the role screen instead:

```bash
adb shell cmd role remove-role-holder android.app.role.HOME dev.klarheit.launcher
adb shell am force-stop dev.klarheit.launcher
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

Expected: role explanation screen with one primary button; tapping it opens the
system role dialog.

---

## 4. End-to-end validation scenarios

Run in order on a phone-sized device with at least 30 installed apps.

### V1 — Grid shape (P1, FR-002/003/004/005, SC-001/SC-002)

```bash
adb shell screencap -p /sdcard/v1.png && adb pull /sdcard/v1.png
```

Compare with a reference iPhone screenshot at the same aspect ratio.

- 4 columns × 6 rows + 4 dock icons visible without scrolling.
- Icons top-left anchored, no gaps between occupied cells.
- Every icon masked to the same squircle; labels single line, no overlap.
- Dock has no labels.

### V2 — Pages (P2, FR-006/007, SC-005)

```bash
adb shell input swipe 900 1200 200 1200 250   # next page
adb shell input swipe 200 1200 900 1200 250   # previous page
```

- Page changes in under 300 ms, dots update, dock unchanged and still tappable.
- Swiping past the last page does not create a blank page.

### V3 — Rearrange and folders (P3, FR-008/009/010, SC-008)

```bash
adb shell input swipe 540 1600 540 1600 800      # long-press empty area -> edit mode
```

- Long-press an icon and release → context menu (App info / Uninstall / Edit Home Screen).
- Hold and drag to an empty cell → icon lands there and leaves a gap.
- Drag an icon onto another → folder appears with a 3 × 3 preview; opening it
  shows both apps; back closes it and restores the page.
- Drag a 5th icon into a full dock → snackbar, no broken slot.

### V4 — Persistence and installs (P4, FR-012/013, SC-003/SC-004)

```bash
adb shell am force-stop dev.klarheit.launcher
adb shell input keyevent KEYCODE_HOME
adb shell pm install-existing <some.package>     # or `adb install <apk>`
adb shell pm uninstall <some.package>
```

- Layout identical after restart; new app appended at the end; uninstalled icon
  removed and the rest closes up; no duplicates.

### V5 — Widget absence (FR-014, SC-007)

```bash
./gradlew :app:checkNoWidgetSupport        # CI guard: sources + manifest
adb shell dumpsys package dev.klarheit.launcher | grep -i appwidget   # expect no output
```

Then manually exhaust the UI: long-press empty area, long-press icons and
folders, and open every screen — no widget option may exist. Sending a pin
request must not crash the launcher:

```bash
adb shell am start -a android.content.pm.action.CONFIRM_PIN_APPWIDGET \
  -n dev.klarheit.launcher/.MainActivity --es dummy 1
# expect: no crash, no dialog, home screen still interactive
```

### V6 — Insets, RTL, large fonts

```bash
adb shell settings put system user_rotation 1        # landscape
adb shell settings put system font_scale 2.0
adb shell settings put secure default_input_method com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME 2>/dev/null
adb shell cmd locale set-app-locales dev.klarheit.launcher --locales ar
```

- No icon or label hidden by cutout, gesture bar or navigation buttons.
- Landscape/tablet keeps 4 × 6 with proportionate spacing.
- 200% font: labels still one line; grid does not overlap.
- RTL: fill order mirrors right-to-left.

Reset afterwards:

```bash
adb shell settings put system user_rotation 0
adb shell settings put system font_scale 1.0
adb shell cmd locale set-app-locales dev.klarheit.launcher --locales ""
```

---

## 5. Automated suites

```bash
./gradlew :app:testDebugUnitTest                 # layout engine, storage, metrics
./gradlew :app:verifyRoborazziDebug              # visual goldens
./gradlew :app:connectedDebugAndroidTest         # Compose + Espresso interactions
./gradlew :benchmark:connectedBenchmarkAndroidTest  # startup + frame timing
```

Expected device results: all instrumented tests green; macrobenchmark p99 frame
time ≤ 16.6 ms and page settle ≤ 300 ms on the reference device.

Test-suite entry points are listed in
[platform-contract.md §8](./contracts/platform-contract.md#8-test-facing-contract).

---

## 6. Definition of verified

The feature is accepted when:

1. Unit + golden + instrumented suites pass in CI on the pinned toolchain.
2. V1–V6 were executed on a physical phone (`validation.md`), with the grid
   geometry asserted by `IosGridMetricsTest` and the goldens. The reference-iPhone
   reviewer comparison is out of scope (T084 dropped on 2026-12-10).
3. `:app:checkNoWidgetSupport` passes and `dumpsys` shows no widget registration.
4. A 100-app layout survives force-stop, reboot and an app install/uninstall
   cycle with zero moved, lost or duplicated icons.
