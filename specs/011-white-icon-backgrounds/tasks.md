---
description: "Tasks for 011 White Icon Backgrounds"
---

# Tasks: White Icon Backgrounds

**Input**: Design documents from `specs/011-white-icon-backgrounds/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/icon-background-contract.md](./contracts/icon-background-contract.md),
[quickstart.md](./quickstart.md)

**Tests**: Included. The plan's testing strategy (research R8) and the quickstart define unit, screenshot,
connected and performance checks, and the owner asks for automated verification.

**Organization**: Grouped by user story. Paths: main code under `app/src/main/kotlin/dev/klarheit/launcher/`, unit tests under `app/src/test/kotlin/dev/klarheit/launcher/`,
device tests under `app/src/androidTest/kotlin/dev/klarheit/launcher/`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: the user story the task belongs to (US1, US2, US3)

---

## Phase 1: Setup

**Purpose**: A green baseline, including the already-saved removal of "Edit Home Screen" from the
empty-area menu (contract IB1).

- [X] T001 Run `./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleRelease` with JDK 21 (hard timeout 15 min) and log the result to `build/011/baseline.txt`; fix any failure caused by the "Edit Home Screen" removal in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/EmptyAreaMenu.kt`, `app/src/test/kotlin/dev/klarheit/launcher/ui/home/EmptyAreaMenuTest.kt` and `app/src/androidTest/kotlin/dev/klarheit/launcher/DragInteractionTest.kt` before continuing

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: The saved choice and the style plumbing every story uses.

**⚠️ No user story work starts before this phase is done.**

