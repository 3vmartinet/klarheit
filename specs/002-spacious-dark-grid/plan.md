# Implementation Plan: Spacious Black Home Grid

**Branch**: `002-spacious-dark-grid` (no git branch — repository has no VCS metadata) | **Date**: 2026-12-10 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/002-spacious-dark-grid/spec.md` (including Session 2026-12-10 clarifications)

## Summary

Update the unreleased launcher's home grid from 4 × 6 to **4 × 4** (16 cells per
page), keep the four-slot dock outside grid page capacity while populating it on
initial setup with **telephone, SMS, web browser, and music player** (preferring
user defaults, then matching installed apps, then next available installed
apps), allow app and folder names on the home grid to wrap to **two centred
lines** with reserved vertical clearance, and make the home surface **pure black
with pure white names** in both system themes (while keeping the open folder
popup, dialogs, menus, and role screen on `MaterialTheme`).

Technical approach: `ROWS` changes from `6` to `4` in `CellIndex.kt` (`COLUMNS`
stays `4`, `PAGE_CELLS = 16`), driving page capacity, packing, hit testing,
validation bounds, and `MoveIconDialog`. `IosGridMetrics` keeps the existing
4-column horizontal geometry (`columnPitch = 84.9 pt`, `iconEdge = 60.3 pt` at
`393 × 852`) and derives `rowPitch` (`159.5 pt`, +87.9% vs 001) from the
vertical band above the dots and dock, adding `density` and `fontScale` so
two-line labels keep `>= 4 dp` clearance even at `200%` font scale and in short
landscape windows. `IconLabel` adds a two-line centred mode with reserved
height for home-grid `AppIcon` and `FolderIcon` while keeping 1-line defaults
for `FolderOverlay`. Fixed `HomeBlack`/`HomeLabel` tokens replace theme colours
on `HomeSurface`, grid labels, edit-mode `"Done"`, and `PageDots`;
`MainActivity` forces light system-bar icons while the home grid is shown (and
uses `SystemBarStyle.auto` on `RoleScreen`). A new `DockAppResolver` platform
helper resolves the 4 initial dock categories into `preferredDock` for
`LayoutEngine.initialise` without introducing Android dependencies into the
pure `layout` package. Because the app is unreleased, no 4 × 6 → 4 × 4
migration is required (`LayoutSnapshot.CURRENT_VERSION` stays `1`).

## Technical Context

**Language/Version**: Kotlin 2.5.0 (K2), JDK 21 for the test toolchain
(Robolectric API 36 refuses JDK 17), Android Gradle Plugin 9.5.3, Gradle 9.9.3
(wrapper). Production bytecode stays on JVM 17.

**Primary Dependencies**: Compose BOM **2026.12.00** (`compose-ui`,
`compose-foundation`, `compose-material3`), `activity-compose` 1.13.0,
`lifecycle-*` 2.11.1, `core-ktx` 1.19.1, `graphics-shapes` 1.1.0 (squircle),
`datastore-preferences` 1.3.0, `kotlinx-serialization-json` 1.13.0. **No new
dependencies.** Widget libraries remain deliberately excluded.

**Storage**: DataStore Preferences, single `layout_snapshot` key holding the
version-1 JSON document with 16-cell pages (`0..15`). No v1 → v2 migration
needed (unreleased app).

**Testing**: JUnit 4 + Truth (pure engine, dock initialisation, metrics,
contrast), Robolectric 4.18.1 + Roborazzi 1.81.0 (goldens at sdk 36, four
reference sizes, `fontScale = 2.0`, long names), Compose `ui-test-junit4` +
Espresso (instrumented paging, drag, accessible move), `benchmark-macro-junit4`
1.5.0 (unchanged performance gates).

**Target Platform**: Android 10+ (`minSdk 29`), `targetSdk` 36, `compileSdk` 37
(`compileSdkMinor = 1`). Phones, foldables and tablets; portrait is the visual
reference; landscape keeps the same 4 × 4 shape and shrinks vertically via
`iconCap`.

**Project Type**: mobile-app (single `:app` module + `:benchmark` module)

**Performance Goals**: unchanged from 001 — p99 frame time ≤ 16.6 ms while
swiping, page settle ≤ 300 ms, cold first frame ≤ 900 ms, warm ≤ 400 ms, icon
cache ≤ 5 % of heap.

**Constraints**: fixed 4 × 4 in every orientation; 16 cells per page; four-slot
dock excluded from page capacity and defaulting to telephone, SMS, web browser,
and music player; pure black home surface and pure white home labels in both
themes; open folder popup, dialogs, menus, and role screen keep `MaterialTheme`;
no new permissions (`<queries>` intents only for dock default discovery), no
widget surface, no wallpaper/bitmap background; all existing gestures and
accessibility behaviour keep working.

**Scale/Scope**: ~4 k LOC; 16 grid cells + 4 dock slots per page; 10–500
installed apps across 1–32 pages; one folder overlay; references: 393 × 852,
412 × 915, 360 × 800 and 800 × 1280.

**Resolved unknowns**: none — every Technical Context field is concrete. All
geometry, dock-default resolution, and colour rules are derived in
[research.md](./research.md) and fixed in
[contracts/home-grid-contract.md](./contracts/home-grid-contract.md) and
[contracts/dock-defaults-contract.md](./contracts/dock-defaults-contract.md).

## Constitution Check

*GATE: evaluated before Phase 0 and re-evaluated after Phase 1 design.*

`.specify/memory/constitution.md` still contains only unfilled template
placeholders (`[PROJECT_NAME]`, `[PRINCIPLE_1_NAME]`, …), so it ratifies no
principles or governance rules and cannot gate this plan. The gates below are
derived from the feature spec and the existing 001 architecture and are binding
for this feature.

| Gate | Source | Status |
|---|---|---|
| G1 — One source of truth for the grid: `COLUMNS`/`ROWS`/`PAGE_CELLS` drive engine, UI, hit testing, move dialog and persistence bounds | FR-001, FR-012, FR-014 | **PASS** — no second hard-coded 4 × 4; `HomePage` error bounds interpolate `PAGE_CELLS - 1` |
| G2 — Pure, testable core: layout packing and dock slot filling stay free of Android/Compose types and are JVM-tested | Existing architecture, FR-003 | **PASS (planned)** — `DockAppResolver` resolves `preferredDock` in platform layer; `LayoutEngine.initialise` remains pure Kotlin |
| G3 — Minimal platform surface: no new dependency, permission or widget API | FR-003, 001 platform contract | **PASS** — only existing Compose/DataStore/Role/PackageManager APIs and `<queries>` intent filters (`checkNoWidgetSupport` stays green) |
| G4 — Visual contract pinned by tests: every metric, colour and label rule has an automated check or golden | SC-001…SC-006 | **PASS (planned)** — metrics test, contrast test, goldens with long names & `fontScale = 2.0`, pixel checks in quickstart |
| G5 — Persistence integrity: 16-cell layouts store and restore with 0 loss, duplication, or reordering | FR-014, SC-007 | **PASS (planned)** — 100-app round-trip + out-of-range (`>= 16`) rejection verified in `LayoutSnapshotTest` |
| G6 — No performance regression: existing frame, settle and startup budgets hold | 001 plan, SC-008 | **PASS (planned)** — same composition structure, fewer cells per page; benchmark suite re-run |

No violations; `Complexity Tracking` is empty by design.

**Post-design re-check (after Phase 1)**: G1–G6 still pass. Phase 1 added only
`DockAppResolver` (behind the existing `platform/` boundary) and manifest
`<queries>` intent declarations (no permissions, no dependencies, no new modules
or screens).

## Project Structure

### Documentation (this feature)

```text
specs/002-spacious-dark-grid/
├── plan.md                              # This file
├── spec.md                              # Feature specification (clarified)
├── research.md                          # Phase 0: decisions D0–D11 + rejected alternatives
├── data-model.md                        # Phase 1: runtime + persisted model, dock defaults
├── quickstart.md                        # Phase 1: run and validate V1–V8
├── contracts/
│   ├── home-grid-contract.md            # Metrics M1–M18, colours, label rules
│   └── dock-defaults-contract.md        # Telephone/SMS/Browser/Music dock resolution
├── checklists/requirements.md           # Spec quality checklist
└── tasks.md                             # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

