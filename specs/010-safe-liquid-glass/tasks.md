---
description: "Task list for 010 Pre-Opened Liquid Glass Safe"
---

# Tasks: Pre-Opened Liquid Glass Safe

**Input**: Design documents from `/specs/010-safe-liquid-glass/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md,
contracts/safe-liquid-glass-contract.md, quickstart.md

**Tests**: Included. The spec success criteria, contract and quickstart name the tests that prove
each row. Write each test before its implementation and see it fail first. All JVM tests compile
as one unit, so a test task also adds the minimal compile stubs its test needs (new signatures
with no-op or throwing bodies, new fields with defaults). Then the existing suite still compiles
and the new test fails for the right reason.

**Organization**: Tasks are grouped by user story, so each story can be built and tested on its
own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an open task)
- **[Story]**: US1 pre-open Safe surface, US2 Liquid Glass panel, US3 Safe lifecycle preserved
- Every task includes the exact file path it edits or creates.

## Path Conventions

- Single Android module `:app`:
  - main code: `app/src/main/kotlin/dev/klarheit/launcher/`
  - JVM/Robolectric tests: `app/src/test/kotlin/dev/klarheit/launcher/`
  - connected tests: `app/src/androidTest/kotlin/dev/klarheit/launcher/`
  - goldens: `app/src/test/screenshots/`
- Environment for every run:
  - `JAVA_HOME=$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`
  - `ANDROID_SERIAL=emulator-5554` (AVD `Medium_Phone_API_37.0`)
- Every Gradle run has a hard timeout (JVM 9 min; connected 20 min for the full suite) and a
  watchdog on progress and failure lines. The Pixel is only touched by T025, the final release
  install.

---

## Phase 1: Setup

- [X] T001 Record the pre-change JVM baseline in `build/010/baseline.txt` with
  `timeout 540 ./gradlew :app:testDebugUnitTest` (watchdog, JDK 21). Note the passing test count;
  it must not drop later.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: shared wallpaper decoding and shared folder paging, used by the Safe surface and
folders without changing existing home or folder behavior.

**⚠️ CRITICAL**: US1, US2 and US3 need T002 and T003.

- [X] T002 [P] Hoist wallpaper decoding in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeBackgroundLayer.kt`
  per research.md R4: extract `rememberWallpaper(background, targetW, targetH): HoistedWallpaper`
  (the image paired with the background it was decoded for; same off-main
  `decodeForWindow`, `AppDiagnostics` failure log, null for BLACK, recomputes when background or
  target size changes) and add a `HomeBackgroundLayer(background, modifier, wallpaper)` overload
  that draws the supplied `ImageBitmap?` without decoding; the existing no-wallpaper call keeps
  measuring its own bounds and calling `rememberWallpaper`, so `BackgroundThumbnail` (defined in
  `HomeBackgroundLayer.kt`, used by
  `app/src/main/kotlin/dev/klarheit/launcher/ui/home/BackgroundPicker.kt`) needs no change and
  keeps its 72×128 dp preview and `home_background_ready` tag. Update
  `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` to measure the root window in
  pixels (`onSizeChanged`/`BoxWithConstraints`, rounded to ints ≥ 1), compute the effective
  background (`ChromeTuning.backgroundOverride ?: state.background`), decode once with
  `rememberWallpaper(effectiveBackground, windowW, windowH)` and pass the effective background and
  wallpaper to `HomeSurface`. Update
  `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeSurface.kt` to accept an optional
  `hoistedWallpaper: HoistedWallpaper?` and forward it to `HomeBackgroundLayer`: an absent parameter
  falls back to the current self-decoding behavior (existing callers and screenshot tests compile),
  while a supplied pair with a null image (`BLACK`, or decoding in progress) never starts a second
  decode. Run the existing background
  and home screenshot tests.
- [X] T003 [P] Extract `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderPager.kt`
  from `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderOverlay.kt`, threading a
  defaulted `textAlpha: Float = 1f` through `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderGrid.kt`,
  `app/src/main/kotlin/dev/klarheit/launcher/ui/components/AppIcon.kt` and
  `app/src/main/kotlin/dev/klarheit/launcher/ui/components/IconLabel.kt` (it multiplies the label
  colour and both hard-coded black shadow paths, the blurred API 31+ copy and the `Shadow`; home
  callers keep 1f so existing goldens do not change): the
  `HorizontalPager`, 3-column cell metrics (`cellWidth = maxWidth / 3`, icon edge `0.64 * cell`,
  22 dp label, plus an optional cell-size cap used by the Safe in landscape; folders pass none),
  `FolderGrid` wiring, page dots and empty-message block. Parameterize pages,
  callbacks, `launchOrigin`, `reducedMotion`, return animation, empty message/tags with an empty-message colour (`emptyColor: Color =
  MaterialTheme.colorScheme.onBackground`, multiplied by `textAlpha`), initial page, a
  test-only `textAlpha` (default 1f, applied to labels, their shadows and the empty message), an
  optional `dotsTag`
  (folders pass none, the Safe passes `safe_dots`) and
  an optional reserved page-dots row (14 dp, used by the Safe so its panel height never changes)
  so both folders and the Safe use it; keep the folder card, drag bounds and title in
  `FolderOverlay`. Run the existing folder, paging and screenshot tests to confirm identical
  folder behavior.

**Checkpoint**: existing JVM tests and goldens are green before any story work.

---

## Phase 3: User Story 1 - See the Safe surface while the unlock is still in progress (Priority: P1) 🎯 MVP

