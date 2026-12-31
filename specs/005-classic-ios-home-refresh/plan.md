# Implementation Plan: Classic iOS Home Screen Refresh

**Branch**: `005-classic-ios-home-refresh` | **Date**: 2026-12-10 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/005-classic-ios-home-refresh/spec.md`

## Summary

This plan brings the home screen closer to classic iPhone OS in five ways:

1. **Instant launch feel** (P1): The tap detector already fires on release with no wait
   ([research R1](./research.md#r1-where-the-perceived-tap-to-launch-delay-comes-from)). The
   perceived delay comes from launching with an empty source `Rect` and no `ActivityOptions`,
   plus having no pressed state. Fix: a pressed scrim on finger-down, launching from the icon's
   bounds with a scale-up animation, a same-app 500 ms guard, and trace markers.
2. **Equal-gap grid, bigger icons and a classic font** (P2): `IosGridMetrics` derives row gap and
   top gap from the column gap. Icons become `0.7125 × W/4` (+16%). Labels are single-line,
   `0.178 × icon` (−11%), set in bundled TeX Gyre Heros Bold (a Helvetica clone), with a shadow.
3. **Inclined glass dock shelf** (P3): A trapezoid `Canvas` shelf behind the dock, with a back
   highlight, front lip and mirrored icon reflections. Dock labels are added and the dock is
   re-anchored so labels fit above the safe bottom.
4. **Choosable backgrounds** (P4): Black, iOS 6 (2048² original) and iOS 4 (640 × 960 upscaled
   3×), persisted in a new `settings` DataStore. A long-press on empty space now opens a menu
   with **Edit Home Screen** and **Background**.
5. **Spec fixes found while planning**: Equal spacing is impossible in short landscape, so row gap
   = top gap still holds but the column gap is wider. FR-007 was tightened to 18% to meet SC-004.

## Technical Context

**Language/Version**: Kotlin 2.5.0 (JVM 17 target; tests need JDK 21 for Robolectric SDK 36)

**Primary Dependencies**: Jetpack Compose (BOM `2026.12.00`), Material 3 (`DropdownMenu`,
`ModalBottomSheet`), AndroidX DataStore Preferences 1.3.0, `android.app.ActivityOptions`,
`android.os.Trace`, Kotlinx Coroutines 1.11.0

**Storage**: DataStore Preferences. The new file `settings` has key `home_background`. The existing
`layout` store is unchanged.

**Testing**: JUnit 4.13.2, Truth 1.4.5, Robolectric 4.18.1 with Compose `createComposeRule`,
Roborazzi 1.81.0 goldens, AndroidX Compose UI Test (`androidTest`), and Perfetto for on-device
latency.

**Target Platform**: Android (`minSdk 29`, `targetSdk 36`, `compileSdk 37.1`). Reference device:
Pixel 10.

**Project Type**: Mobile app (`:app` launcher module plus `:benchmark`)

**Performance Goals**: First visible launch-animation frame within 16 ms of finger lift in at least 95% of taps, and within 33 ms in all (SC-001). The automated proxy is up event → `startMainActivity` call. Background switch
< 1 s (SC-007). No jank from the shelf and reflections (one `Canvas`, cached bitmaps).

**Constraints**:

- Preserve feature 004 gesture arbitration (300 ms hold, 8 dp drag, touch slop) and feature 003
  alignment and glossy icons.
- APK growth stays under about 2.5 MB (two JPEGs plus one OTF).
- Wallpapers are decoded off the main thread and downsampled to screen size.
- Keep accessibility: TalkBack, 48 dp targets, RTL, and 200% font scale.

**Scale/Scope**: About 12 source files touched or added, plus 3 assets, 1 script, and tests.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- `.specify/memory/constitution.md` is still an unfilled template, so no project-specific gates
  are defined.
- Repository invariants checked:
  - No widget support (`:app:checkNoWidgetSupport`): untouched.
  - The 004 gesture timings are unchanged.
  - The 003 grid-to-dock alignment holds (contract I3).
  - The 002 contract values are explicitly superseded by
    [home-refresh-contract.md](./contracts/home-refresh-contract.md), so Roborazzi goldens are
    re-recorded on purpose: after the grid change (T019) and after the dock shelf (T049).
- **Gate result**: PASS before research and after design. No complexity violations.

## Project Structure

### Documentation (this feature)

```text
specs/005-classic-ios-home-refresh/
├── plan.md                          # This file
├── research.md                      # Phase 0 (R1–R9)
├── data-model.md                    # Phase 1
├── quickstart.md                    # Phase 1
├── contracts/
│   └── home-refresh-contract.md     # Phase 1: N1–N16, S1–S8, B1–B7, E1–E6, T1–T7
├── checklists/requirements.md
└── tasks.md                         # Phase 2 (/speckit-tasks; not created here)
```

### Source Code (repository root)

```text
scripts/
└── prepare-wallpapers.sh                   # NEW: download, verify, crop/upscale and encode both wallpapers

