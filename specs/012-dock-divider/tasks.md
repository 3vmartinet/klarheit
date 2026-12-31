---

description: "Task list for 012 Transparent Dock with Glass Divider"
---

# Tasks: Transparent Dock with Glass Divider

**Input**: Design documents from `/specs/012-dock-divider/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/dock-divider-contract.md, quickstart.md

**Tests**: Requested. The spec's independent tests, the success criteria and the contract (V/G/I/P rows)
are pinned by JVM geometry tests, Robolectric pixel tests, Roborazzi goldens, the existing connected
suite and scripted emulator checks (research R6, quickstart).

**Organization**: Tasks are grouped by user story so each story can be implemented and tested on its
own increment.

**Standing rules for every run** (contract P3): hard `timeout` on each Gradle/adb run, grep-able
progress markers, a watchdog firing at ~2–3× the expected duration, logs under `build/012/`,
`JAVA_HOME` = JBR 21 for unit tests, device checks on the headless emulator (`emulator-5554`,
`-gpu host -no-window`) only; the Pixel receives only the final release install (T030).

**Reference captures** (used by T006, T013, T017): a "background-only capture" is `HomeBackgroundLayer(<same background>)`
rendered alone, `fillMaxSize()`, under the same `@Config` qualifiers, after waiting for `home_background_ready`
(HomeSurface draws that same layer full size outside its inset padding, so decode and crop match). A "DockRow
without DockDivider" reference is the same direct stack minus the `DockDivider` call. Because `createComposeRule`
allows one `setContent` per test, either capture the reference in its own test or switch the two trees with a
test-local `mutableStateOf` inside one `setContent`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (US1–US4)

## Path Conventions

- Main code: `app/src/main/kotlin/dev/klarheit/launcher/`
- JVM/Robolectric tests: `app/src/test/kotlin/dev/klarheit/launcher/`
- Goldens: `app/src/test/screenshots/`

---

## Phase 1: Setup (baselines before any code change)

**Purpose**: Capture the pre-feature state that the scope check and SC-006 compare against.

- [X] T001 Create `build/012/` and copy the pre-change `app/src/main/AndroidManifest.xml`, `app/build.gradle.kts` and the layout/DataStore key files (`grep -rn "preferencesKey\|stringPreferencesKey\|intPreferencesKey\|SCHEMA_VERSION\|schemaVersion" app/src/main/kotlin > build/012/keys-before.txt`) into `build/012/before/`, plus `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` and `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt` for T019 (contract I1–I2, I4, quickstart §5)
- [X] T002 Build the pre-feature release APK, install it on the headless emulator, and run five home-paging jank passes with the 011 pattern (`build/011/jank011.py` copied to `build/012/jank012.py`, hard timeout per pass, `JANK run=` markers); record the baseline median janky-frame % in `build/012/baseline.txt` (SC-006, contract P2)
- [X] T003 [P] Run the current JVM suite once with JBR 21 (`timeout 720 ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug > build/012/before-unit.txt`) to confirm a green starting point and note any known flaky test

**Checkpoint**: Baselines recorded; code changes can start.

---

## Phase 2: Foundational (divider geometry)

**Purpose**: The two derived metrics every story's drawing and tests depend on.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T004 Write failing divider geometry tests in `app/src/test/kotlin/dev/klarheit/launcher/ui/IosGridMetricsTest.kt`: at 393 × 852 `dockDividerY == (dotsBottom + dockIconTop) / 2` (≈ 735.87) and `dockInsetBottomY == dockIconTop + 0.5 × iconEdge` (≈ 782.30); across 360 × 740, 393 × 852, 411 × 870, 411 × 923, 800 × 1280, 852 × 393, 915 × 393 at font scales 1 / 1.3 / 2: `dotsBottom < dockDividerY < dockIconTop`, `dockIconTop < dockInsetBottomY < dockIconTop + iconEdge`, `dockInsetBottomY ≤ gridHeight`, and `dockDividerY + 2.5 dp < dockIconTop` (data-model.md §1 invariants, contract G1–G2, SC-002)
- [X] T005 Add `dockDividerY` and `dockInsetBottomY` to `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt` as defined in data-model.md §1 (`IosGridMetrics.dockDividerY`, `IosGridMetrics.dockInsetBottomY`), leaving `dotsGap`, `dockIconTop`, `dotsBottom`, `iconEdge` and all hit-test functions untouched; T004 passes (contract G1)

**Checkpoint**: Geometry available; US1–US3 can proceed.

---

## Phase 3: User Story 1 - Transparent dock without a glass panel (Priority: P1) 🎯 MVP

**Goal**: The glass shelf, lip, bottom line, reflections and nav-bar extension are gone; the dock
background is fully transparent.

**Independent Test**: Over `BLACK` with an empty and a full dock, every dock-band pixel outside the
divider/shadow band is the untouched background; no reflection under icons; over `IOS6` the area below
`dockInsetBottomY` equals a background-only render.

### Tests for User Story 1

- [X] T006 [P] [US1] Create `app/src/test/kotlin/dev/klarheit/launcher/ui/DockDividerTest.kt` (Robolectric, 393 × 852 dp, xhdpi, deterministic capture) with HomeSurface transparency tests: empty dock over `BLACK` → every pixel from `dockInsetBottomY` to the last row is pure black, also with a 48 dp bottom navigation-bar inset (inset passed as `HomeSurface(safeInsets = WindowInsets(bottom = 48.dp))` (parameter added by T008); the inset is proven applied by the `dock_N` node bounds matching `IosGridMetrics` for the 393 × 804 dp inset-reduced grid) (no fill, no lip, no bottom line); full dock over `BLACK` → slot-gap pixels below the shadow and pixels at each icon's lower corners clear of label glyphs are pure black (no reflection); over `IOS6` with an empty dock (after waiting for `home_background_ready`) → pixels from row `ceil(dockInsetBottomY)` down equal a background-only reference capture; `dock_shelf` tag absent (contract V1, V2, I5; SC-001)

### Implementation for User Story 1

- [X] T007 [US1] Delete `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockShelf.kt` (surface, back highlight, lip, bottom line, `Reflection`, `rememberDockIcon`, `drawReflection`, `bottomExtensionPx`) (research R1, contract I6, FR-001, FR-009)
- [X] T008 [US1] In `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` add a last, defaulted parameter `safeInsets: WindowInsets = WindowInsets.safeDrawing.union(WindowInsets.displayCutout)` (KDoc: test hook, production callers never pass it; Kotlin allows no visibility modifier on a parameter) and use it for the existing `windowInsetsPadding`; remove the `DockShelf(...)` call, the `shelfHeightPx` state, the `.onSizeChanged` modifier and the `bottomExtensionPx` expression, and drop imports that become unused; keep the dock `Box`/`DockRow` block and its z-order unchanged (research R4, FR-002, FR-006)
- [X] T009 [US1] Remove `shelfBackY`, `shelfFrontY`, `shelfLipHeight`, `shelfBackInset` and `reflectionHeight` and update the KDoc ("S1–S8 shelf" → 012 divider geometry) in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IosGridMetrics.kt`; delete the old `shelf geometry follows S1 to S6…` test and the `dockIconTop + shelfFrontY + shelfLipHeight ≤ gridHeight` assertion in `app/src/test/kotlin/dev/klarheit/launcher/ui/IosGridMetricsTest.kt`, keeping `dockIconTop + dockSlotHeight ≤ gridHeight` (research R5, contract G3, FR-009)
- [X] T010 [P] [US1] Remove from `app/src/main/baseline-prof.txt` the `IosGridMetrics` shelf getters (`getReflectionHeight`, `getShelfBackInset`, `getShelfBackY`, `getShelfFrontY`, `getShelfLipHeight`, currently around lines 13746–13751), every `dev/klarheit/launcher/ui/home/DockShelfKt*` line (≈13766–13785) and every `dev/klarheit/launcher/ui/home/Reflection*` line (≈14142–14149), matching by those exact class prefixes; keep `kotlin/jvm/internal/Reflection*` lines (FR-009)
- [X] T031 [US1] Keep the test sources compiling once `DockShelf` is gone, in `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt` and `app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt`: remove the `DockShelf` import and usage; change the `dock_shelf` `assertExists()` calls to `assertDoesNotExist()`; rewrite `dockShelfReachesTheBottomUnderTheNavigationBar` (renamed `dockHasNoBottomEdgeUnderTheNavigationBar`) to stack only `DockRow` in the fake 48 dp padded surface with the state switched to an empty dock on `BLACK` (the `extension` toggle is removed), asserting the bottom rows are pure black and the `dock_N` bounds equal those expected from `IosGridMetrics(393 dp, 804 dp)` (852 − 48) at xhdpi (research R6, contract I5, I6; runs after T007–T009)
- [X] T011 [P] [US1] Update the comment "on the shelf" → "in the dock" in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` and the 005/008 shelf comments in `HomeSurface.kt` (research R5)

**Checkpoint**: Dock is transparent with no shelf; test sources compile (T031) and T006 transparency tests pass (divider tests come with US2).

---

## Phase 4: User Story 2 - Full-width glass divider above the dock (Priority: P1)

**Goal**: A 2.5 dp glass border (1.5 dp white highlight over a 1 dp black seam) at `dockDividerY`,
spanning the physical window width, including under side navigation bars and display cutouts.

**Independent Test**: The divider row has highlight pixels at every window column `0 … width−1`
(including inset columns in landscape), identical in LTR/RTL, strictly between dots and icon tops.

### Tests for User Story 2

- [X] T032 [US2] Create the compile stub `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockDivider.kt`: `DockDividerSpec` constants and `@Composable fun DockDivider(metrics: IosGridMetrics, modifier: Modifier = Modifier)` drawing an empty `Canvas` tagged `dock_divider`, so T012/T013/T017 compile and fail on pixels rather than on compilation (T014 fills it in)
- [X] T012 [P] [US2] Add divider pixel tests to `app/src/test/kotlin/dev/klarheit/launcher/ui/DockDividerTest.kt`: direct `DockDivider` over a uniform mid-gray box → every column at the divider row is brighter than gray, pixels at x = 0 and x = width − 1 are highlight, border band by fixed rows: rows `[0, 1.5 dp)` brighter than gray, rows `[1.5 dp, 2.5 dp)` equal to `Black α 0.32` composited over gray within ±2/255, and no row at or below 2.5 dp brighter than gray (stays valid after T018 adds the shadow); same result in RTL; `dock_divider` tag exists on HomeSurface with an empty dock, a full dock and a folder in the dock (contract V3, V6, I6; SC-002)
- [X] T013 [P] [US2] Add the physical-edge test to `app/src/test/kotlin/dev/klarheit/launcher/ui/DockDividerTest.kt`: HomeSurface in a landscape window (852 × 393 dp) with left/right safe-area insets (48 dp side navigation bar on one side, 32 dp display cutout on the other, in LTR and RTL; insets passed as `HomeSurface(safeInsets = WindowInsets(left = 48.dp, right = 32.dp))` (parameter added by T008); the insets are proven applied by the `dock_N` node bounds matching `IosGridMetrics` for the inset-reduced grid width) over the `IOS6` wallpaper (after `home_background_ready`), compared with a background-only capture of the same landscape window and insets (empty dock, no dock layer) → every window column `0 … windowWidth − 1` of the divider's top row (including x = 0, x = windowWidth − 1 and the inset columns) is strictly brighter than the reference, in LTR and RTL, and the `dock_N` node bounds equal the bounds expected from `IosGridMetrics` for the inset-reduced grid (icons keep their safe-area layout) (clarification 2026-12-30, FR-003, contract V3/G4, SC-002)

### Implementation for User Story 2

- [X] T014 [US2] Complete `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockDivider.kt` (stub from T032) with `DockDividerSpec` (highlight 1.5 dp, `White α 0.65 → 0.28`; seam 1 dp, `Black α 0.32`; shadow stops `Black α 0.30` / `0.10 at 45%` / `Transparent`, all within the data-model.md §2 tunable ranges) and `@Composable fun DockDivider(metrics: IosGridMetrics, modifier: Modifier = Modifier)`: one `Canvas`, `fillMaxWidth()`, height `dockInsetBottomY − dockDividerY` (data-model.md §1 `IosGridMetrics.dockDividerY`, `IosGridMetrics.dockInsetBottomY`), drawing layers 1–2 (highlight + seam) full width from y = 0; applies `Modifier.testTag("dock_divider")` to its Canvas; no pointer input, no theme colors, no `saveLayer` (research R3, contract V3, V6, I3, P1, FR-004)
- [X] T015 [US2] Wire `DockDivider` into `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` where `DockShelf` was (after the background, before the dock `Box`/`DockRow`): `.align(Alignment.TopStart)`, `.offset { IntOffset(0, metrics.dockDividerY.roundToInt()) }`, use T008's `safeInsets` parameter for the divider widening, with the widening `Modifier.layout` exactly as research R4 spells it (measure with `minWidth = maxWidth = c.maxWidth + l + r`, report `layout(c.maxWidth, p.height)`, `p.place(-l, 0)` — never `placeRelative` and never report the widened width; `l`/`r` from `safeInsets.getLeft/getRight(density, layoutDirection)`); the `dock_divider` tag is applied inside `DockDivider` by T014 (research R4, clarification 2026-12-30, contract G4, FR-003)
- [X] T016 [US2] Update `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt` and `app/src/test/kotlin/dev/klarheit/launcher/ui/ResponsiveLayoutScreenshotTest.kt`: add `onNodeWithTag("dock_divider").assertExists()` next to the T031 `dock_shelf` `assertDoesNotExist()` checks; add `DockDivider` to the `dockHasNoBottomEdgeUnderTheNavigationBar` stack (as HomeSurface does) and keep its bottom-rows-black and unchanged-bounds assertions; keep the `dock_full_393x852`, `dock_empty_slot_393x852`, `dock_folder_393x852`, `dock_rtl_393x852`, `dock_under_navbar_393x852` names (research R6, contract I6)

**Checkpoint**: Divider visible full width to physical edges; T012, T013 and T016 checks pass (shadow assertions come with US3).

---

## Phase 5: User Story 3 - Negative elevation: recessed dock pane (Priority: P2)

**Goal**: An inner shadow under the seam, strongest at the top and fading monotonically to fully
transparent at the dock icons' vertical middle, drawn behind icons and labels.

**Independent Test**: Over uniform mid-gray, a pixel column is unchanged above the divider, darker
right below the seam, monotonically lighter with depth and exactly gray (±1/255) from
`dockInsetBottomY` down.

### Tests for User Story 3

- [X] T017 [P] [US3] Add inner-shadow pixel tests to `app/src/test/kotlin/dev/klarheit/launcher/ui/DockDividerTest.kt`: direct `DockDivider` on mid-gray → pixels above `dockDividerY` exactly gray; first row below the seam strictly darker than gray; scanning from the first row below the seam (2.5 dp), luminance is non-decreasing with depth down to `dockInsetBottomY`, allowing at most 1/255 drop between neighbouring rows for gradient dithering (or using the mean over a band of columns); gray within ±1/255 from pixel row `ceil(dockInsetBottomY)` down (Canvas top and height are rounded); on the landscape inset window of T013 (same `IOS6` backdrop and background-only reference; not `BLACK`) the first row below the seam is strictly darker than the reference at x = 0 and x = windowWidth − 1; a full `DockRow` composed over the same backdrop with and without `DockDivider` behind it has identical pixels at sampled opaque icon-interior and label-glyph points (shadow never over opaque icon/label pixels; transparent icon areas may show the shadow) (contract V4, V5; FR-005; SC-003)

### Implementation for User Story 3

- [X] T018 [US3] Add layer 3 (inner shadow) to `DockDivider` in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/DockDivider.kt`: one `drawRect` full Canvas width from 2.5 dp to the Canvas bottom with `Brush.verticalGradient` stops from `DockDividerSpec` (data-model.md §2 layer 3); nothing drawn above y = 0 (research R3, contract V4, FR-005)

