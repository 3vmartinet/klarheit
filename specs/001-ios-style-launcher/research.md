# Phase 0 Research: iOS-Style App Grid Launcher

**Feature**: `001-ios-style-launcher` | **Date**: 2026-12-09

All Technical Context unknowns are resolved below. Version numbers were verified
against Google Maven / Maven Central on 2026-12-09; the plan pins them in a
Gradle version catalog so upgrades are a single-file change.

---

## R1. UI toolkit and app shape

- **Decision**: One `Activity` whose entire UI is Jetpack Compose (Material 3 for
  typography, menus and dialogs only). No XML layout files, no Fragments, no
  `RecyclerView`, no View-based home screen, no `AppWidgetHost`.
- **Rationale**: The grid is a bespoke, pixel-controlled layout with live drag
  feedback. Compose gives a single declarative state source, and the user
  explicitly requested Compose. Material 3 supplies accessible menu/dialog
  primitives so we only hand-build what must match iOS.
- **Alternatives considered**: View system with `GridLayout` + custom `ViewGroup`
  (rejected: two UI paradigms, harder state tests, no composable drag preview);
  Compose Multiplatform (unnecessary — Android-only product).

## R2. Installed-app discovery and change tracking

- **Decision**: Use `LauncherApps` as the only source of installed apps:
  `getProfiles()` → `getActivityList(null, user)` → `LauncherActivityInfo`, plus
  `registerCallback(LauncherApps.Callback)` for package add/remove/change and
  suspend events. Do **not** declare `QUERY_ALL_PACKAGES`.
- **Rationale**: `LauncherApps` is the API designed for launchers: it enumerates
  launchable activities across profiles server-side, so no broad package
  visibility is needed (its reference documents no `QUERY_ALL_PACKAGES`
  requirement for `getActivityList`), it covers work profiles and secondary
  users, and it delivers change callbacks that `PackageManager` cannot deliver
  across profiles. `QUERY_ALL_PACKAGES` is a Play-restricted permission and is
  unnecessary here. Because the app holds the HOME role at runtime, its access to
  launcher data is the supported default, not an incidental loophole.
- **Filtering rule**: `getActivityList` also returns *synthesized* app-details
  activities for packages with no launcher activity. Keep an entry only when
  `PackageManager.getLaunchIntentForPackage(packageName)` resolves, so libraries
  and settings-only packages never get a home screen icon.
- **Alternatives considered**: `PackageManager.queryIntentActivities`
  (rejected: incomplete across profiles, needs visibility widening);
  `LauncherApps.getShortcuts` (not needed — we do not render shortcuts).
- **Source**: `android.content.pm.LauncherApps` reference (fetched 2026-12-09).

## R3. Grid geometry: from iPhone measurements to ratios

- **Decision**: A custom Compose `Layout` renders a fixed 4 × 6 grid of
  `pitch`-sized cells, not `LazyVerticalGrid`, and never scrolls. Geometry is
  derived from ratios of the safe drawing area, not from hard-coded dp:

  | Quantity | Rule (portrait, phone) | Reference value on a 393 × 852 pt iPhone |
  |---|---|---|
  | Side margin | `0.068 × gridWidth` | ≈ 26.7 pt |
  | Column pitch | `(gridWidth − 2 × sideMargin) / 4` | ≈ 84.9 pt |
  | Icon edge | `0.71 × pitch` | ≈ 60 pt |
  | Row pitch | equals column pitch | ≈ 85 pt |
  | Label | 1 line, ≤ 2 lines of cell height, `0.17 × pitch` text | ≈ 11 pt |
  | Dock | 4 cells, same icon edge, pinned to bottom inset + `0.02 × height` | dock icons at y ≈ 745 |
  | Page dots | centred `0.045 × height` above dock top | — |

  Rows are top-aligned: the first row starts at `safeTop + 0.055 × gridHeight`.
  Remaining vertical space falls below row 6 (iOS leaves the gap above the dock).
- **Rationale**: A ratio model reproduces the iOS look on every phone aspect
  ratio without switching to an iPad-like or landscape layout (spec FR-002), and
  keeps spacing proportional on tablets/foldables. Ratios come from measuring
  current iPhone home screens; `SC-002` requires visual verification against a
  reference screenshot, so the constants live in one `IosGridMetrics` object and
  are tuned by golden tests, never scattered through composables.