app/src/main/
├── res/
│   ├── font/tex_gyre_heros_bold.otf        # NEW: classic label face (GUST Font License)
│   └── drawable-nodpi/
│       ├── wallpaper_ios6.jpg              # NEW: from 2048² iPad @2x original
│       └── wallpaper_ios4.jpg              # NEW: 640×960 upscaled 3×
└── kotlin/dev/klarheit/launcher/
    ├── data/
    │   └── SettingsRepository.kt           # NEW: HomeBackground flow and setter (DataStore "settings")
    ├── model/
    │   └── HomeBackground.kt               # NEW: enum BLACK / IOS6 / IOS4
    ├── platform/
    │   └── AppLauncher.kt                  # LaunchSource + launch(app, source) + ActivityOptions scale-up + Trace
    └── ui/
        ├── components/
        │   ├── IosGridMetrics.kt           # equal-gap metrics, new icon/font ratios, dock/shelf geometry
        │   ├── IconLabel.kt                # single line, Heros Bold, shadow always on
        │   ├── AppIcon.kt                  # pressed scrim, reports tile window bounds + up uptime on tap
        │   ├── FolderIcon.kt               # pressed scrim, label style
        │   └── Gestures.kt                 # onPress / onPressEnd hooks (arbitration unchanged)
        ├── home/
        │   ├── HomeSurface.kt              # background layer, empty-area menu, shelf placement
        │   ├── PageGrid.kt                 # single-line labels; DockRow with labels
        │   ├── DockShelf.kt                # NEW: trapezoid glass shelf + reflections Canvas
        │   ├── EmptyAreaMenu.kt            # NEW: DropdownMenu (Edit Home Screen / Background)
        │   ├── BackgroundPicker.kt         # NEW: ModalBottomSheet with 3 thumbnails
        │   ├── HomeBackgroundLayer.kt      # NEW: async-decoded, cropped, fixed wallpaper
        │   ├── HomeViewModel.kt            # background state, edit-mode check, launch guard (menu state lives in HomeSurface)
        │   ├── HomeActions.kt / HomeUiState.kt
        │   └── HomeScreen.kt / MainActivity.kt # pass background state; factory gets SettingsRepository
        └── folder/FolderOverlay.kt         # scrim ≥ 60% over image backgrounds

app/src/test/kotlin/dev/klarheit/launcher/
├── ui/IosGridMetricsTest.kt                # rewritten for N1–N16, I1–I5
├── data/SettingsRepositoryTest.kt          # NEW
├── ui/home/EmptyAreaMenuTest.kt            # NEW (Robolectric + Compose)
├── ui/home/TapLaunchTest.kt                # NEW: fake launcher, bounds, guard, swipe no-launch
└── ui/HomeGridScreenshotTest.kt, ResponsiveLayoutScreenshotTest.kt   # goldens per background
```

**Structure Decision**: Keep the existing single `:app` module layout. New UI pieces go in
`ui/home/` next to their only consumer. Persistence goes in `data/`, beside `LayoutRepository`.

## Phase Outputs

- **Phase 0**: [research.md](./research.md). All unknowns are resolved: delay root cause,
  geometry, typeface, assets, persistence, menu, shelf, dock placement and background scope.
- **Phase 1**: [data-model.md](./data-model.md),
  [contracts/home-refresh-contract.md](./contracts/home-refresh-contract.md) and
  [quickstart.md](./quickstart.md).
- **Post-design constitution re-check**: PASS.

## Risks

| Risk | Mitigation |
|---|---|
| The iOS 4 upscale looks soft on 420 dpi screens | The artwork is soft-focus. Check `home_ios4.png` in the quickstart. If it is still soft, try a 2.5× upscale with mild unsharp masking. |
| `makeScaleUpAnimation` is ignored by some OEM launch transitions | Fall back to `makeClipRevealAnimation`. The pressed scrim still gives instant feedback. |
| Single-line labels truncate many names | This is the classic behavior the user chose. TalkBack still reads full names. |
| Landscape labels at about 9 dp are small | This is forced by 4 × 4 plus the dock in a 393 dp height (R2). Accepted. |
| Pre-existing flaky `HomeViewModelLaunchTest` | Rerun it alone. It is tracked outside this feature. |

## Complexity Tracking

No constitution violations to justify.