**Checkpoint**: Full visual contract V1–V6 pinned by JVM pixel tests.

---

## Phase 6: User Story 4 - Dock behavior and scope unchanged (Priority: P3)

**Goal**: Dock geometry, interactions and app scope are unchanged; goldens updated.

**Independent Test**: Existing dock geometry, interaction and connected tests pass unchanged; the
scope check finds no manifest, Gradle, key or schema change.

- [X] T019 [US4] Confirm `DockRow` and the hit-test functions (`dockSlotAt`, `isInDock`) are byte-for-byte unchanged by diffing `app/src/main/kotlin/dev/klarheit/launcher/ui/home/PageGrid.kt` (code, excluding the T011 comment) and `IosGridMetrics.kt` hit-test functions against `build/012/before/`; log to `build/012/scope-check.md` (contract I1–I2, FR-006)
- [X] T020 [US4] Record the goldens once with `timeout 240 ./gradlew :app:recordRoborazziDebug > build/012/record.txt`, inspect the five `dock_*` goldens in `app/src/test/screenshots/` by eye (transparent dock, full-width divider, top inner shadow, no shelf/lip/reflection), and check that every other changed golden differs only at or below `dockDividerY` (diff script under `build/012/`) (research R6, SC-005)
- [X] T021 [US4] Run the full JVM suite with JBR 21: `timeout 720 ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug > build/012/unit.txt` with a watchdog; all `IosGridMetricsTest`, `DockDividerTest`, screenshot and existing tests green (SC-004, SC-005)
- [X] T022 [US4] Run the connected suite on the headless emulator with device data backed up/restored by `scripts/device-data-guard.sh`: `timeout 1200 ./gradlew :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true > build/012/connected.txt`, grep `TEST step=` markers; `TapLaunchTest`, `DragInteractionTest`, `FolderDragOutTest`, `SafeFlowTest` and the rest pass unchanged (contract I1–I3, SC-004)
- [X] T023 [US4] Scope check into `build/012/scope-check.md`: diff `AndroidManifest.xml`, `app/build.gradle.kts` and the key/schema grep against `build/012/before/`, run `timeout 300 ./gradlew :app:checkNoWidgetSupport`, and confirm no `dock_shelf`, `DockShelf` or shelf metric remains anywhere under `app/src` (contract I4, I6; FR-008, FR-009; SC-005)