```text
klarheit/
├── app/src/main/AndroidManifest.xml     # <queries> intents for dial/sms/browser/music
├── app/src/main/kotlin/dev/klarheit/launcher/
│   ├── layout/
│   │   ├── CellIndex.kt                 # COLUMNS = 4, ROWS 6→4, PAGE_CELLS 24→16
│   │   ├── HomeLayout.kt                # bounds/errors interpolate PAGE_CELLS
│   │   └── LayoutEngine.kt              # initialise(installed, preferredDock)
│   ├── platform/
│   │   └── DockAppResolver.kt           # default/fallback resolution for 4 dock slots
│   ├── di/AppContainer.kt               # wire DockAppResolver
│   ├── ui/components/
│   │   ├── IosGridMetrics.kt            # 4×4 rowPitch, iconCap, density + fontScale
│   │   ├── IconLabel.kt                 # optional 2 lines, centred, reserved height, sp=px/density, useShadow
│   │   ├── AppIcon.kt                   # label colour, maxLines/minLines & labelUseShadow params
│   │   └── FolderIcon.kt                # grid label colour, 2-line & labelUseShadow params; dock showLabel=false fix
│   ├── ui/home/
│   │   ├── HomeViewModel.kt             # pass preferredDock on first-launch initialise
│   │   ├── HomeSurface.kt               # HomeBlack background, fontScale, HomeLabel "Done"
│   │   ├── PageDots.kt                  # fixed white dots, width-safe spacing
│   │   └── PageGrid.kt                  # 4×4 doc, pass 2-line/HomeLabel on grid, showLabel=false in dock
│   ├── ui/theme/Color.kt                # HomeBlack #000000, HomeLabel #FFFFFF
│   └── MainActivity.kt                  # SystemBarStyle.dark on home / auto on RoleScreen; pass dockAppResolver
├── app/src/main/res/values/colors.xml   # launcher_background → #000000
├── app/src/test/kotlin/...              # metrics, pack, dock resolver, snapshot, contrast, goldens
└── app/src/androidTest/kotlin/...       # paging, drag, accessible move
```

**Structure Decision**: keep the single-`app`-module architecture from 001. The
grid change is concentrated in `CellIndex` (`ROWS = 4`, `PAGE_CELLS = 16`),
`IosGridMetrics` (vertical spacing + `fontScale`/`density` cap),
`IconLabel`/`AppIcon`/`FolderIcon` (2-line white home labels vs 1-line folder
overlay), `HomeSurface`/`PageDots`/`MainActivity` (pure black/white home surface
and light system bars), and `DockAppResolver` + `LayoutEngine.initialise`
(initial dock category defaults). No new module, package, permission, or
dependency is justified.

## Complexity Tracking

> **Fill ONLY if Constitution Check has violations that must be justified**

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| — | — | — |