- **Alternatives considered**: fixed dp (rejected: breaks across densities and
  aspect ratios); `LazyVerticalGrid` (rejected: adds scroll semantics and
  item recycling we must suppress, and cannot express the exact top-anchored
  6-row geometry); weight-based Rows (rejected: no single place to tune).

## R4. iOS squircle icon mask

- **Decision**: Mask every icon with an iOS-style continuous-corner squircle
  built from `androidx.graphics:graphics-shapes` 1.1.0:
  `RoundedPolygon` square → `CornerRounding(radius = 0.2237 × size, smoothing = 0.6f)`
  → `RoundedPolygonShape`, cached per pixel size, applied via
  `Modifier.graphicsLayer { shape = …; clip = true }`.
- **Rationale**: `0.2237` is iOS's published icon corner-radius ratio and
  `smoothing` produces the continuous (superellipse-like) corner that a plain
  `RoundedCornerShape` cannot. The library is the supported androidx path and
  caches polygon maths. Masking at draw time keeps icons crisp at any density
  and avoids bitmap post-processing.
- **Alternatives considered**: `RoundedCornerShape(22%)` (rejected: visibly
  differs from iOS at large icon sizes); hand-rolled `Path` superellipse
  (rejected: duplicate of the library, harder to cache correctly);
  pre-rounding bitmaps (rejected: memory and quality cost).
- **Adaptive icons**: draw the full-bleed `AdaptiveIconDrawable` into the square
  and clip it, so system-shaped launcher icons are re-shaped to a squircle
  instead of being double-masked with their own inset background.

## R5. Drag-and-drop implementation

- **Decision**: Hand-written gesture pipeline: `Modifier.pointerInput` +
  `detectDragGesturesAfterLongPress`, a single `HomeDragState` hoisted to the
  screen, `onGloballyPositioned` cell bounds registered in a `CellBoundsRegistry`,
  hit-testing in screen coordinates, a floating drag ghost drawn in an overlay
  `Box`, edge dwell auto-paging, and `HapticFeedbackType.LongPress` on pickup.
  Gesture timing: hold 300 ms arms the drag; if the pointer moves > 8 dp while
  still down, drag starts and the context menu never opens; releasing without
  movement opens the context menu (satisfies FR-008 and FR-015 together, as iOS
  does).
- **Rationale**: Compose's `dragAndDropSource`/`dragAndDropTarget` are built for
  cross-app, ClipData-style transfer; they cannot express an in-grid ghost that
  follows the finger across pager pages, do not expose per-cell hover bounds, and
  route through the platform drag shadow. A local gesture + hit-test model is
  deterministic, testable in Compose UI tests, and gives full control of the
  iOS-style insertion preview.
- **Alternatives considered**: framework DnD (rejected above); `detectDragGestures`
  without long-press (rejected: conflicts with horizontal pager swipes);
  `LazyList` reorder libraries (wrong abstraction for a fixed grid).
- **Page interaction**: horizontal drag is only claimed after the long-press
  threshold, so `HorizontalPager` keeps swipe-to-page behaviour when the user
  moves immediately.

## R6. Paging and page indicator

- **Decision**: `androidx.compose.foundation.pager.HorizontalPager` (stable in
  the pinned BOM) with `pageCount = max(1, layout.pages.size)`; dock and page
  dots are siblings *outside* the pager, so they stay fixed (FR-007). Dots are a
  row of `Canvas` circles; the current dot is filled with on-surface colour.
  Swiping past the last page triggers the iOS-style rubber-band overscroll but
  never creates a page. Pages are added only by layout growth.
- **Rationale**: Pager provides item recycling, prefetch and fling physics for
  free; keeping the dock outside means zero cross-fade or offset bugs.
- **Alternatives considered**: manual `AnchoredDraggable` pager (rejected:
  re-implements physics); `HorizontalPager` with the dock inside each page
  (rejected: duplicates state and breaks the fixed-dock requirement).

## R7. Architecture and state management

- **Decision**: Unidirectional data flow with one `HomeViewModel` owning a single
  immutable `HomeUiState` (`StateFlow`), plus a `FolderViewModel`-free folder
  overlay driven by the same state (`openFolderId`), so closing a folder restores
  the exact page. Effects (launch app, uninstall, show role prompt) are modelled
  as one-shot `HomeEvent`s consumed by the Activity. Current page and open folder
  id go into `SavedStateHandle`; drag state is UI-only and never persisted.