**Checkpoint**: Behavior and scope verified.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T024 Build the release APK (`app/build/outputs/apk/release/app-release.apk`) and install it on the headless emulator, holding the home role (quickstart §3); log to `build/012/device-check.md`
- [X] T025 Scripted emulator visual check (adb only, screenshots under `build/012/shots/`) over `BLACK`, `IOS6`, `IOS4` in light and dark mode: portrait full dock, empty dock, folder + empty slot, landscape 852 × 393 at 200% font, RTL, gesture and 3-button navigation — including the 3-button side navigation bar in landscape with divider and shadow reaching both physical edges; sample pixels to confirm transparency, full-width divider and shadow fading by icon mid-height; record in `build/012/device-check.md` (quickstart §3, FR-002–FR-005, FR-007)
- [X] T026 Run five home-paging jank passes on the new release build with `build/012/jank012.py` and compare the median with `build/012/baseline.txt`; pass if ≤ +1 percentage point; log to `build/012/device-check.md` (SC-006, contract P2)
- [X] T027 [P] Confirm `DockDivider.kt` does no icon/bitmap loading, `saveLayer` or per-frame allocation beyond the cached brushes (code review against contract P1) and note it in `build/012/device-check.md`
- [X] T028 [P] Re-read spec.md acceptance scenarios US1–US4 and the contract rows, tick each with the test/golden/device check that pins it in `build/012/device-check.md`
- [X] T029 Restore the emulator's home role/data as before the checks with `scripts/device-data-guard.sh` and stop only the emulator processes started for this feature; log to `build/012/device-check.md`
- [X] T030 Final step: build the release APK, install it on the Pixel via the Pi (`ssh val@192.168.50.1`, signer check first, `adb install -r`, no tests or benchmarks on the Pixel), confirm Klarheit is still the default home app; record in `build/012/release-install.md` (quickstart §6)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: first; T002 needs the pre-change code, so it must finish before T007.
- **Foundational (Phase 2)**: after Setup; blocks all stories.
- **US1 (Phase 3)**: after Phase 2; T031 runs right after T007–T009 so the test sources compile; T006's
  bottom-inset case needs T008's `safeInsets` parameter, so T008 precedes running T006.