- [X] T002 [P] Create the `IconBackground` enum (`ORIGINAL`, `TRANSPARENT`, `DARK`) with `fromStored` in `app/src/main/kotlin/dev/klarheit/launcher/model/IconBackground.kt` per data-model.md IconBackground
- [X] T003 [P] Create `IconStyle` with fields per data-model.md `IconStyle.background`, `IconStyle.darkArgb` and `IconStyle.cacheKeyPart` (`ORIGINAL` gives an empty part so today's cache keys are unchanged, research R5) in `app/src/main/kotlin/dev/klarheit/launcher/icons/IconStyle.kt`
- [X] T004 Add `iconBackground: Flow<IconBackground>` and `setIconBackground` under key `icon_background` to `app/src/main/kotlin/dev/klarheit/launcher/data/SettingsRepository.kt` (missing, unknown or unreadable → `ORIGINAL`, research R1)
- [X] T005 Add `iconBackground` (nullable until the first DataStore emission, data-model.md `HomeUiState.iconBackground`; `ORIGINAL` at init when the view model has no `SettingsRepository`, as in tests) to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeUiState.kt` and observe/persist it in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt` with `onIconBackgroundChosen` (in memory first, then persist; failed write keeps the session value; Reset and Undo Reset leave it unchanged; log `ICONBG011 loaded=<choice>` on the first emission; research R1, R5)
- [X] T006 Make `IconLoader.load` and `IconLoader.cached` take an `IconStyle` and return `LoadedIcon(bitmap, edited)` (data-model.md Cached icon), append the effective key part to the cache key (`""` for suspended apps, which render as `ORIGINAL`, otherwise `IconStyle.cacheKeyPart`, data-model.md), log `ICONBG011 load style=<effective> suspended=<bool>` on each render, and add an `IconSource` seam as a defaulted trailing constructor parameter (app → `Drawable?`, default `LauncherApps`, so existing `IconLoader(context)` call sites compile) in `app/src/main/kotlin/dev/klarheit/launcher/icons/IconLoader.kt` and `app/src/main/kotlin/dev/klarheit/launcher/icons/IconCache.kt`; pass the style through `FullBleedIconRenderer.render` in `app/src/main/kotlin/dev/klarheit/launcher/icons/FullBleedIconRenderer.kt` without changing `ORIGINAL` output (contract IR1, research R5)
- [X] T007 Create `LocalIconStyle` (type `IconStyle?`; default `ORIGINAL` when there is no provider, as in tests) and `rememberIconStyle(background)` returning `null` while `HomeUiState.iconBackground` is `null` (data-model.md) and otherwise resolving the dark color per configuration (API 34+ `android.R.color.system_background_dark`, API 31–33 `system_neutral1_900`, else `FullBleedIconRenderer.DARK_NEUTRAL_PLATE`; same color in light and dark mode; research R4, R5) in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconStyleLocal.kt`, and provide it from `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`
- [X] T008 Read `LocalIconStyle` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockShelf.kt`: load nothing while it is `null` (no white flash, contract IP5); otherwise pass it to `IconLoader`, use `LoadedIcon.bitmap` for drawing, `averageColor` and `IconRimToneDetector`, carry `edited` in `Reflection.AppTile`, and key `produceState` on the effective key part (`""` for suspended apps, else `IconStyle.cacheKeyPart`, data-model.md) (FR-007, FR-008, research R5)
- [X] T009 [P] Test the settings round trip, defaults and read errors in `app/src/test/kotlin/dev/klarheit/launcher/data/SettingsRepositoryIconBackgroundTest.kt`
- [X] T010 [P] Test choose, persist, failed write, the `null` value before the first emission, `ORIGINAL` without a repository, and Reset and Undo Reset both keeping the choice in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelIconBackgroundTest.kt`
- [X] T011 Run the full JVM suite and `verifyRoborazziDebug` as a regression check (existing goldens show letter placeholders, so they do not exercise the renderer; SC-003 is tested by T033); log to `build/011/foundation.txt`

**Checkpoint**: the choice is stored and reaches every icon; nothing looks different yet.

---

## Phase 3: User Story 1 - Darken white icon backgrounds (Priority: P1) 🎯 MVP

**Goal**: With "Dark", every white-background icon is drawn on the system dark color everywhere icons
appear; other icons are unchanged.

**Independent test**: in a test, provide `LocalIconStyle` = `DARK` and feed synthetic icons through the
`IconSource` seam (the picker arrives in US3); compare home, dock, folder and Safe renders before and
after: only white-background icons change.

### Tests for User Story 1

- [X] T012 [P] [US1] Build the 20-tile synthetic reference set (8 white, 4 near-white, 8 colored or dark, including a white circle on a white plate, a black logo on white, a pastel-blue logo on white, a thin ring logo enclosing white, light yellow #FFF9C4, a white band on blue, a white tile crossed by a colored band through the middle, and a gradient); run part of it through `FullBleedIconRenderer.render` (a legacy white circle on transparent, a legacy white tile with a baked-in shadow — kept white, the known limitation — and an adaptive icon with a white background layer); test classification with the per-side rule (SC-001, research R2) and replacement: enclosed white kept, no pale fringe at a red edge, solid pastel logo pixels unchanged (FR-003, research R3) in `app/src/test/kotlin/dev/klarheit/launcher/icons/WhiteBackgroundEditorTest.kt`
- [X] T013 [P] [US1] Add Roborazzi goldens of the home grid and dock with synthetic white and colored icons fed through the `IconSource` seam and `LocalIconStyle` = `DARK` provided explicitly, light and dark mode, in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/IconBackgroundScreenshotTest.kt` (contract IR3, IR6)

### Implementation for User Story 1

- [X] T014 [US1] Implement `WhiteBackgroundEditor` (near-white test, ≥ 90% near-white on each side of the outline, 4-connected fill from the tile border, un-blending only non-near-white pixels within 2 px of the fill against the local logo color with solid pixels (a ≥ 0.98) left unchanged, returning whether it edited; research R2/R3) with a `DARK` replacement in `app/src/main/kotlin/dev/klarheit/launcher/icons/WhiteBackgroundEditor.kt`
- [X] T015 [US1] Apply the editor in `FullBleedIconRenderer.render` when `IconStyle.background` is `DARK`, using `IconStyle.darkArgb` (data-model.md), in `app/src/main/kotlin/dev/klarheit/launcher/icons/FullBleedIconRenderer.kt`; confirm the rim detector then picks the light rim (research R6)
- [X] T016 [US1] Verify the dark look in folders, the Safe (`FolderPager`) and the drag ghost (`DragGhost`), which use `AppIcon`, and that a suspended white app stays Original and switches when unsuspended, by extending `app/src/test/kotlin/dev/klarheit/launcher/ui/home/IconBackgroundScreenshotTest.kt` with folder, Safe, drag-ghost and suspended scenes, each wrapped in an explicit `LocalIconStyle` provider with seam-fed icons (FR-007, contract IR5)
- [X] T033 [US1] Test SC-003: render a white icon through the `IconSource` seam as Original, then Dark, then Original again and assert the last bitmap is pixel-identical to the first and keeps the same cache key, in `app/src/test/kotlin/dev/klarheit/launcher/icons/IconLoaderStyleTest.kt` (FR-009, contract IR1)
- [X] T017 [US1] Record and inspect the US1 goldens, then run the JVM suite; log to `build/011/us1.txt`

**Checkpoint**: "Dark" works end to end when set programmatically.

---

## Phase 4: User Story 2 - Make white icon backgrounds transparent (Priority: P2)

**Goal**: With "Transparent", the white region is removed; the surface behind shows through a clear
glass tile that keeps gloss and the light rim.

**Independent test**: provide `LocalIconStyle` = `TRANSPARENT` with synthetic icons through the
`IconSource` seam over the black, iOS 4 and iOS 6 backgrounds and inside a folder and the Safe: the background shows through where the white was; the symbol, gloss and
rim stay; other icons are unchanged.

### Tests for User Story 2

- [X] T018 [P] [US2] Extend `app/src/test/kotlin/dev/klarheit/launcher/icons/WhiteBackgroundEditorTest.kt` with `TRANSPARENT` cases: filled pixels have alpha 0, an anti-aliased red edge pixel becomes red with alpha equal to its coverage, solid pastel logo pixels stay fully opaque and unchanged, enclosed white is kept (research R3)
- [X] T019 [P] [US2] Add `TRANSPARENT` goldens over all three home backgrounds, in a folder and in the Safe, light and dark mode, with seam-fed icons and an explicit `LocalIconStyle` provider, to `app/src/test/kotlin/dev/klarheit/launcher/ui/home/IconBackgroundScreenshotTest.kt`; include a non-white adaptive icon with a partly transparent background layer to show its placeholder is unchanged (contract IR4, IR5, IR6)

### Implementation for User Story 2

- [X] T020 [US2] Add the `TRANSPARENT` replacement to `app/src/main/kotlin/dev/klarheit/launcher/icons/WhiteBackgroundEditor.kt` and select it in `app/src/main/kotlin/dev/klarheit/launcher/icons/FullBleedIconRenderer.kt`
- [X] T021 [US2] Stop painting the per-app placeholder under a loaded bitmap only when the cached icon's `edited` flag is true (data-model.md Cached icon) in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt` and in the dock reflection in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockShelf.kt`; keep `GlossyOverlay`, the rim and the outside-only shadow (FR-005, FR-006, research R6)
- [X] T022 [US2] Record and inspect the US2 goldens, then run the JVM suite; log to `build/011/us2.txt`

**Checkpoint**: "Transparent" works end to end when set programmatically.

---

## Phase 5: User Story 3 - Choose and revert the option (Priority: P3)

**Goal**: The user finds "Icon Backgrounds" in the empty-area menu, picks one of three choices, sees the
active one, and can return to "Original".

**Independent test**: long-press empty home space, open "Icon Backgrounds", switch through the three
choices: each applies at once, the active one is marked, "Original" restores every icon.

### Tests for User Story 3

- [X] T023 [P] [US3] Test menu order (Background, then Icon Backgrounds, no Edit Home Screen; contract IB1) and that the entry opens the picker (IB2) in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/EmptyAreaMenuTest.kt`
- [X] T024 [P] [US3] Test the picker's order, tags, content descriptions, radio semantics, check mark, apply-on-tap, staying open, and closing on Back (contract IB3, IB4) in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/IconBackgroundPickerTest.kt`
- [X] T034 [US3] Test that taps on the home screen are blocked while the picker is open (no Safe triple tap) and that `EmptyAreaMenuState.Saver` round-trips five entries and restores three- and four-entry lists, in `app/src/test/kotlin/dev/klarheit/launcher/ui/home/EmptyAreaMenuTest.kt` (contract IB5)

### Implementation for User Story 3

- [X] T025 [US3] Create `IconBackgroundPicker` (bottom sheet titled "Icon Backgrounds", three sample tiles rendered through `WhiteBackgroundEditor`, research R7) in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/IconBackgroundPicker.kt`
- [X] T026 [US3] Add the "Icon Backgrounds" item (`menu_icon_backgrounds`) after "Background" and `iconPickerOpen` to `EmptyAreaMenuState` (its `Saver` writes five entries and still restores three- and four-entry lists) in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/EmptyAreaMenu.kt`; add `onIconBackgroundChosen` to `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeActions.kt`; show the picker, include `iconPickerOpen` in `tapsBlocked` and wire the action in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` (research R7)
- [X] T027 [US3] Write the connected flow test that launches the real activity (`HomeScreen` with its view model; `LocalIconStyle` is provided only there): menu → picker → Dark, back to Original, then Transparent, back to Original; each change is measured on a white Google icon's `icon_<id>` node at mid-height ~8% in from its left edge, polling until its luminance is within 0.1 of the expected target (white for Original, the dark color for Dark, the home background for Transparent), within 1 s (SC-002, contract IP2); grep-able `ICONBG011 step=` markers, in `app/src/androidTest/kotlin/dev/klarheit/launcher/IconBackgroundFlowTest.kt`
- [X] T035 [US3] Write `build/011/restart011.sh` for the debug build (`AppDiagnostics` logs only there): pick a choice through the UI (adb), `am force-stop` the launcher, clear logcat, start it again and, for the new process id only, check the `ICONBG011 loaded=` marker for the same choice and that no `ICONBG011 load style=ORIGINAL suspended=false` line precedes it (no white flash), with a hard timeout (SC-005, contract IP1, IP5)

**Checkpoint**: all three stories work through the real UI.

---

## Phase 6: Polish & cross-cutting

- [X] T028 Run the full JVM suite, `verifyRoborazziDebug` and the connected suite on a free headless emulator (with `leaveApksInstalledAfterRun=true`, hard timeouts and a watchdog); log to `build/011/connected.txt`
- [X] T029 Validate on the emulator with the release build per quickstart steps 3, 4 and 6: screenshots for each choice in light and dark mode, the dark tiles following a wallpaper palette change (add a `WallpaperManager.OnColorsChangedListener` in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconStyleLocal.kt` if the activity is not recreated; research R4), and the choice surviving a reboot; log to `build/011/device-check.md`
- [X] T030 Write `build/011/jank011.py` and measure home paging janky frames five times per choice on the release build; pass when the median with Dark or Transparent is at most 1 point above Original's median (SC-004, contract IP3); log to `build/011/device-check.md`
- [X] T031 Confirm no new permission, network access or dependency (`git`-free diff of `app/src/main/AndroidManifest.xml` and `app/build.gradle.kts` against `build/011/baseline.txt` notes; FR-010, contract IP4) and record it in `build/011/scope-check.md`
- [X] T032 Install the release build on the Pixel through the Pi (`ssh val@192.168.50.1`, signer check first, `adb install -r`), confirm Klarheit is still the default home app, and log to `build/011/release-install.md` (quickstart step 7; no tests on the Pixel)

