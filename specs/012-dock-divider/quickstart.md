# Quickstart: validating 012 Transparent Dock with Glass Divider

Prerequisites follow the owner's rules: every run has a hard timeout, grep-able progress markers and a
watchdog; connected checks use a free headless emulator (`emulator-5554`, API 37 / SDK 36 image); the
Pixel is touched only by the final release install. Record logs under `build/012/`.

```sh
export JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home
export ANDROID_SERIAL=emulator-5554
mkdir -p build/012
```

## 1. JVM tests and goldens (about 3–4 min, cap 12 min)

Record the goldens once (only after the implementation compiles and the new pixel tests pass), inspect
the dock goldens by eye, then verify:

```sh
timeout 240 ./gradlew :app:recordRoborazziDebug > build/012/record.txt
timeout 720 ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug > build/012/unit.txt
```

Expected: all pass. Check:

- `IosGridMetricsTest`: `dockDividerY` is midway between `dotsBottom` and `dockIconTop`,
  `dockInsetBottomY = dockIconTop + 0.5 × iconEdge`, both fit strictly between dots and icons for
  portrait, landscape and 200% font; old shelf-metric assertions are gone (contract G1–G3).
- `DockDividerTest` (contract V2–V4, V6, I5):
  - on a uniform mid-gray backdrop, pixels above the divider are exactly gray; all columns at the
    divider are brighter than gray; pixels just below the seam are darker than gray; sampled luminance
    increases monotonically with depth (≤ 1/255 row-to-row dithering tolerated) and returns to exact gray by `dockInsetBottomY`;
  - the border band is checked by fixed rows: `[0, 1.5 dp)` brighter than gray, `[1.5 dp, 2.5 dp)` at the
    seam composite (±2/255), no brighter row at or below 2.5 dp;
  - in a landscape window with side safe-area insets passed through HomeSurface's `safeInsets` test-hook parameter (grid width checked), divider highlight pixels exist at window
    x = 0 and x = windowWidth − 1 (under the insets) and dock icon bounds are unchanged;
  - with an empty dock over `BLACK`, every pixel below `dockInsetBottomY` to the last row is pure
    black (no fill, no bottom lip, including with a 48 dp bottom inset passed via `safeInsets`);
  - with a full dock over `BLACK`, pixels in slot gaps below the shadow and under the lower corners of
    dock icons are pure black (no reflection, no placeholder tint);
  - over `IOS6`, pixels below `dockInsetBottomY` equal `HomeBackgroundLayer(IOS6)` rendered alone at the same size (empty dock)
    (transparent dock on an image wallpaper);
  - `dock_divider` exists and `dock_shelf` is absent.
- Goldens: `dock_full_393x852`, `dock_empty_slot_393x852`, `dock_folder_393x852`, `dock_rtl_393x852`,
  `dock_under_navbar_393x852` show a transparent dock with the full-width glass divider and top inner
  shadow, no shelf, no lip and no reflections. Every other changed golden (`home_*`, `bg_*`, `dots_*`,
  `chrome_*`, `iconbg_*_home_*`, responsive goldens) differs only inside the dock band; nothing above
  `dockDividerY` changes.

## 2. Connected tests (about 4 min, cap 20 min)

Boot the emulator if needed, then run with the APK left installed:

```sh
emulator -avd Medium_Phone_API_37.0 -no-boot-anim &
timeout 1200 ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true > build/012/connected.txt
```

Expected: `TapLaunchTest`, `DragInteractionTest`, `FolderDragOutTest`, `SafeFlowTest` and the rest of
the existing suite pass unchanged (contract I1–I3). Protocol markers such as `TEST step=` are grepped
from logcat; back up and restore device data with `scripts/device-data-guard.sh` as in earlier
features.

## 3. Emulator visual check (release build) → `build/012/device-check.md`

Install the release build on the emulator, hold the home role, and capture scripted screenshots for
each case (use only adb commands, no manual taps):

```sh
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher
```

Check over `BLACK`, `IOS6` and `IOS4`, in light and dark mode (`adb shell cmd uimode night yes|no`):

1. Portrait: dock icons sit directly on the background; a thin full-width glass highlight with a dark
   seam spans the screen above them; the inner shadow starts under the seam and fades out by the icons'
   vertical middle; no shelf, lip, black bottom line or reflections.
2. Empty dock (move all four dock apps out temporarily): divider and shadow are still full width, the
   rest of the dock band is untouched background.
3. Dock with a folder and an empty slot: folder preview and labels are crisp above the shadow.
4. Landscape 852 × 393 and font scale 200%: divider lies between dots and icons with no overlap; with
   3-button navigation (side bar) the divider and shadow still reach both physical screen edges, under
   the navigation bar and any cutout.
5. RTL (`adb shell settings put system user_rotation …` not needed; use a fake RTL locale via
   `adb shell setprop persist.sys.locale ar-EG` + restart, or the existing `dock_rtl` golden):
   divider stays full width and symmetric.
6. Gesture and 3-button navigation insets: dock stays transparent to the bottom edge; no bottom edge
   line appears under the navigation bar.

Record results and file names in `build/012/device-check.md`.

## 4. Performance (release build, emulator)

Run five home-paging passes on the pre-feature baseline build and on the new build
(`dumpsys gfxinfo dev.klarheit.launcher reset` / `framestats`), compute the median janky-frame
percentage for each, and confirm the new median is at most 1 percentage point above the baseline
median (SC-006, contract P2). Use the existing benchmark script pattern under `build/011/` and log
results to `build/012/device-check.md`.

## 5. Scope check → `build/012/scope-check.md`

Confirm with a `git`-free diff against a pre-change copy of `app/src/main/AndroidManifest.xml` and
`app/build.gradle.kts` that neither changed, no permission/dependency/widget API was added, and no
DataStore key or layout snapshot version changed (contract I4). Run `./gradlew :app:checkNoWidgetSupport`.

## 6. Final release install on the Pixel → `build/012/release-install.md`

Last step only: build the release variant, install it on the Pixel through the Pi
(`ssh val@192.168.50.1`), check the signer first, `adb install -r`, and confirm Klarheit is still the
default home app. No tests or benchmarks run on the Pixel.