- **US2 stub**: T032 precedes T012/T013 (and T017) so the suite keeps compiling.
- **US2 (Phase 4)**: after Phase 2; T015 edits `HomeSurface.kt` after T008 (same file), so run US1 first.
- **US3 (Phase 5)**: after T014 (extends `DockDivider.kt`).
- **US4 (Phase 6)**: after US1–US3 (goldens and suites need the final drawing).
- **Polish (Phase 7)**: after US4; T030 is always last.

### Within Each User Story

- Tests are written first and must fail before implementation (T006, T012, T013, T017); T013's
  shadow-in-inset assertion lives in T017 because the shadow arrives with T018.
- `DockDividerTest.kt` is one file: T006 creates it, T012/T013/T017 append, so they run sequentially
  in practice even though they are independent of implementation files.

### Parallel Opportunities

- T003 with T001/T002 (JVM vs emulator).
- T006 with T007–T009 authoring; T010 and T011 with each other and with T009.
- T012/T013 test authoring after T032, alongside T014.
- T027 and T028 alongside T025/T026.

## Parallel Example: User Story 1

```text
Task: "T010 Remove DockShelf entries from app/src/main/baseline-prof.txt"
Task: "T011 Update shelf comments in PageGrid.kt / HomeSurface.kt"
```

## Implementation Strategy