- **Rationale**: A home screen is one screen with modal overlays; splitting it
  across many ViewModels would add synchronisation bugs. Single state makes
  "100% of apps appear exactly once" (SC-003) checkable in one assertion.
- **Alternatives considered**: per-page ViewModels (rejected: page count changes
  dynamically); Navigation-Compose for folders (rejected: folder open must not
  change the back stack or the launcher's task, and the iOS folder animation is
  an overlay, not a destination).

## R8. Persistence

- **Decision**: `androidx.datastore:datastore-preferences` 1.3.0 storing a single
  key whose value is a versioned JSON document
  (`kotlinx.serialization` 1.13.0, `ignoreUnknownKeys = true`, explicit
  `version` field). Writes are whole-snapshot, serialised through a
  `Mutex`, and applied atomically. A migration chain
  `v1 → v2 → …` runs on read; unreadable or newer-than-supported data falls back
  to a deterministic layout rebuilt from installed apps (never crash, never
  wipe silently without logging).
- **Rationale**: The layout is one small document (≤ 40 KB for hundreds of apps),
  always read whole and written whole; that is exactly DataStore's model. Room
  would add a schema, DAO and migration surface for data we never query
  relationally. DataStore is offline, atomic, and survives process death.
- **Alternatives considered**: Room (rejected: relational queries unused, more
  migration surface); `SharedPreferences` (rejected: no atomicity guarantee,
  blocking IO); plain file (rejected: manual atomicity and corruption handling).
- **Backup**: exclude the layout key from auto-backup — icon identities are
  device-specific.

## R9. Icon loading and caching

- **Decision**: `IconLoader` resolves `LauncherActivityInfo.getBadgedIcon(density)`
  off the main thread, rasterises to an `ImageBitmap` at the icon's exact pixel
  size (≤ 192 px), and caches in an `LruCache` keyed by
  `appKey + ApplicationInfo.lastUpdateTime + density + profile`. Expose as
  `Flow`/`produceState` with a neutral placeholder while loading. Cache size
  `≈ 0.05 × maxMemory`.
- **Rationale**: Icons are the only heavy asset on the home screen. A purpose-built
  cache gives exact control over invalidation on package update (FR `SC-003`
  edge case) and profile badging, with no extra dependency.
- **Alternatives considered**: Coil 3.7.0 (rejected: still needs a custom
  `Fetcher` for `LauncherActivityInfo`, its memory cache would duplicate ours,
  and squircle masking happens at draw time anyway); loading in composition
  (rejected: main-thread IO jank).

## R10. Dependency injection

- **Decision**: Manual constructor injection through an `AppContainer` created in
  `KlarheitApplication`, with ViewModels built by a `viewModelFactory` DSL.
- **Rationale**: Six or so collaborators and one feature; Hilt would add KSP,
  annotation processing, generated code and build time for no runtime benefit.
  Manual injection keeps the graph readable and unit tests trivial.
- **Alternatives considered**: Hilt 2.61 (rejected: build complexity out of
  proportion to graph size); Koin (rejected: service-locator indirection).

## R11. Testing strategy

- **Decision**:
  | Layer | Tooling | What it proves |
  |---|---|---|
  | Pure layout/domain engine | JUnit 4 + Truth on the JVM, no Android | FR-003/009/011/013, folder rules, appending, compaction, invariants |
  | Persistence | JUnit 4 + `kotlinx-serialization` round-trip, migration tests | FR-012, SC-004 |
  | Visual geometry & masking | Robolectric 4.18.1 + Roborazzi 1.81.0 golden images on a Pixel-7 profile | FR-002/004/005, SC-001/SC-002 |
  | Interactions | `ui-test-junit4` 1.13.1 + Espresso 3.7.0 on emulator/device | FR-006/007/008/010/015/016, SC-008 |
  | Performance | Macrobenchmark 1.5.0 + Baseline Profiles | SC-005, SC-006 |
  | Capability audit | CI grep guard over sources and manifest | FR-014, SC-007 |
- **Rationale**: Geometry and layout maths are pure functions, so the highest-value
  tests run on the JVM in milliseconds; only true interaction and frame timing
  need a device. Golden images are the only credible way to prove "looks exactly
  like iOS".