---

## Dependencies & execution order

- **Setup (T001)** → **Foundational (T002–T011)** → user stories.
- **US1 (T012–T017, T033)** needs the foundation. **US2 (T018–T022)** needs T014 (the editor) and T015's renderer hook.
  **US3 (T023–T027, T034, T035)** needs the foundation, US1 and US2: the picker offers all three choices, its
  sample tiles render Transparent (T020), and T027 checks every choice (T020, T021).
- **Polish (T028–T032)** after all stories. T032 last.

Within each story: tests first (they fail), then implementation, then goldens and the suite.

## Parallel opportunities

- Foundational: T002 ∥ T003; T009 ∥ T010 once T004/T005 are done.
- US1: T012 ∥ T013 before T014.
- US2: T018 ∥ T019 before T020.
- US3: T023 ∥ T024, then T034 (same file as T023), before T025.

```text
# Example: start US1
Task T012: reference-set tests in WhiteBackgroundEditorTest.kt
Task T013: DARK goldens in IconBackgroundScreenshotTest.kt
```

## Implementation strategy

- **MVP**: US1, US2 and US3 together. US1 and US2 can be built and tested on their own (choice set in
  tests), but the picker offers all three choices, so it ships only once both looks work.
- **Incremental**: each story ends with its goldens and the JVM suite green; the device checks and the
  Pixel install run once at the end.

## Requirement coverage

| Requirement | Tasks |
|-------------|-------|
| FR-001 | T002, T024, T025 |
| FR-002 | T023, T026, T034 |
| FR-003 | T012, T014, T018 |
| FR-004 | T007, T015, T029 |
| FR-005 | T019, T020, T021 |
| FR-006 | T012, T013, T019, T021 |
| FR-007 | T008, T016, T019 |
| FR-008 | T004, T005, T007, T008, T027, T035 |
| FR-009 | T006, T033 |
| FR-010 | T005, T031 |
| SC-001 | T012 |
| SC-002 | T027 |
| SC-003 | T033 |
| SC-004 | T030 |
| SC-005 | T035, T029 |