### MVP First (User Story 1)

1. Phases 1–2 (baselines, geometry).
2. Phase 3: transparent dock with the shelf removed; validate T006.

### Incremental Delivery

1. US1 → transparent dock (MVP).
2. US2 → full-width glass divider to the physical edges.
3. US3 → inner shadow (negative elevation).
4. US4 → goldens, full suites, connected tests, scope check.
5. Polish → emulator visuals, performance, final Pixel release install.

## Phase 8: Convergence

- [X] T033 Extend `build/012/dc012.py` to cover the rest of T025's matrix on the emulator (release build): portrait full dock, empty dock, folder + empty slot in the dock, and RTL (app locale `ar`), with gesture navigation in landscape too; on each image background also sample a column below the seam to confirm the shadow is gone (backdrop matches a no-dock reference row within tolerance) by the dock icons' vertical middle; log results to `build/012/device-check.md` per T025 (partial)
- [X] T034 Align the "one `Canvas`" wording in `specs/012-dock-divider/data-model.md` §2, `contracts/dock-divider-contract.md` G4/P1 and `research.md` R3/R4 with the implementation (one draw-only `Spacer` with `drawWithCache`, the primitive `Canvas` is built on), with an "Amended 2026-12-30" note per plan: DockDivider drawing (contradicts)
- [X] T035 Rename the shelf-named tests `dockShelfFull`, `dockShelfWithEmptySlot`, `dockShelfWithFolder`, `dockShelfRtl` in `app/src/test/kotlin/dev/klarheit/launcher/ui/HomeGridScreenshotTest.kt` to `dock*` names (golden file names unchanged) per FR-009 (unrequested)