- **Alternatives considered**: Paparazzi (rejected: less active, weaker Compose
  support than Roborazzi); purely instrumented suite (rejected: slow, flaky,
  poor failure messages).

## R12. Proving "no widget support"

- **Decision**: Do not use `AppWidgetHost`, `AppWidgetManager`,
  `AppWidgetProviderInfo`, do not declare `BIND_APPWIDGET`, and do not handle
  `LauncherApps.ACTION_CONFIRM_PIN_APPWIDGET` (the request is explicitly
  declined and ignored). Add a CI guard that fails the build if any forbidden
  symbol or permission appears in `app/src` or the manifest.
- **Rationale**: FR-014 is a negative capability and cannot be proven by a UI
  test alone; a static guard plus the runtime decline path makes SC-007
  mechanical. Ignoring the pin-widget request matters because a default launcher
  *receives* that intent — leaving it unhandled inside a launcher activity would
  crash.
- **Alternatives considered**: lint-only (rejected: no built-in check for these
  symbols); manual review checklist (rejected: not enforceable).

## R13. Default-home role and first run

- **Decision**: Manifest `MainActivity` declares `ACTION_MAIN` +
  `CATEGORY_HOME` + `CATEGORY_DEFAULT` with
  `launchMode="singleTask"`, `stateNotNeeded="true"`, `excludeFromRecents="true"`,
  `clearTaskOnLaunch="true"`. On first launch, if
  `RoleManager.isRoleHeld(ROLE_HOME)` is false, show a Compose explanation screen
  with one button that launches `RoleManager.createRequestRoleIntent(ROLE_HOME)`;
  re-check in `onStart`. API 29 is the floor because `RoleManager` provides the
  only supported, non-deprecated way to request the home role.
- **Rationale**: Without the role the app is not a launcher; every behaviour
  under test depends on it. `minSdk 29` also matches `LauncherApps` multi-profile
  behaviour we rely on.
- **Alternatives considered**: `ACTION_CHANGE_DEFAULT` with
  `CATEGORY_HOME` (deprecated in favour of roles); guiding users to Settings
  manually (worse UX, still offered as a fallback link).

## R14. Edge-to-edge, insets, RTL

- **Decision**: `enableEdgeToEdge()` in the Activity; the whole grid is laid out
  inside `WindowInsets.safeDrawing` with `displayCutout()` padding, and the dock
  adds `navigationBars` + `ime`-independent bottom inset. In RTL locales the grid
  fill order and pager direction mirror (`LayoutDirection.Rtl`), matching iOS.
  In landscape/tablet, the same 4 × 6 counts are kept and the whole grid is
  centred with letterbox margins rather than reflowed.
- **Rationale**: FR-002 and FR-017 require fixed counts and unobscured content;
  Android 16+ enforces edge-to-edge for `targetSdk 36`, so insets are mandatory.
- **Alternatives considered**: reflowing row/column counts per orientation
  (rejected by spec); hiding system bars (rejected: launcher must coexist with
  system navigation).

## R15. Launch, app info, uninstall, errors

- **Decision**: Launch via `LauncherApps.startMainActivity(component, user,
  sourceBounds, opts)`; app info via `startAppDetailsActivity`; uninstall via
  `Intent(ACTION_DELETE, Uri "package:…")` with `Intent.FLAG_ACTIVITY_NEW_TASK`
  and `MediaStore.EXTRA_FINISH_ON_COMPLETION` not set. Failures
  (`SecurityException`, `IllegalStateException` for locked profiles,
  `ActivityNotFoundException`) surface as a snackbar; the launcher never throws
  out of a tap. Suspended apps render a subdued icon and a snackbar on tap.
- **Rationale**: `LauncherApps` handles cross-profile launch correctly and gives
  the system the icon bounds for its launch animation; direct `startActivity`
  fails across profiles.
- **Alternatives considered**: `Intent.makeMainActivity` (rejected: cross-profile
  failure); `ACTION_UNINSTALL_PACKAGE` (deprecated).

## Open follow-ups for `/speckit.tasks`

1. Confirm exact grid ratios against a physical reference iPhone and update the
   Roborazzi goldens (R3 values are the starting point).
2. Decide whether app shortcuts appear in the long-press menu — currently out of
   scope; the menu is App info / Uninstall / Edit Home Screen.
3. Folder internal grid is 3 × 3 with its own dots; folder paging beyond 9 apps
   is in scope but should be the last P3 task.
