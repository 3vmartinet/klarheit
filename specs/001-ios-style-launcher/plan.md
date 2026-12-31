# Implementation Plan: iOS-Style App Grid Launcher

**Branch**: `001-ios-style-launcher` (no git branch — repository has no VCS metadata) | **Date**: 2026-12-09 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/001-ios-style-launcher/spec.md`, plus
the technical directive "Use Jetpack Compose and modern Android development guidelines".

## Summary

Build a single-Activity, Compose-only Android home app (launcher) that reproduces
the iOS home screen: a fixed 4 × 6 icon grid plus a four-icon dock, one icon
silhouette for every app, horizontal pages with dots, iOS-style long-press
drag-and-drop with persistent gaps and folders, and durable layout across
reboots. The launcher intentionally has **no widget capability of any kind**.

Technical approach: pure Kotlin layout engine (total transitions, invariant
checked) → single immutable `HomeUiState` in one `HomeViewModel` → Compose render
of a custom 6-row `Layout` with ratio-based iOS geometry and squircle-masked
icons → `LauncherApps` as the only app source (no `QUERY_ALL_PACKAGES`) → a
versioned JSON layout snapshot in DataStore. Verification combines JVM unit
tests, Roborazzi golden images, instrumented Compose tests, Macrobenchmark, and a
static guard that proves no widget API is reachable.

## Technical Context

**Language/Version**: Kotlin 2.5.0 (K2), JDK 17 toolchain, Android Gradle Plugin
9.5.3, Gradle 9.9.3 (wrapper)

**Primary Dependencies**: Compose BOM **2026.12.00** (`compose-ui`,
`compose-foundation`, `compose-material3`, `ui-tooling-preview`), `activity-compose`
1.13.0, `lifecycle-runtime-compose`/`lifecycle-viewmodel-compose` 2.11.1,
`core-ktx` 1.19.1, `graphics-shapes` 1.1.0 (squircle), `datastore-preferences`
1.3.0, `kotlinx-serialization-json` 1.13.0, `kotlinx-coroutines-android` 1.11.0.
Deliberately excluded: Hilt, Coil, Navigation-Compose, Room, any widget library.

**Storage**: DataStore Preferences, single `layout_snapshot` key holding a
versioned JSON document ([schema](./contracts/layout-snapshot.schema.json));
excluded from auto-backup.

**Testing**: JUnit 4 + Truth (JVM engine/storage), Robolectric 4.18.1 + Roborazzi
1.81.0 (golden geometry at sdk 36), Compose `ui-test-junit4` 1.13.1 + Espresso
3.7.0 (instrumented), `benchmark-macro-junit4` 1.5.0 + Baseline Profiles.

**Target Platform**: Android 10+ (`minSdk 29`), `targetSdk 36`, `compileSdk 37`.
Phones, foldables and tablets; portrait iPhone proportions are the visual
reference and other form factors scale rather than reflow.

**Project Type**: mobile-app (single `:app` module + `:benchmark` module)

**Performance Goals**: p99 frame time ≤ 16.6 ms while swiping; page settle
≤ 300 ms; cold first frame ≤ 900 ms, warm ≤ 400 ms; zero main-thread package or
disk IO; icon cache ≤ 5% of heap.

**Constraints**: No widget APIs and no `BIND_APPWIDGET`; no `QUERY_ALL_PACKAGES`
and **no permissions at all**; no XML layouts or View-system screens; edge-to-edge
with cutout/gesture insets; fixed 4 × 6 grid in every orientation; RTL mirroring;
offline-only (no `INTERNET`).

**Scale/Scope**: ~30 Kotlin files / ~4k LOC; 24 grid cells + 4 dock slots per page;
10–500 installed apps across 1–21 pages; 1 work profile and 1 secondary user in
scope; one modal folder overlay; no settings screen beyond the role prompt.

**Resolved unknowns**: All Technical Context fields are concrete — see
[research.md](./research.md) (15 decisions with rationale and rejected
alternatives). No `NEEDS CLARIFICATION` entries remain.

## Constitution Check

*GATE: evaluated before Phase 0 and re-evaluated after Phase 1 design.*

`.specify/memory/constitution.md` contains only unfilled template placeholders
(`[PROJECT_NAME]`, `[PRINCIPLE_1_NAME]`, …) and therefore defines **no ratified
principles, sections or governance rules**. It cannot gate this plan. The
following gates are derived from the feature spec and the requester's technical
directive and are binding for this feature.

| Gate | Source | Status |
|---|---|---|
| G1 — Compose-only UI: one Activity, no XML layouts, no Fragments, no View-system screens | Requester directive | **PASS** — single `MainActivity`, all UI in composables; no `res/layout` (§ Project Structure) |
| G2 — Truly no widget support: no widget APIs, no `BIND_APPWIDGET`, no picker, pin-widget requests declined | FR-014, SC-007 | **PASS** — forbidden list in [platform contract §1](./contracts/platform-contract.md#1-declared-capabilities-manifest), CI guard `checkNoWidgetSupport` |
| G3 — Minimal platform surface: zero permissions, `LauncherApps` instead of `QUERY_ALL_PACKAGES` | Play policy + spec | **PASS** — manifest declares no `uses-permission` |
| G4 — Testable core: layout/storage logic pure and JVM-tested before UI wiring | Modern Android guidelines | **PASS (planned)** — pure `LayoutEngine` + snapshot serialiser, tests precede UI tasks in `tasks.md` |
| G5 — Performance budget: frame, settle and startup targets with measurement | SC-005/SC-006 | **PASS (planned)** — Macrobenchmark module and baseline profile in scope |
| G6 — Simplicity: smallest structure that satisfies the spec; no speculative abstraction | Governance default | **PASS** — one app module, manual DI, no navigation framework, no database |

No violations; `Complexity Tracking` is empty by design.

**Post-design re-check (after Phase 1)**: G1–G6 still pass. Design added no
dependency, permission, module or widget surface beyond what Phase 0 recorded.
No new gate failures.

## Project Structure

### Documentation (this feature)

```text
specs/001-ios-style-launcher/
├── plan.md                              # This file
├── spec.md                              # Feature specification
├── research.md                          # Phase 0: 15 decisions + rationale
├── data-model.md                        # Phase 1: runtime + persisted model
├── quickstart.md                        # Phase 1: build, run, validate
├── contracts/
│   ├── layout-snapshot.schema.json      # Persisted layout contract (v1)
│   ├── home-ui-contract.md              # Visual metrics, gestures, a11y
│   └── platform-contract.md             # Launcher/platform boundary
├── checklists/requirements.md           # Spec quality checklist
└── tasks.md                             # Phase 2 (/speckit.tasks)
```

### Source Code (repository root)

```text
klarheit/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/gradle-wrapper.properties        # Gradle 9.9.3
├── local.properties                             # sdk.dir (git-ignored)
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml              # HOME filter, zero permissions
│       │   ├── kotlin/dev/klarheit/launcher/
│       │   │   ├── KlarheitApplication.kt       # AppContainer owner
│       │   │   ├── MainActivity.kt              # edge-to-edge, role result, events
│       │   │   ├── di/AppContainer.kt
│       │   │   ├── model/                       # AppKey, ItemRef, InstalledApp
│       │   │   ├── layout/                      # pure engine: no Android imports
│       │   │   │   ├── HomeLayout.kt
│       │   │   │   ├── LayoutEngine.kt
│       │   │   │   ├── LayoutSnapshot.kt        # serialisable DTOs + mappers
│       │   │   │   └── LayoutMigration.kt
│       │   │   ├── data/
│       │   │   │   ├── InstalledAppsRepository.kt
│       │   │   │   ├── LayoutRepository.kt
│       │   │   │   └── source/LauncherAppsSource.kt
│       │   │   ├── platform/                    # role, launch, uninstall, intent routing
│       │   │   │   ├── RoleRequester.kt
│       │   │   │   └── AppLauncher.kt
│       │   │   ├── icons/IconLoader.kt + IconCache.kt
│       │   │   ├── dev/AppDiagnostics.kt       # logging + debug StrictMode
│       │   │   └── ui/
│       │   │       ├── home/ (HomeScreen, HomeViewModel, HomeUiState,
│       │   │       │          PageGrid, DockRow, PageDots, DragState, context menu)
│       │   │       ├── folder/ (FolderOverlay, FolderGrid, FolderContextMenu)
│       │   │       ├── components/ (AppIcon, SquircleShape, IconLabel)
│       │   │       ├── role/ (RoleScreen)
│       │   │       └── theme/
│       │   └── res/                             # values/themes, mipmap, strings
│       ├── test/kotlin/dev/klarheit/launcher/   # JVM: engine, storage, screenshot
│       │   └── screenshots/                     # Roborazzi goldens
│       └── androidTest/kotlin/dev/klarheit/launcher/   # Compose + Espresso
├── benchmark/
│   ├── build.gradle.kts
│   └── src/main/kotlin/.../HomeBenchmark.kt
└── scripts/check-no-widgets.sh                  # CI capability guard
```

**Structure Decision**: Single-application layout (`app/`) with package-by-feature
packages and one extra Gradle module for Macrobenchmark (a hard Android
requirement: benchmarks must not share a process with the app under test). The
module boundary that matters architecturally is inside `app/`: `layout/` and
`model/` are pure Kotlin with **no Android imports**, which is what makes the
layout contract testable on the JVM. Feature/layer Gradle modules are rejected as
unjustified for ~4k LOC; the `benchmark` module is the only addition.

## Phase 0 & Phase 1 Deliverables

| Artifact | Content |
|---|---|
| [research.md](./research.md) | 15 decisions: Compose-only shape, `LauncherApps`, ratio grid geometry, squircle masking, custom drag pipeline, pager, UDF, DataStore, icon caching, manual DI, test pyramid, widget-proofing, role request, insets/RTL, launch/uninstall |
| [data-model.md](./data-model.md) | Value types, runtime entities, seven global invariants, persisted snapshot, nine state transitions, derived projections, requirement traceability |
| [contracts/layout-snapshot.schema.json](./contracts/layout-snapshot.schema.json) | JSON Schema 2020-12 for the v1 persisted layout, including portal restrictions on cell indices and dock size |
| [contracts/home-ui-contract.md](./contracts/home-ui-contract.md) | 15 visual metrics as ratios, full gesture table, state→screen rules, accessibility contract |
| [contracts/platform-contract.md](./contracts/platform-contract.md) | Manifest, forbidden capabilities, role flow, `LauncherApps` operations and callbacks, reconciliation, pin-widget decline, launch/uninstall failures, persistence and performance contracts, test tags |
| [quickstart.md](./quickstart.md) | Prerequisites, build/test/golden commands, role setup via `adb`, six end-to-end scenarios, definition of verified |

## Delivery Order (feeds `/speckit.tasks`)

| Milestone | Content | Spec coverage |
|---|---|---|
| M0 — Bootstrap | Gradle wrapper, version catalog, manifest with HOME filter, `MainActivity` skeleton, CI guard script | FR-001 (precondition) |
| M1 — Pure core | `model/` + `layout/` engine, snapshot DTOs/serialiser/migration, invariant checks; JVM tests first | FR-002/003/009/011/012/013 |
| M2 — P1 grid | `LauncherApps` source, icon loader/cache, squircle mask, ratio grid renderer, label truncation, dock; Roborazzi goldens | US1, FR-004/005/007 |
| M3 — P2 paging | Pager, page dots, fixed dock, saved page, back handling | US2, FR-006/007 |
| M4 — Role & launch | Role screen + request flow, tap-to-launch, app info, uninstall, snackbar errors | FR-001/015/016 |
| M5 — P3 arrange | Drag pipeline, gaps, swap, cross-page drag, edit mode, folders, dock moves | US3, FR-008/009/010 |
| M6 — P4 durability | Reconciliation on install/uninstall/update/profile change, restart restore, insets/RTL/large-font polish | US4, FR-012/013/017/018 |
| M7 — Prove it | Instrumented suite, Macrobenchmark + baseline profile, widget audit, reference-device visual review | SC-001…SC-008 |

Each milestone leaves a demonstrable home screen; the milestone order is also the
task order, so a partial delivery still satisfies the P1 MVP.

## Risks & Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| AGP 9.5.3 ships built-in Kotlin support; externally applied KGP 2.5.0 may conflict | Bootstrap blocked | Verify at M0 with a one-line `:app:compileDebugKotlin`; if AGP mandates its bundled KGP, drop the external `kotlin-android` plugin and pin the Compose compiler plugin to the bundled version — catalog is the only file that changes |
| iOS metrics are estimated ratios, not measured on the requester's device | SC-002 fails visual review | All constants isolated in `IosGridMetrics`; Roborazzi goldens tuned against a physical reference iPhone before M2 is closed |
| Long-press drag competes with `HorizontalPager` swipe | Icons move when the user meant to page | Gesture arbitration: pager consumes immediate horizontal movement; drag only arms after 300 ms hold. Covered by an instrumented test in M5 |
| `graphics-shapes` corner smoothing differs subtly from iOS | Visual mismatch | Squircle radius/smoothing iterated against golden images; `RoundedCornerShape(22.37%)` retained as documented fallback |
| Robolectric 4.18.1 support for `compileSdk 37` | Golden tests cannot run | Goldens run against `sdk = 36` (installed and supported); compileSdk version does not affect rendering assertions |
| Launcher role on emulator images | App untestable end to end | Role granted with `adb shell cmd role add-role-holder`; a physical device is still required for the final visual review |
| Icon memory pressure on low-RAM devices | Jank/crash | Bounded `LruCache` (5% heap), rasterise at cell pixel size, decode off main thread |
| Users with 100+ apps across many profiles | Slow first frame | Layout snapshot read off main thread; empty fallback renders immediately; profiles reconciled incrementally |

## Complexity Tracking

> No Constitution Check violations; no additional complexity to justify.

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| — | — | — |
