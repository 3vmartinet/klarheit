# Quickstart: validating 013 (landscape side dock, folder previews, single drag image)

Run everything from the repository root. Logs go under `build/013/`; every run has a hard timeout and
grep-able markers, with a watchdog on long runs (owner rules). Device work targets the headless
emulator only; the Pixel receives only the final release install.

## Prerequisites

- JDK 21 for Robolectric: `export JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`
- Emulator: `~/Library/Android/sdk/emulator/emulator -avd Medium_Phone_API_37.0 -gpu host -no-window
  -no-boot-anim -port 5554`; second home page via the manifest-only pad APKs (see memory note);
  leave other sessions' emulators alone.

## 1. JVM suite and goldens (≈ 1 min; cap 20 min)

```sh
timeout 1200 ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug --console=plain > build/013/unit.txt 2>&1
```

Expect 0 failures. New tests to look for in the XML: `LandscapeGridMetricsTest`, `LandscapePagesTest`,
landscape cases of `HomeDropResolverTest`, `LandscapeHomeTest` (dock column, vertical dots, 4 × C grid,
vertical divider, vertical paging), `DragSourceHiddenTest`, `FolderPreviewIconTest`, `LabelProtectionTest`.
Contract: [landscape-home-contract.md](./contracts/landscape-home-contract.md) (L1–L8, M1–M9, P1–P3,
D1–D5, F1–F4, LP1–LP4).

Goldens: re-record with `recordRoborazziDebug`, then run the golden diff script (`build/013/golden_diff.py`,
modelled on 012's) to confirm the changes follow T030's rules (landscape, folder, T042's golden, labels on image
backgrounds within 4 dp).

## 2. Connected suite on the emulator (≈ 3 min; cap 15 min)

Wrap in `scripts/device-data-guard.sh backup` / `restore` with `KLARHEIT_GUARD_DIR` in the scratchpad
(the default folder holds the owner's real backup); the connected task uninstalls the app, so reinstall
and set the HOME role before `restore`.

```sh
ANDROID_SERIAL=emulator-5554 timeout 900 ./gradlew :app:connectedDebugAndroidTest --console=plain > build/013/connected.txt 2>&1
```

Expect the existing 34 tests plus the new landscape tests (rotation round trip ×10 keeps the saved
layout identical — SC-003; vertical paging; drag grid ↔ dock column) all passing.

## 3. Release build visual check on the emulator

Install the release APK, make it HOME, add the pad APKs, then with `adb`:

- `settings put system accelerometer_rotation 0; settings put system user_rotation 1` → landscape.
- Screenshot and check: dock column on the left with the vertical divider, vertical dots of portrait
  size, 4 rows × 6 columns, no dock content outside the start-edge column (SC-001, SC-001a).
- `input swipe` up/down → page changes; left/right → no change (SC-002).
- App locale `ar` → dock column on the right.
- Drag an app (`input motionevent DOWN/MOVE/UP`, 1.5 s hold): mid-drag screenshot shows the icon once
  (SC-005), in portrait and landscape and from an open folder.
- Folder (make it on the page, drag it into the dock): previews show icons, no letters (SC-004).
- iOS 4 and iOS 6 backgrounds, portrait and landscape: names readable over the brightest areas, no
  visible box (screenshots in `build/013/`); the ring gain and the 4 dp rule are measured in the JVM test
  T044, since the release build cannot render the unprotected variant (SC-007).
- Landscape jank: the 012 jank script in landscape, median ≤ portrait baseline + 1 pp (SC-006).
- Restore rotation, locale, role; uninstall pads and Klarheit; stop only the emulator you started.

## 4. Final

Full JVM suite again if code changed, then a release install on the Pixel (same signer, `install -r`,
HOME role check, screenshot), no tests on the Pixel.
