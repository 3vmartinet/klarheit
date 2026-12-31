# Implementation Plan: White Icon Backgrounds

**Branch**: `011-white-icon-backgrounds` | **Date**: 2026-12-19 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/011-white-icon-backgrounds/spec.md`

## Summary

1. **Saved choice** (US3). A new `IconBackground` enum (`ORIGINAL`, `TRANSPARENT`, `DARK`) is stored
   in the existing `settings` DataStore next to the home background, read by `HomeViewModel` into
   `HomeUiState.iconBackground`, applied in memory first and then persisted, like
   `onBackgroundChosen` ([R1](./research.md#r1-where-the-choice-is-stored)).
2. **Picker** (US3). The empty-area menu gains "Icon Backgrounds" right after "Background"; it opens
   a bottom sheet with three choices, each previewed on a sample white icon tile, applied at once
   and marked when active, like `BackgroundPicker` ([R7](./research.md#r7-picker)).
3. **White detection and replacement** (US1, US2). `FullBleedIconRenderer` renders the tile exactly
   as today, then, when the choice is not `ORIGINAL`, classifies it: an icon has a white background
   when each of the four sides of its outline is at least 90% near-white. If so, a flood fill from the
   tile's outer edge over near-white pixels replaces that region with the dark color or with
   transparency, and the anti-aliased pixels next to it are un-blended from white; white not connected
   to the edge is kept. The renderer reports whether it edited the icon
   ([R2](./research.md#r2-what-counts-as-white), [R3](./research.md#r3-replacing-the-white-region)).
4. **Dark color** (US1). Resolved per configuration from the system palette: Android 14+
   `system_background_dark`, Android 12–13 `system_neutral1_900`, Android 10–11 the existing
   `#1C1C1E` neutral plate. A wallpaper color change recreates the activity, so the color is read
   again and the icons re-render ([R4](./research.md#r4-the-system-dark-color)).
5. **One rendering path for every surface** (FR-007). An `IconStyle` (choice + dark color) is
   provided through a `CompositionLocal` (default `ORIGINAL`) from `HomeScreen`; `AppIcon` (home pages,
   folders, the Safe, drag ghost) and the dock's reflection pass it to `IconLoader`, whose cache key
   includes it. `IconLoader` gets an `IconSource` seam so JVM tests feed synthetic drawables through
   the real render path.
   "Original" entries stay cached, so going back is instant and pixel-identical
   ([R5](./research.md#r5-cache-and-surfaces)).
6. **Transparent tiles** (US2). For icons the editor changed (and only those), `AppIcon` and the dock
   reflection stop painting the per-app placeholder color under the loaded bitmap, so the surface
   behind shows through. Gloss and rim stay; the rim tone detector already falls back to the light
   rim on transparent edges; the drop shadow is drawn outside the squircle only
   ([R6](./research.md#r6-transparent-tiles-gloss-rim-and-shadow)).
7. **No layout, permission or dependency change.** The saved layout schema is unchanged.

## Technical Context

**Language/Version**: Kotlin 2.5 (JVM target 17), single Android module `:app`

**Primary Dependencies**: Jetpack Compose (BOM 2026.12.00), Material 3, AndroidX DataStore
Preferences, `LauncherApps` for icons; no new dependency

**Storage**: Existing `settings` Preferences DataStore, new key `icon_background` (string)

**Testing**: JUnit 4 + Robolectric (SDK 36, JDK 21) + Truth, Compose UI test, Roborazzi goldens;
connected tests on the emulator (`emulator-5554`, or a free headless one)

**Target Platform**: Android 10+ (minSdk 29, targetSdk 36); dark color sourced from the system
palette on Android 12+

**Project Type**: Mobile app (home launcher)

**Performance Goals**: New look on every visible icon within 1 s of a change (SC-002); home scrolling
no jankier than with "Original" (SC-004); replacement runs on `Dispatchers.IO`, never on the main
thread

**Constraints**: "Original" must stay pixel-identical (FR-009/SC-003); icon cache budget unchanged
(5% of heap); the Pixel only receives the final release install

**Scale/Scope**: About 30–150 installed apps; 1 enum, 1 picker, the renderer, the loader key and
3 icon consumers touched

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is an unfilled template, so there are no principles to check.
Gate: PASS (nothing to violate). Post-design re-check: PASS.

Project rules applied instead (owner's standing instructions): automation over manual checks, hard
timeouts and grep-able progress markers on device runs, tests on the emulator, data backup and
release-only install on the Pixel.

## Project Structure

### Documentation (this feature)

```text
specs/011-white-icon-backgrounds/
├── plan.md              # This file
├── research.md          # Phase 0
├── data-model.md        # Phase 1
├── quickstart.md        # Phase 1
├── contracts/
│   └── icon-background-contract.md
├── checklists/
│   └── requirements.md
└── tasks.md             # /speckit-tasks (not created here)
```

### Source Code (repository root)

```text
app/src/main/kotlin/dev/klarheit/launcher/
├── model/IconBackground.kt                 # new: enum + fromStored
├── data/SettingsRepository.kt              # + iconBackground flow, setIconBackground
├── icons/
│   ├── IconStyle.kt                        # new: choice + dark color, cache-key fragment
│   ├── WhiteBackgroundEditor.kt            # new: classify + edge flood fill + blend (pure, testable)
│   ├── FullBleedIconRenderer.kt            # render(drawable, size, style)
│   └── IconLoader.kt                       # load/cached take IconStyle; key includes it
├── ui/
│   ├── components/
│   │   ├── IconStyleLocal.kt               # new: LocalIconStyle + rememberIconStyle (system dark color)
│   │   └── AppIcon.kt                      # pass style; no placeholder under an edited bitmap
│   └── home/
│       ├── HomeUiState.kt / HomeViewModel.kt   # iconBackground + onIconBackgroundChosen
│       ├── HomeScreen.kt                   # provide LocalIconStyle
│       ├── HomeSurface.kt                  # menu entry + picker sheet state
│       ├── EmptyAreaMenu.kt                # "Icon Backgrounds" item
│       ├── IconBackgroundPicker.kt         # new: bottom sheet with three choices
│       └── DockShelf.kt                    # pass style; no placeholder under an edited reflection
app/src/test/kotlin/dev/klarheit/launcher/
├── icons/WhiteBackgroundEditorTest.kt      # classification + replacement on synthetic bitmaps
├── data/SettingsRepositoryIconBackgroundTest.kt
├── ui/home/HomeViewModelIconBackgroundTest.kt
├── ui/home/IconBackgroundPickerTest.kt
└── ui/home/IconBackgroundScreenshotTest.kt # Roborazzi goldens, 3 choices × light/dark
app/src/androidTest/kotlin/dev/klarheit/launcher/
└── IconBackgroundFlowTest.kt               # real activity: menu → choice → icons change (restart: build/011/restart011.sh)
```

**Structure Decision**: Existing single-module app; new code follows the current package split
(`model`, `data`, `icons`, `ui/components`, `ui/home`). Detection and replacement live in a pure
helper so they are unit-tested on synthetic bitmaps without a device.

## Complexity Tracking

No constitution violations to justify.