**Goal**: a triple tap pre-opens the Safe surface immediately; the locked panel shows the title
and one centered frosted lock glyph, never any Safe app data; granting reveals the contents in
the same panel; denying closes it.

**Independent Test**: `HomeViewModelSafeTest`, the behavior cases of `SafeOverlayScreenshotTest`,
and `SafeFlowTest` with a suspended fake authenticator showing `safe_panel`, `safe_title` and
`safe_locked` before the result, then revealing or closing in place.

### Tests for User Story 1

- [X] T004 [P] [US1] Update `app/src/test/kotlin/dev/klarheit/launcher/ui/home/HomeViewModelSafeTest.kt`
  for 010 contract rows S1, S2, S4–S12 and S15 (existing test names cite 008 IDs: map them with the
  contract header (008 S4 → 010 S1/S2/S7/S12, 008 S5 → 010 S4, 008 S6 → 010 S5, 008 S7 → 010 S10,
  008 S8 → 010 S8/S9, 008 S9 → 010 S13, 008 S10 → 010 A2/A4, 008 S12 → 010 S11; 008 rows with no 010
  counterpart (S1–S3, S11, S13, S14) keep their `008-S…` ID.
  Rename only mapped suffixes to `010-S…`; e.g. the 008/FR-019 put/remove test's `(… S11)` becomes `(… 008-S11)` and the
  Reset/Undo test's `(S12)` becomes `(010-S11)`) and `data-model.md` `HomeUiState.safeOpen`,
  `HomeUiState.safeRevealed`, `HomeUiState.safeUnlocking` and `HomeUiState.safeLocked` (add the
  minimal field stub in `HomeUiState.kt` only so the test compiles and fails on assertions):
  - `onSafeRequested` sets `safeOpen=true`, `safeRevealed=false`, `safeUnlocking=true` in one
    state publish; a second request while locked or revealed is ignored;
  - `Granted` and `NoLock` set `safeRevealed=true`, `safeUnlocking=false`, keeping `safeOpen=true`;
    `Denied` clears all three and leaves the layout unchanged;
  - `onCloseSafe()` and `onHomeHidden()` while locked are ignored; `onHomeHidden()` after reveal
    closes; a result outside an unlock is ignored both while `Closed` and while `Revealed` (a late
    `Denied` does not close a revealed Safe, S12);
  - launching from the Safe clears `safeOpen` and `safeRevealed`; `onReset()` while revealed clears
    `safeOpen` and `safeRevealed`; `onReset()` while locked applies the reset but keeps the Safe
    `Locked` with `safeUnlocking=true`, and the pending result then reveals the empty Safe or closes it
    (S15); put/remove, Reset/Undo
    persistence, `layoutKnown` guard and the existing 008/FR-019 and 008/SC-005 cases stay green;
  - `safeOverlayKeys()` is null while `Closed` or `Locked` (with a non-empty `layout.safe`) and equals
    `layout.safe` once revealed (S14);
  - invariants: `safeRevealed` implies `safeOpen`; locked always has `safeUnlocking=true`;
    revealed always has `safeUnlocking=false`.
- [X] T005 [US1] Create `app/src/test/kotlin/dev/klarheit/launcher/ui/safe/SafeOverlayScreenshotTest.kt`
  with the behavior cases (goldens are added in T013) for S1, S3, S4, S5, S13, S14, T1, T2, T5, A1, A3,
  A4
  and `data-model.md` §4 tags/semantics (`safe_panel`, `safe_title`, `safe_glass`, `safe_locked`,
  `safe_content`, `safe_empty`, `icon_<stableId>`):
  - setup as in production: render `HomeSurface` plus `SafeOverlay` with the Safe `Closed` on home
    page 1 (so a leaked Back shows as a page change), then switch the state to `Locked` or `Revealed`
    after the first frame, so the overlay's BackHandler registers after HomeSurface's; send Back with
    `Espresso.pressBack()` (as `EmptyAreaMenuTest` does);
  - a locked state (`safeOpen=true`, `safeRevealed=false`, `safeUnlocking=true`) with a
    non-empty `layout.safe` shows `safe_panel`, `safe_title`, `safe_glass` and `safe_locked`;
  - the locked tree has zero Safe app labels, `safe_content`, `safe_empty` or menus, no
    `icon_<stableId>` anywhere for any key in `layout.safe`, and no `icon_*` node with an ancestor
    tagged `safe_panel` (home tiles on page 1 keep their own `icon_*` tags;
    `hasAnyAncestor(hasTestTag("safe_panel"))` as in `SafeFlowTest`);
    `safe_locked` exposes content description "Safe, locked" and no text nodes (the single centered
    glyph is asserted by the goldens and pixel checks in T013, not by node count);
  - render `SafeOverlay(revealed = false, safeKeys = layout.safe)` (deliberately non-null, so the
    test fails if the locked branch reads the keys) and assert no `icon_*` node sits under
    `safe_panel`; the `HomeScreen` wiring is covered by `safeOverlayKeys()` in T004 and by T006 (S14; `IconLoader` is a final class, so no counting fake); the
    overlay node does not repeat the "Safe, locked" description;
  - `safe_title` reads exactly "Safe" and its bounds lie entirely above `safe_glass` with a gap
    of at least 8 dp; the `safe_glass` and `safe_title` bounds are identical locked vs revealed,
    including a two-page Safe (the dots row is reserved in the fixed panel height, and `safe_dots`
    exists once revealed);
  - at `w852dp-h393dp` (landscape) `safe_title` and `safe_glass` lie fully inside the window (T5);
  - while `Locked`, resize the window from 393×852 to 852×393 inside Compose (host the content in
    a `mutableStateOf(DpSize)` with `DeviceConfigurationOverride.ForcedSize` or
    `Modifier.requiredSize`; `RuntimeEnvironment.setQualifiers` does not reach a running
    composition): first assert the `safe_glass` bounds actually changed, then that `safe_locked`
    stays, the panel stays inside the window, and a later reveal still shows `safe_content`
    (rotation/resize edge case);
  - locked taps on the scrim/panel and Back do not call close, never reach the home surface (no home
    tap, app launch or page change behind the panel) and Back leaves the home page unchanged;
    revealed scrim/Back close;
  - switching `Locked` → `Closed` (the `Denied` outcome) removes `safe_panel` and leaves the home
    surface as it was (S5);
  - after reveal `safe_content` appears inside the same `safe_panel`, `safe_locked` is gone;
    an empty revealed Safe shows `safe_empty` "No apps in Safe".
- [X] T006 [P] [US1] Update `app/src/androidTest/kotlin/dev/klarheit/launcher/SafeFlowTest.kt`
  with a gated `FakeSafeAuthenticator` (a `CompletableDeferred<SafeAuth>` per call, logging
  `SAFEFLOW step=` markers) for S1–S5, S8 and S10:
  - triple tap while the authenticator is suspended: `safe_panel`, `safe_title`, `safe_locked`
    exist and no `safe_content`, `safe_empty` or Safe `icon_*` node exists;
  - a second request while suspended (call `viewModel.onSafeRequested()` on the UI thread, since
    taps now land on the scrim) triggers no second authenticator call and leaves the locked panel
    unchanged; a triple tap on the locked scrim also changes nothing;
  - release `Granted`: the same `safe_panel` stays present, `safe_locked` disappears and the
    real content appears;
  - release `Denied`: `safe_panel` disappears and the layout is unchanged;
  - release `NoLock`: the same in-place reveal as `Granted`;
  - keep the existing empty-Safe, put to Safe, menu, no-drag, launch, Reset/Undo flow working
    with gated release points.

### Implementation for User Story 1

- [X] T007 [US1] Update `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeUiState.kt` per
  `data-model.md` `HomeUiState.safeOpen`, `HomeUiState.safeRevealed`,
  `HomeUiState.safeUnlocking` and derived `HomeUiState.safeLocked`: add
  `safeRevealed: Boolean = false`, `val safeLocked get() = safeOpen && !safeRevealed` and the
  pure helper `fun HomeUiState.safeOverlayKeys(): List<AppKey>? = layout.safe.takeIf { safeRevealed }`
  (S14); update the `safeOpen` comment to mean visible (pre-opened or revealed).
- [X] T008 [US1] Implement the pre-open state machine in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeViewModel.kt`
  per the `data-model.md` "States", "Invariants" and "Transitions" for `HomeUiState.safeOpen`,
  `HomeUiState.safeRevealed` and `HomeUiState.safeUnlocking`:
  - `onSafeRequested` (same reset/edit/open/unlocking guards) sets `safeOpen=true`,
    `safeRevealed=false`, `safeUnlocking=true` and publishes once;
  - `onSafeAuthResult` only while `safeUnlocking`: `Granted`/`NoLock` set `safeOpen=true`,
    `safeRevealed=true`, `safeUnlocking=false`; `Denied` clears all three;
  - `onCloseSafe` and `onHomeHidden` close only a revealed Safe and ignore a locked one;
  - launch from `LaunchOrigin.InSafe` clears `safeOpen` and `safeRevealed`; `onReset()` clears
    `safeOpen` and `safeRevealed` when revealed, and when locked applies the reset but leaves the Safe
    flags untouched so the running prompt resolves it (S15);
  - `publish()` enforces the invariants: `safeRevealed` only with `safeOpen && layoutKnown`,
    locked implies `safeUnlocking=true`, revealed implies `safeUnlocking=false`; keep the
    existing `SAFE auth=` diagnostic log.
- [X] T009 [P] [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/safe/SafeLockedBody.kt`
  per `data-model.md` §2 "Locked placeholder" and §4 tags: a single centered frosted lock glyph drawn with Compose
  Canvas (rounded lock body and shackle, no new icon dependency), no text, no skeleton grid, no
  app data and no `IconLoader` access; tag `safe_locked` and content description
  `"Safe, locked"`; fill the fixed panel interior so the glyph is centered; a test-only
  `glyphAlpha: Float = 1f` (threaded from `SafeOverlay`) lets T013 render it hidden.
- [X] T010 [US1] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/safe/SafeOverlay.kt`
  per `data-model.md` §2, §3 ("Corner radius", "Title") and §4 tags/semantics:
  - full-screen theme-matched scrim tagged `safe_panel` (`data-model.md` §3 "Scrim"); a closing
    BackHandler when revealed and an enabled no-op BackHandler when locked; the scrim consumes all
    pointer input in both states, so locked taps do nothing and never reach the home surface;
  - centered Column: `safe_title` reading "Safe" above a fixed folder-like `safe_glass` card
    (horizontal margin 28 dp, 12 dp title gap, fixed height = 3 folder rows (iconEdge + 22 dp) +
    14 dp reserved dots row + 24 dp top/bottom padding, so the bounds do not change on reveal even
    for a multi-page Safe; the cell size is capped so title + gap + panel fit the window height in
    landscape, `data-model.md` §2);
  - signature `SafeOverlay(revealed: Boolean, safeKeys: List<AppKey>?, apps, iconLoader,
    reducedMotion, background: HomeBackground, hoistedWallpaper, onLaunch…, onLongPress, onClose,
    modifier, textAlpha = 1f, glyphAlpha = 1f)`; `background` is the effective (selected) background,
    which drives the scrim and the backdrop key
    (T005 writes this as its compile stub);
  - when `revealed` is false, render only `SafeLockedBody` and never read `safeKeys`,
    `layout.safe` or `IconLoader`, even if `safeKeys` is non-null;
  - when revealed, render `FolderPager` (T003) with its dots row reserved from
    `safeFolder(safeKeys)` with tag `safe_content`, `safe_empty` text "No apps in Safe" in the
    active palette text colour (`LabelOnDark`/`LabelOnLight`, through `FolderPager`'s `emptyColor`
    parameter from T003; today it has no colour and renders black) when empty, `dotsTag = "safe_dots"`, `LaunchOrigin.InSafe`, no drag callbacks and the same
    long-press callback;
  - a test-only `textAlpha: Float = 1f`, applied directly to `safe_title` (text and shadow) and
    passed through `FolderPager` (T003) to app labels, their shadows and `safe_empty`, so T013 can
    render the same frame with the text hidden;
  - scrim tap closes only when revealed; inner panel consumes clicks;
  - `SafeOverlay` is only composed once `safeOpen` turns true, after `HomeSurface`'s subcomposed
    BackHandler exists, so the overlay's handler is registered last and wins (HomeSurface.kt notes
    that registration order decides Back).
- [X] T011 [US1] Wire the overlay in `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt`:
  replace the Safe-mode
  `FolderOverlay(isSafe = true)` block with `SafeOverlay` when `state.safeOpen`, passing
  `revealed = state.safeRevealed`, `background` = the effective background from T002,
  `safeKeys = state.safeOverlayKeys()` (T007; never `state.layout.safe` directly), `state.apps`,
  `iconLoader`,
  `reducedMotion`, the launch callbacks, `onClose = viewModel::onCloseSafe`, and the Safe
  long-press callback that sets `menuInSafe = true` without setting `menuFolderId`. Pass the
  `HoistedWallpaper` from T002 through to `SafeOverlay` for US2. Run T004,
  T005 and T006.

**Checkpoint**: US1 works end to end: pre-open panel, hidden locked body, in-place reveal,
Denied close, and the gated connected flow are green.

---

## Phase 4: User Story 2 - Read the Safe as a Liquid Glass panel (Priority: P2)

**Goal**: the Safe panel is a translucent Liquid Glass surface over a cached frosted crop of the
wallpaper with a refraction rim, inner lens edge, brushed grain, outside shadow, light/dark
themes, and a themed "Safe" title above the panel.

**Independent Test**: `GlassBlurTest` plus the golden/pixel/contrast cases of
`SafeOverlayScreenshotTest` on `BLACK`, `IOS4` and `IOS6` in both light and dark themes.

### Tests for User Story 2

- [X] T012 [P] [US2] Create `app/src/test/kotlin/dev/klarheit/launcher/ui/safe/GlassBlurTest.kt`
  for `data-model.md` `Glass panel model.Backdrop`, `Glass panel model.Blur` and the `Glass panel
  model` backdrop cache key:
  - panel window bounds map through `ContentScale.Crop` into the correct source rectangle and
    clamp at image edges;
  - downscale target has a long edge of at most 160 px and preserves aspect ratio;
  - three-pass box blur keeps a uniform opaque image exactly uniform, preserves alpha, handles
    1×1 and small inputs without crashing, and is deterministic;
  - two `GlassBackdropKey`s differ when any part (background, image identity, window size or
    panel bounds) differs and are equal otherwise; the key has no theme field; `shouldBlur` is false when the image was decoded for another
    background or is missing (V11; plain JVM, no `ImageBitmap` needed). Also add the compile stubs
    T013 needs in `GlassBackdrop.kt` (`GlassBlurProbe`, `GlassBackdrop`, `rememberGlassBackdrop` signature and return type).
- [X] T013 [US2] Extend `app/src/test/kotlin/dev/klarheit/launcher/ui/safe/SafeOverlayScreenshotTest.kt`
  with golden and pixel cases for V1–V11, T1–T4, A2, P1 and P2 against `data-model.md`
  `Glass panel model` (`Backdrop`, `Blur`, `Dark palette`, `Light palette`, `Refraction rim`,
  `Inner edge`, `Refraction ring`, `Brushed grain`, `Shadow`, `Title`) and `data-model.md` §4:
  - capture locked and revealed goldens at 393×852 for `BLACK`, `IOS4`, `IOS6` in dark and light
    themes (`safe_<state>_<bg>_<theme>.png`);
  - image backgrounds show blurred low-frequency wallpaper behind the theme tint (panel
    interior is not flat and differs from the unblurred wallpaper); `BLACK` shows the theme
    gradient, never opaque `surfaceVariant`;
  - locked glyph: render the locked overlay twice, normally and with `glyphAlpha = 0f`; the pixels
    that differ inside `safe_glass` form one connected region whose centroid is within ±2 dp of the
    glass centre: one centred glyph, no skeleton tiles (S3, FR-002);
  - rim highlight pixels are brighter at top-left and bottom-right than top-right/bottom-left,
    in both LTR and RTL; brushed grain is deterministic between identical renders;
  - drop shadow darkens pixels outside the card and never the glass interior;
  - `safe_title` and `safe_glass` bounds are identical locked vs revealed; title is above glass
    with a gap of at least 8 dp and uses the theme text color;
  - `safe_glass` left edge is 28 dp from the window and its right edge 28 dp from the window's
    right, and `safe_title` and `safe_glass` are horizontally centred, in both LTR and RTL (T3, T4);
  - contrast is at least 4.5:1 on all three backgrounds in both themes: labels and `safe_empty`
    against the glass,
    the title against the theme-matched scrim, rendered over `HomeSurface` with a page of tiles
    whose labels fall under `safe_title`'s bounds, each using the worst-case backdrop pixel inside the
    text's bounds (render a second time with `SafeOverlay(textAlpha = 0f)` at the same bounds; brightest
    pixel in dark mode, darkest in light mode);
  - toggling `KlarheitTheme(darkTheme = …)` (the palette reads `MaterialTheme.colorScheme`) while the
    Safe is open updates tint/text without closing the panel or
    showing `safe_locked` again; revealed semantics expose the title "Safe", app labels and click
    actions (menu entries are covered in T018); reveal shows `safe_content` within 150 ms with
    animations on, and is instant (no crossfade/slide/scale) under reduced motion;
  - `safe_backdrop_ready` appears once the blurred crop is drawn on image backgrounds and is
    absent for `BLACK`; the backdrop is recomputed when the wallpaper bitmap arrives after the panel
    opens and when the background changes while open (V11): switch the selected background to
    `IOS6` while the `HoistedWallpaper` still holds the `IOS4` bitmap, assert the tag never reads
    `"IOS6:<IOS4 bitmap identity>"`, then supply the `IOS6` bitmap and `waitUntil` the tag reads
    exactly `"IOS6:${System.identityHashCode(ios6Bitmap)}"`, where `ios6Bitmap` is the `ImageBitmap`
    instance placed in `HoistedWallpaper(IOS6, ios6Bitmap)` (the old backdrop stays visible
    meanwhile, so tag presence alone proves nothing);
  - `GlassBlurProbe.lastThread` after a blur is not the main thread (P1);
  - a revealed Safe holding an `isSuspended` app renders it dimmed exactly as on the home grid, and
    the same Safe while locked has no node for it (suspended edge case; work-profile badges follow the
    same `AppIcon` path).
  Record goldens only after implementation with `recordRoborazziDebug` and inspect them by eye.

### Implementation for User Story 2

- [X] T014 [P] [US2] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/safe/GlassBackdrop.kt`
  per research.md R4 and `data-model.md` `Glass panel model.Backdrop`, `Glass panel model.Blur`
  and the backdrop cache key:
  - pure Kotlin helpers for the `ContentScale.Crop` source rectangle, downscale target (long edge
    ≤ 160 px), three-pass separable box blur (radius 6–10 px) over an ARGB `IntArray`, and the gate
    `shouldBlur(requested: HomeBackground, decodedFor: HomeBackground?, hasImage: Boolean)` that
    `rememberGlassBackdrop` must use;
  - Android bitmap adapter that crops the decoded wallpaper, scales, reads pixels, blurs and
    produces an `ImageBitmap` on the injectable `blurDispatcher` (default `Dispatchers.IO`; no
    main-thread bitmap decode/blur) and records the blur thread in
    `internal object GlassBlurProbe { @Volatile var lastThread: Thread? = null }` for tests;
  - a pure `data class GlassBackdropKey(background, imageIdentity: Int, windowW, windowH, panel:
    IntRect)` (`imageIdentity` = `System.identityHashCode` of the `ImageBitmap` instance in `HoistedWallpaper`,
    never its Android `Bitmap`; 0 when none), the only key
    of `rememberGlassBackdrop(background, hoistedWallpaper, windowSizePx, panelBounds,
    blurDispatcher: CoroutineDispatcher = Dispatchers.IO)`, where `background` (the selected one)
    fills `GlassBackdropKey.background` and the blur only runs when
    `shouldBlur(background, hoistedWallpaper?.background, hoistedWallpaper?.image != null)`;
    returning `GlassBackdrop?` where `data class GlassBackdrop(val key: GlassBackdropKey, val image:
    ImageBitmap)` carries the key it was built from, keeping the previous `GlassBackdrop` visible
    while recomputing, never keyed by theme, and returning null for `BLACK`. T012 must pass.
- [X] T015 [P] [US2] Create `app/src/main/kotlin/dev/klarheit/launcher/ui/components/LiquidGlass.kt`
  per research.md R5/R9 and `data-model.md` `Glass panel model`:
  - `GlassSpec` with dark and light palettes (tint, sheen, rim highlight/lowlight, inner edge,
    grain and scrim colors) and shared constants (36 dp corner radius, rim width
    `max(1.5 dp, 0.0045 × panel width)`, grain spacing/sizes, shadow) using `LabelOnDark` /
    `LabelOnLight` for text;
  - a Compose draw modifier: outside-only drop shadow (`Paint.setShadowLayer` + `clipOutPath`
    like `IconChrome.drawShadow`), rounded clip, blurred backdrop (or theme tint gradient when
    null), tint + vertical sheen, screen-fixed sweep refraction rim with highlights at
    225°/45° and lowlights at 315°/135° (never mirrored under RTL), 1 dp inner edge, 1.02×
    backdrop refraction ring clipped to the outer ~8 dp, deterministic brushed hairlines, and
    caches the rounded rim, inner-edge, ring paths and grain strokes in `drawWithCache` per
    size/palette so they are reused each frame;
  - theme palette chosen from `MaterialTheme.colorScheme.background.luminance() < 0.5` (the same
    source as app labels; never `isSystemInDarkTheme()` directly) without recomputing blur; no AGSL shader or new dependency.
- [X] T016 [US2] Integrate the glass surface in `app/src/main/kotlin/dev/klarheit/launcher/ui/safe/SafeOverlay.kt`,
  `app/src/main/kotlin/dev/klarheit/launcher/ui/safe/SafeLockedBody.kt` and
  `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` per `data-model.md`
  `Glass panel model.Backdrop`, `.Dark palette`, `.Light palette`, `.Title` and §2:
  - track `safe_glass` bounds and window size, compute the blurred backdrop with
    `rememberGlassBackdrop`, draw `LiquidGlass` behind the card content, and expose the
    `safe_backdrop_ready` semantics node only when the crop is ready on image backgrounds, with
    `stateDescription` built from the returned `backdrop.key.background` and
    `backdrop.key.imageIdentity`, never from the current arguments (it is absent for `BLACK`) (presentation wrapper, no interaction);
  - style `safe_title` with `headlineMedium`, the active `LabelOnDark`/`LabelOnLight` color and
    a contrasting shadow whose alpha is multiplied by `textAlpha`, 12 dp above the glass; keep it
    outside the glass card in both states;
  - tint the locked glyph from the active palette; keep `safe_title` and `safe_glass` bounds
    identical locked vs revealed;
  - reveal swaps locked content to `FolderPager` with a ≤150 ms alpha crossfade, or instantly
    when `reducedMotion`; never close/reopen or scale/slide the panel;
  - pass the effective `background` and the `HoistedWallpaper` from T002/T011 to
    `rememberGlassBackdrop(background, hoistedWallpaper, …)` without decoding twice.
  Run T012 and T013.
- [X] T017 [US2] Tune palettes and record the Safe goldens in `app/src/main/kotlin/dev/klarheit/launcher/ui/components/LiquidGlass.kt`
  and `app/src/test/screenshots/safe_*.png` per `data-model.md` `Glass panel model.Dark palette`,
  `.Light palette`, `.Scrim`, `.Refraction rim` and `.Brushed grain`: adjust translucent
  tint/grain/scrim alphas
  within the documented ranges until title and revealed labels meet the 4.5:1 contrast
  assertions in both themes while the panel stays visibly translucent; run
  `./gradlew :app:recordRoborazziDebug --tests '*SafeOverlayScreenshotTest*'` once, inspect every
  golden by eye, then run T012/T013 and `verifyRoborazziDebug`.

**Checkpoint**: US2 goldens show the finished Liquid Glass surface in both themes, and the
blur/contrast/theme tests are green.

---

## Phase 5: User Story 3 - Keep the existing Safe lifecycle intact (Priority: P3)

**Goal**: putting/removing/launching apps, paging, Reset/Undo, leaving home and folder behavior
stay exactly as before; the Safe's dedicated overlay uses the shared pager and no folder-only
branches remain.

**Independent Test**: the full gated `SafeFlowTest` (including multi-page Safe and existing
flow) plus the existing folder/swipe/golden suites stay green.

### Tests for User Story 3

- [X] T018 [P] [US3] Extend `app/src/androidTest/kotlin/dev/klarheit/launcher/SafeFlowTest.kt`
  (T006 version) for S7–S11, S13, A2, A4, FR-010 and P4:
  - a Safe with more than 9 apps pages horizontally, shows `safe_dots` (and no `dots` node with an
    ancestor tagged `safe_panel`; the home `dots` behind the scrim may exist), and long-press/launch works on a later page;
  - long-press in the revealed Safe exposes `menu_remove_from_safe` and `menu_uninstall` only,
    and a hold-move starts no drag;
  - tapping a Safe app launches with `LaunchOrigin.InSafe` and closes the panel;
  - Back and scrim tap close a revealed Safe but do not close a locked one;
  - with the authenticator suspended, move the activity to `CREATED` and back to `RESUMED`
    (`ON_STOP` while locked, S7): `safe_locked` stays, then `Granted` reveals in the same
    `safe_panel`;
  - `ON_STOP` on a revealed Safe (`moveToState(CREATED)` then `RESUMED`): `safe_panel` is gone and
    the next triple tap calls the authenticator again (S9);
  - revealed Safe, long-press an app so `icon_menu` shows, then `moveToState(CREATED)` and
    `RESUMED`: `icon_menu` and the Safe app's label are gone (T020 menu clearing, FR-010);
  - Reset/Undo Reset and empty-Safe `safe_empty` behavior remain as in 008; markers stay
    grep-able as `SAFEFLOW step=`.

### Implementation for User Story 3

- [X] T019 [US3] Refactor `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderOverlay.kt`
  to drop the `isSafe` parameter and all Safe-only branches (Safe tag/empty/no-drag/launch-origin), using the shared
  `FolderPager` from T003 while preserving folder title, rename, drag, return-bounce and
  `folder_overlay` / `folder_overlay_hidden` tags. Keep `safeFolder()` and `SAFE_FOLDER_ID` as the
  display-only builder used by `SafeOverlay`. Confirm the existing folder, swipe-paging and
  screenshot tests compile and pass unchanged.
- [X] T020 [US3] Harden Safe lifecycle wiring in `app/src/main/kotlin/dev/klarheit/launcher/ui/safe/SafeOverlay.kt`
  and `app/src/main/kotlin/dev/klarheit/launcher/ui/home/HomeScreen.kt` for S6–S12, A3–A4 and
  FR-009/FR-010: clear any open `menuInSafe`/`menuApp` when the Safe leaves the revealed state,
  ensure Back and scrim close only when revealed, keep locked taps inert, keep long-press menus
  reachable only in revealed content, and leave `SafeUnlockDriver.kt` behavior unchanged (starts
  once on `safeUnlocking` false→true, is not cancelled by `ON_STOP`, reports the result and calls
  `onHomeHidden` on `ON_STOP`). Keep the locked/pre-opened state and the panel across rotation or
  window resize (state lives in the view model; no UI-local state drops the lock), and keep the
  blurred backdrop updating if the wallpaper changes while open (T014 cache key, T002 hoisted
  wallpaper pair). Re-run T004,
  T005 and T018.

**Checkpoint**: all Safe lifecycle and folder regressions are green; US1/US2/US3 are independently
verifiable.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T021 [P] Record the full JVM suite and golden verification in `build/010/unit.txt` with
  `timeout 540 ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug` (watchdog). The test
  count must be at least T001's baseline plus the new tests; fail on any red test.
- [X] T022 [P] Audit no new permissions, libraries or persisted data in `app/src/main/AndroidManifest.xml`,
  `app/build.gradle.kts` and
  `app/src/main/kotlin/dev/klarheit/launcher/layout/LayoutSnapshot.kt` per FR-013/FR-014 and
  `data-model.md` ("no persisted data and no snapshot change"); write the result to
  `build/010/scope-check.md`.
- [X] T023 Run the full connected suite on `emulator-5554` into `build/010/connected.txt` with
  `timeout 1200 ./gradlew :app:connectedDebugAndroidTest`, watching `adb logcat -s SafeFlowTest`
  for `SAFEFLOW step=` and failure lines; all tests must pass.
- [X] T024 Run the emulator device check from quickstart.md §4 into `build/010/device-check.md`
  with per-command `timeout` caps and a watchdog (`CHECK010 step=`
  markers): install debug and set home role; test PIN (`locksettings`, always cleared by trap);
  triple tap sends the PIN prompt over the pre-opened locked glass panel with no Safe content
  readable; grant reveals in the same panel without open/scale animation; Back cancels and
  closes; screenshots over `BLACK`, `IOS4`, `IOS6` in both locked/revealed and dark/light modes;
  toggle `uimode night` while open and confirm live theme update without closing/unlocking;
  run `dumpsys gfxinfo dev.klarheit.launcher reset` before one triple-tap→PIN→reveal and require at
  most 5% janky frames for it (SC-004); `screenrecord` one triple-tap→PIN→reveal clip and check with a contact sheet that the panel is
  already present before the prompt finishes; scroll a multi-page Safe and check `dumpsys gfxinfo`
  for at most 5% janky frames (60 fps proxy, SC-004); set animator scale 0 and confirm no
  shimmer/slide/scale/crossfade;
  restore animator scale, original night mode and clear the PIN.
- [X] T025 Log to `build/010/release-install.md` leaving a clean release build on the Pixel 10 per
  quickstart.md §5 and the owner's device rule: build `./gradlew :app:assembleRelease`, check the
  installed app's signing against the release APK first (an uninstall wipes the daily layout: back up
  app data and ask before losing it), install with `ANDROID_SERIAL=57021FDCR0068L adb install -r`,
  and confirm Klarheit is still the default home app. No tests or benchmarks run on the Pixel.

---

## Dependencies & Execution Order

### Phase Dependencies

- Setup (T001) → Foundational (T002–T003) → user stories.
- US1 depends on T002/T003; US2 depends on US1 (`SafeOverlay` shell and `HomeScreen` wiring) and
  T002/T003; US3 depends on US1/US2 plus T003.
- Polish (T021–T024) comes after every story it covers. T021 and T022 can run in parallel; T023
  and T024 use the emulator sequentially. T025 runs last, after T021–T024 pass.

### Within Each User Story

- US1: tests T004–T006 (with compile stubs) → T007 → T008 → T009/T010 → T011. `SafeLockedBody`
  (T009) can be built in parallel with T007/T008 once the UI contract is fixed.
- US2: tests T012 → T013 (T013 uses T012's `GlassBackdrop.kt` stubs) → T014/T015 in parallel →
  T016 → T017.
- US3: T018 ∥ T019 → T020; both finish before Polish T023/T024 use the emulator.

### Parallel Opportunities

- T002 ∥ T003 (foundational plumbing on different files).
- T004 ∥ T006 (US1 tests on different files); T009 ∥ T008.
- T013 runs after T012, which creates every `GlassBackdrop.kt` compile stub (including
  `GlassBlurProbe`, `GlassBackdrop` and the `rememberGlassBackdrop` signature); T014 ∥ T015 (blur vs
  glass drawing).
- T018 ∥ T019 (connected test file vs `FolderOverlay.kt`); T020 after T018.
- T021 ∥ T022 (unit/golden run vs scope audit).

### Parallel Example: User Story 1

```text
T004 HomeViewModelSafeTest stub/tests  ∥  T006 gated SafeFlowTest
T009 SafeLockedBody                    ∥  T008 HomeViewModel state machine
```

### Parallel Example: User Story 2

```text
T014 GlassBackdrop  ∥  T015 LiquidGlass
```

---

## Implementation Strategy

### MVP First (User Story 1 only)

1. Complete Phase 1 (T001) and Phase 2 (T002–T003).
2. Complete Phase 3 (T004–T011): the Safe pre-opens with title and lock glyph, hides all content
   while locked, reveals in place and closes on denial.
3. Validate US1 with T004, T005 and T006; stop before starting the Liquid Glass work if needed.

### Incremental Delivery

1. Setup + Foundational → shared wallpaper decode and folder pager.
2. US1 → pre-opened locked Safe state machine and locked-body privacy; validate.
3. US2 → Liquid Glass backdrop, refraction, grain, theme palettes, title styling and goldens;
   validate.
4. US3 → folder overlay cleanup and full lifecycle regression; validate.
5. Polish → full JVM/golden, connected and emulator checks.

## Coverage

| Requirement | Tasks |
|-------------|-------|
| FR-001 | T004, T007, T008, T010, T011 |
| FR-002 | T005, T009, T010, T011, T016 |
| FR-003 | T004, T006, T008 |
| FR-004 | T005, T006, T013, T016 |
| FR-005 | T004, T006, T008 |
| FR-006 | T012, T013, T014, T015, T016, T017 |
| FR-007 | T010, T013, T015, T017 |
| FR-008 | T005, T010, T013, T016 |
| FR-009 | T005, T010, T018, T020 |
| FR-010 | T004, T006, T018, T020 |
| FR-011 | T005, T013, T018, T020 |
| FR-012 | T012, T014, T015, T016, T024 |
| FR-013 | T022 |
| FR-014 | T003, T018, T019, T022, T023 |
| FR-015 | T010, T013, T015, T016, T017 |
| SC-001 | T005, T006, T013 |
| SC-002 | T005, T006, T013 |
| SC-003 | T004, T006, T013 |
| SC-004 | T024 |
| SC-005 | T013, T017 |
| SC-006 | T006, T018, T023 |
| SC-007 | T013, T016 |
| SC-008 | T013, T017 |

### Contract Coverage

| Contract row | Tasks |
|--------------|-------|
| S1 | T004, T005, T006, T008, T010, T011 |
| S2 | T004, T006, T008 |
| S3 | T005, T006, T009, T010, T013 |
| S4 | T004, T005, T006, T008, T016 |
| S5 | T004, T005, T006, T008 |
| S6 | T004, T008, T020 |
| S7 | T004, T008, T018, T020 |
| S8 | T004, T005, T006, T020 |
| S9 | T004, T008, T018, T020 |
| S10 | T004, T006, T018, T020 |
| S11 | T004, T006, T018, T020 |
| S12 | T004, T008 |
| S13 | T005, T010, T018 |
| S14 | T004, T005, T007, T009, T010, T011 |
| S15 | T004, T008 |
| V1 | T013, T015, T016, T017, T024 |
| V2 | T012, T013, T014, T016, T017, T024 |
| V3 | T013, T015, T016, T017 |
| V4 | T013, T015, T017 |
| V5 | T013, T015, T017 |
| V6 | T005, T013, T016, T017 |
| V7 | T003, T013, T017 |
| V8 | T013, T016, T024 |
| V9 | T013, T015, T016, T024 |
| V10 | T010, T013, T015, T017 |
| V11 | T002, T012, T013, T014, T016 |
| T1 | T005, T013, T016 |
| T2 | T005, T013, T016 |
| T3 | T010, T013 |
| T4 | T013 |
| T5 | T003, T005, T010 |
| A1 | T005, T009, T010 |
| A2 | T013, T018 |
| A3 | T005, T010, T018, T020 |
| A4 | T005, T006, T018, T020 |
| P1 | T005, T006, T013, T014, T016 |
| P2 | T013, T016 |
| P3 | T015, T016, T024 |
| P4 | T006, T018, T019, T023 |

### Edge Case Coverage

| Edge case (spec.md) | Tasks |
|---------------------|-------|
| Triple tap while loading/read-only ignored | T004, T008 |
| Second triple tap while locked/unlocking ignored | T004, T006, T008 |
| Prompt dismissed with Back → Denied closes panel | T004, T006, T008, T024 |
| Taps on locked panel/scrim do nothing | T005, T010, T018, T020 |
| No screen lock → pre-open reveals immediately | T004, T006 |
| Theme switch while open updates without closing/unlocking | T013, T016, T024 |
| Wallpaper changes while open updates backdrop | T002, T012, T013, T014, T020 |
| Rotation/resize preserves pre-opened locked state and result | T005, T008, T020 |
| Empty Safe shows "No apps in Safe" in glass | T005, T010, T013, T018 |
| Multi-page Safe reveal keeps identical glass bounds (dots row reserved) | T005, T010, T013, T016 |
| Suspended/work-profile dimming and badges only after reveal | T010, T013 |

## Notes

- No git repository: nothing is committed.
- Emulator first: if `emulator-5554` disappears, boot AVD `Medium_Phone_API_37.0` again before
  rerunning connected checks.
- Do not modify the 008 contract; the 010 contract header maps the 008 rows it amends (S4–S10, S12).

## Phase 7: Convergence

- [X] T026 Bring Safe scrolling and reveal to at most 5% janky frames on the emulator in `app/src/main/kotlin/dev/klarheit/launcher/ui/folder/FolderPager.kt` and `build/010/jank010.py` per FR-012 and SC-004 (partial): remove the 5–7 janky frames of the first swipe after the reveal (the neighbour page's icons load during that swipe; start their loading once the Safe is revealed); measure the reveal over a window long enough to be meaningful (for example, several triple tap → reveal cycles summed, not 4 frames); record before/after numbers against the plain-home baseline in `build/010/device-check.md`
- [X] T027 Record the shared-pager change in `specs/010-safe-liquid-glass/research.md` (amendment) and confirm folders are unaffected per plan: shared `FolderPager` (T003/T019) (unrequested): `FolderPager` now keeps its neighbour page composed (`beyondViewportPageCount = 1`), so folder pages compose one page ahead; check the folder tests and goldens still pass and note the memory and composition cost for a full folder