## Phase 9: Convergence

- [X] T036 Re-run T029's emulator restore after the T033 run (uninstall `dev.klarheit.testpad1`–`4`, `dev.klarheit.launcher.test` and `dev.klarheit.launcher`, HOME role back to `com.google.android.apps.nexuslauncher`, stop only the emulator-5554 process started for this feature) and append the re-run to `build/012/device-check.md` per T029 (contradicts)
- [X] T037 Add a JVM test in `app/src/test/kotlin/dev/klarheit/launcher/ui/DockDividerTest.kt`: full dock over iOS 6 (393 × 852), compared with the background-only reference, pixel-equal in the slot-gap columns from `dockInsetBottomY` to the icon bottoms and in every row below the labels per spec US1 acceptance scenario 2 (partial)
- [X] T038 Extend the landscape side-inset test in `app/src/test/kotlin/dev/klarheit/launcher/ui/DockDividerTest.kt` to the fixed-row band check across the whole window width (row above the divider unchanged, highlight rows lighter, seam rows darker, no row below the 2.5 dp band lighter than the reference) per SC-002 (partial)
- [X] T039 Make `build/012/golden_diff.py` compute `dockDividerY` per golden size and fail when a changed golden's first changed row is above it, then re-run it into `build/012/golden-diff.txt` per T020 (partial)

## Phase 10: Convergence

- [X] T040 Reword US2 acceptance scenario 2 and the "Bright wallpaper or light mode" edge case in `specs/012-dock-divider/spec.md` so the dark seam is required visible only where the backdrop is lighter than black (Black α 0.32 composites to black on the Black background; the highlight carries visibility there), with a dated clarification entry per FR-004 (contradicts)
- [X] T041 Add a JVM seam check over the bright iOS 4 wallpaper in `app/src/test/kotlin/dev/klarheit/launcher/ui/DockDividerTest.kt` (portrait 393 × 852, HomeSurface vs background-only reference: highlight rows lighter, seam rows darker across the full width) per US2 acceptance scenario 2 (partial)
- [X] T042 Update the T028 trace in `build/012/device-check.md`: US1-2 → `fullDockOverIos6LeavesTheWallpaperBetweenAndBelowTheIcons` (plus the empty-dock test), US2-2 → the new iOS 4 seam test plus the landscape fixed-row test per T028 (partial)

## Phase 11: Convergence

- [X] T043 Re-run the connected suite on the headless emulator wrapped in `scripts/device-data-guard.sh backup` / `restore` as T022 requires, log the guard output and the per-suite results to `build/012/connected-guarded.txt`, note in `build/012/device-check.md` that the androidTest sources emit no `TEST step=` markers (results come from the per-test XML), then restore and stop the emulator per T029 (partial)
