# Quickstart: validating 010 Pre-Opened Liquid Glass Safe

Prerequisites follow the owner's rules: every run has a hard timeout, grep-able progress markers
and a watchdog; connected checks use `emulator-5554` (`Medium_Phone_API_37.0`); the Pixel is not
touched until the final release install.

```sh
export JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home
export ANDROID_SERIAL=emulator-5554
```

## 1. JVM tests and goldens (about 3 min, cap 9 min)

```sh
timeout 540 ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug > build/010/unit.txt
```

Expected: all pass. The new Safe goldens (`safe_locked_*` and `safe_revealed_*` on `BLACK`, `IOS4`,
`IOS6`, in both light and dark modes) are recorded once with `recordRoborazziDebug` and checked by
eye for:

- pre-opened `Locked` look: only a centered frosted lock glyph with no text and no skeleton grid
  inside the glass; title above a frosted translucent glass panel with a bright refraction rim at
  top-left and bottom-right, fine brushed grain, blurred wallpaper visible through it;
- `Revealed` look: same glass and title, real apps inside, labels legible;
- dark mode shows dark smoked glass with light text; light mode shows light frosted glass with dark
  text; both meet the 4.5:1 text-contrast check;
- no icon/label visible inside `safe_locked`; `safe_title` above `safe_glass`;
- `BLACK` background shows the mode's soft glass gradient, not an opaque flat card.

`GlassBlurTest` and the updated `HomeViewModelSafeTest` run in the same JVM task.

## 2. Compose UI tests (Robolectric, included in step 1)

`SafeOverlayScreenshotTest` covers the locked surface, reveal swap, theme switch and visual rows
with fake/suspended state:

- S1/S3: `safe_panel`, `safe_title`, `safe_glass` and `safe_locked` exist while `safeUnlocking`;
  `Locked` has no `safe_content`, `safe_empty`, `icon_*` or Safe app labels, and `HomeScreen` passes
  `safeKeys = state.safeOverlayKeys()` (null while locked); the test also renders the locked overlay
  with non-null keys and asserts no `icon_*` under `safe_panel`, so no Safe icon can be requested; `safe_locked` has no text nodes and its single centered
  glyph is checked in the goldens/pixel cases (not by node count);
- S4/S13/S14/T1/T2: after `safeRevealed`, `safe_locked` is gone and content is in the same
  `safe_panel`; title bounds sit above glass bounds; glass/title bounds are identical locked vs
  revealed, including a multi-page Safe (dots row reserved); empty Safe shows `safe_empty`;
- A1/A3/A4/T1/T2: locked overlay exposes content description "Safe, locked"; locked taps and Back
  do not close it; revealed scrim/Back close;
- V1–V11/T3/T4/A2/P1/P2 (T5 in T005): goldens and pixel/contrast/theme-switch checks described in step 1;
  `safe_backdrop_ready` appears on image backgrounds and is absent for `BLACK`.

`HomeViewModelSafeTest` covers the state rows S1, S2, S4–S12 and S15 (including `Denied`,
`onCloseSafe` and `ON_STOP` ignored while locked; Reset while revealed closes the Safe, Reset while
locked keeps it `Locked` and lets the prompt resolve it), the `safeOverlayKeys()` helper and the
invariants.
`SafeFlowTest` repeats panel-before-result, grant, deny and the existing 008 flow on the emulator.

## 3. Connected tests (about 4 min, cap 20 min)

Boot the emulator if needed:

```sh
emulator -avd Medium_Phone_API_37.0 -no-boot-anim &
timeout 1200 ./gradlew :app:connectedDebugAndroidTest > build/010/connected.txt
```

Watch `adb logcat -s SafeFlowTest` for `SAFEFLOW step=` markers.

`SafeFlowTest` uses a gated `FakeSafeAuthenticator`:

1. triple tap empty space while the fake holds the unlock;
2. before releasing, assert `safe_panel`, `safe_title`, `safe_locked` exist and no `icon_*` in Safe;
3. release with `Granted`: the panel stays and `safe_content` appears;
4. repeat with `Denied`: `safe_panel` disappears and the layout is unchanged;
5. run the existing 008 flow (put, launch, remove, Reset/Undo) unchanged.

## 4. Emulator device check → `build/010/device-check.md`

1. Install debug and set the home role:
   ```sh
   ./gradlew :app:installDebug
   adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher
   ```
2. Back up/restore the test PIN safely (the command must always clear it):
   ```sh
   trap 'adb shell locksettings clear --old 1234' EXIT
   adb shell svc power stayon true
   adb shell locksettings set-pin 1234
   ```
3. Put an app in the Safe (long press → Put to Safe). Triple-tap empty space with one shell so the
   taps fall within the double-tap timeout:
   ```sh
   adb shell 'input tap X Y; input tap X Y; input tap X Y'
   ```
   Expected: the glass Safe panel with the "Safe" title is visible **behind** the PIN prompt before
   the PIN is entered; the locked panel shows only a single centered frosted lock glyph with no text
   and no app icons/labels; after `input text 1234` + `keyevent ENTER`, the app appears in the same
   panel with no open/scale/slide animation.
4. Cancel the prompt with Back: the panel closes, home unchanged. Repeat with screen off during the
   prompt: after turning on and failing the prompt, the panel closes; no stuck locked panel.
5. Take screenshots over `BLACK`, `IOS4` and `IOS6` (background picker) in both locked and revealed
   states, in both dark and light mode (`adb shell cmd uimode night yes|no`), for `build/010/`;
   inspect the blurred backdrop, refraction rim, brushed texture, title and theme-matched text.
6. With the Safe open, toggle `uimode night` between yes and no: the glass tint, title and labels
   update live and the Safe stays open/revealed without another unlock.
7. Record one triple-tap → PIN → reveal with `screenrecord` (`--time-limit 6`); build a contact
   sheet and confirm the panel is already present before the prompt returns and does not re-open.
   With the **release** build installed, time 10 open → reveal cycles with
   `python3 -I build/010/framestats010.py 11` (the first cycle is skipped): no reveal frame over
   50 ms (SC-004, owner decision 2026-12-19).
8. With the release build, scroll a Safe with more than 9 apps (`python3 -I build/010/jank010.py safe 5`):
   at most 5% janky frames in `dumpsys gfxinfo` (60 fps proxy, SC-004, contract P3).
9. Check reduced motion (`settings put global animator_duration_scale 0`): no
   shimmer/slide/scale/crossfade.
10. Clear the PIN at the end: `adb shell locksettings clear --old 1234`, restore the animator scale
    and the original system night mode.

## 5. Final release install on the Pixel → `build/010/release-install.md`

Last step only (task T025): build the release variant and install it on the Pixel 10
(`ANDROID_SERIAL=57021FDCR0068L`). Check the signing first; if an uninstall is needed it wipes the daily
layout, so back up app data and ask before losing it. Confirm Klarheit is still the default home app. No
tests or benchmarks run on the Pixel.
