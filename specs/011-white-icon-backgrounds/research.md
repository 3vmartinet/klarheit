# Research: White Icon Backgrounds

Phase 0 for [plan.md](./plan.md). The Technical Context had no open unknowns; each decision below
was checked against the current code (`icons/`, `data/SettingsRepository.kt`,
`ui/components/AppIcon.kt`, `ui/home/DockShelf.kt`, `ui/components/FolderIcon.kt`).

> **Amended 2026-12-19 (analyze-and-fix)**: R2's rule is per side (≥ 90% each) instead of 80% overall;
> R3 un-blends edges from white with no chroma limit; R5 adds a test seam, a default and keys on
> `cacheKeyPart`; R6 drops the placeholder only for edited icons; R7 names the menu-state changes; R8
> moves the restart check to a host script and makes SC-002/SC-003/SC-004 measurable.

## R1. Where the choice is stored

- **Decision**: New `IconBackground` enum (`ORIGINAL`, `TRANSPARENT`, `DARK`), stored as its name under
  `icon_background` in the existing `settings` Preferences DataStore. `SettingsRepository` exposes
  `iconBackground: Flow<IconBackground>` (unknown or missing value → `ORIGINAL`, IO errors → `ORIGINAL`
  as for the background) and `setIconBackground`. `HomeViewModel` observes it into
  `HomeUiState.iconBackground`; `onIconBackgroundChosen` applies in memory first, then persists, and a
  failed write keeps the in-memory choice for the session.
- **Rationale**: Identical to the home background (005), so persistence across restarts and reboots
  (FR-008, SC-005) and Reset's behavior (layout only, edge case) come for free.
- **Alternatives**: A field in the saved layout: rejected, it would bump the layout schema and Reset
  would touch it. A separate DataStore: no benefit.

## R2. What counts as white

- **Decision**: A pixel is *near-white* when it is opaque (alpha ≥ 230), its perceived luminance
  (0.299 R + 0.587 G + 0.114 B) is ≥ 0.90, and its chroma (max − min channel) is ≤ 24/255. An icon
  has a *white background* when, on each of its four sides separately, at least 90% of the
  outer-silhouette samples are near-white. The samples are the ones `samplePlateColor` already takes
  (for every row and column, the first opaque pixel inside the rim from each edge, on the composed
  full-bleed tile), grouped by the side they were scanned from. *(Amended 2026-12-19: was 80% of all
  samples, which let a white tile crossed by a colored band through the middle pass.)*
- **Rationale**: #FFFFFF and #F5F5F5 pass; light yellow #FFF9C4 (chroma 59) and light gray #D0D0D0
  (luminance 0.82) do not, matching the spec's edge cases. The per-side share rejects backgrounds
  that are only partly white: a band across the middle makes the left and right sides fail, and a
  gradient or a band along one edge makes that side fail, so they stay unchanged (FR-003). Sampling the composed tile covers adaptive icons (white background layer) and older
  icons (the launcher's sampled white plate plus a built-in white shape) with one rule.
- **Alternatives**: Inspecting only the adaptive background layer: misses older icons whose white is
  built into the artwork, which the owner asked to replace. A pure #FFFFFF test: misses off-white.

## R3. Replacing the white region

- **Decision**: For a white-background icon, flood-fill (4-connected) from every tile-border pixel
  over near-white pixels. Filled pixels become the dark color (`DARK`) or fully transparent
  (`TRANSPARENT`). Only non-near-white pixels next to the filled region (within 2 px) are
  *un-blended from white*, against the local logo color `L` sampled 2–3 px further from the fill:
  coverage `a = |c − W| / |L − W|` (W = white, distance in RGB, clamped to 0..1); pixels with
  `a ≥ 0.98` are solid logo and stay unchanged. For the others the true color is `L`;
  `TRANSPARENT` draws `L` with alpha `a`, `DARK` composites `L` at `a` over the dark color. A
  half-white, half-red edge pixel (255,128,128) next to red becomes red at 50%, while a solid pastel
  logo pixel equals its own `L` and is untouched, so no pale fringe and no faded logo. Near-white
  pixels the fill did not reach are never un-blended. *(Amended 2026-12-19: coverage measured against
  white alone faded solid pastel logos and divided by zero on enclosed white.)* *(Amended 2026-12-20, owner feedback:)* the
  enclosed near-white areas (4-connected) of at least 0.05% of the tile are filled too, so holes and
  inner white shapes take the dark color or turn clear; smaller specks are glints and are kept. When
  the probe 3 px away does not find a logo color stronger than the edge pixel (a thin tip of the
  logo), `L` is the most saturated logo pixel within 3 px. The editor returns whether it changed the icon.
- **Known limitation**: an older icon whose white shape carries a baked-in gray drop shadow keeps
  that shape: the shadow ring (luminance < 0.90) separates it from the outer white (spec edge case).
- **Rationale**: Edge-connected fill is exactly "the white connected to the icon's outer edge" from
  the clarification, and it works for full-tile white, a white circle or rounded square on a launcher
  plate, and transparent padding (already painted with the white plate). It runs on a ~150–190 px
  bitmap: about 30k pixels, a few milliseconds on `Dispatchers.IO`.
- **Alternatives**: Replacing every near-white pixel: would also erase white inside logos. A color
  matrix or blend mode at draw time: cannot tell edge-connected white from white inside the logo.

## R4. The system dark color

- **Decision**: `rememberIconStyle` reads the color from resources, keyed on the configuration:
  Android 14+ (API 34) `android.R.color.system_background_dark`; Android 12–13 (API 31–33)
  `android.R.color.system_neutral1_900`; Android 10–11 the existing `#1C1C1E`
  (`FullBleedIconRenderer.DARK_NEUTRAL_PLATE`). The same color is used in light and dark mode.  Both
  constants are public in the SDK 36 `android.jar` (checked 2026-12-19).
- **Rationale**: These are the system's own dark-theme background tokens; on a Pixel they follow the
  wallpaper (Material You). A wallpaper color change on Android 12+ applies a new theme overlay,
  which restarts the activity (asset-path changes cannot be declared in `configChanges`), so the
  color is re-read and the icon cache key changes (FR-004). The quickstart verifies this on the
  emulator; if the activity is not recreated, `WallpaperManager.OnColorsChangedListener` is added.
- **Alternatives**: `dynamicDarkColorScheme(context).background`: the same tone, but the launcher's own
  theme is not dynamic and mixing schemes is confusing. A fixed color: rejected by the owner.

## R5. Cache and surfaces

- **Decision**: `IconStyle(background, darkArgb)` with `cacheKeyPart` = `""` for `ORIGINAL`,
  `"t"` for `TRANSPARENT`, `"d<argb>"` for `DARK`. `IconLoader.load/cached(app, size, style)` appends
  the effective part (`""` for suspended apps, else `cacheKeyPart`) to today's key, so "Original" keys and pixels are unchanged and stay cached for an instant revert
  (FR-009, SC-003). Suspended apps always use `ORIGINAL` (edge case). The style comes from a
  `LocalIconStyle` (default `ORIGINAL`, so composables rendered without `HomeScreen`, as in most
  tests, behave as today) provided once in `HomeScreen`, so `AppIcon` (home pages, folders, the Safe's
  `FolderPager`, `DragGhost`) and `DockShelf`'s reflection all follow it (FR-007). `produceState` is
  keyed on `cacheKeyPart`, not the whole style, so a palette change does not reload "Original" icons;
  a choice change re-renders every visible icon (SC-002). The cache stores, with each bitmap, whether
  the editor changed it (`edited`).
- **Test seam**: `IconLoader` gets an `IconSource` (app → `Drawable?`), defaulting to `LauncherApps`.
  Under Robolectric `LauncherApps` returns no activities, so today's goldens show letter placeholders;
  tests pass an `IconSource` of synthetic drawables so the real renderer and editor run.
- **Finding**: Folder icons (`FolderIcon`) draw a 3×3 preview of per-app placeholder colors, not the
  artwork, so they have no white background to change; FR-007 therefore excludes them.
- **Effective key**: composables key `produceState` on the effective part, `""` for suspended apps and
  `cacheKeyPart` otherwise, so suspending or unsuspending an app under a non-Original choice reloads it.
- **Returned value**: `load`/`cached` return `LoadedIcon(bitmap, edited)` instead of `ImageBitmap`;
  `AppIcon` uses `.bitmap` for drawing, `averageColor` and `IconRimToneDetector`, and the dock's
  `Reflection.AppTile` carries `edited`. `IconSource` is a defaulted trailing constructor parameter, so
  the ~25 test sites using `IconLoader(context)` keep compiling.
- **No white flash at launch**: `HomeUiState.iconBackground` is `null` until the first DataStore
  emission (a view model built without a `SettingsRepository`, as in tests, starts at `ORIGINAL`); `HomeScreen` provides `LocalIconStyle = null` meanwhile and `AppIcon`/`DockShelf` load
  nothing (placeholders only) until it is known, so a saved choice is never first rendered as
  Original (FR-008). `LocalIconStyle`'s default (no provider, as in tests) stays `ORIGINAL`.
- **Alternatives**: Post-processing at draw time in each composable: repeats per frame and per
  surface. Clearing the whole cache on change: loses the instant revert.

## R6. Transparent tiles: gloss, rim and shadow

- **Decision**: When the loaded bitmap was changed by the editor (`edited`), `AppIcon` does not paint
  the per-app placeholder color under it, and the dock reflection does not either; so the surface behind
  (home background, dock shelf, folder or Safe glass) shows through transparent areas. `GlossyOverlay`
  is still drawn (loaded, not suspended). `IconRimToneDetector` skips pixels with alpha < 128 and falls
  back to the light rim when no edge sample is opaque, so transparent tiles keep the white edge
  highlight (FR-005). The drop shadow is drawn with `clipOutPath`, so nothing darkens the inside of a
  transparent tile. For `DARK`, the edge becomes dark, so the detector picks the light rim instead of
  the dark rim used on white tiles.
- **Rationale**: Unedited icons keep the placeholder under them under every choice, so an adaptive icon
  whose background layer is partly transparent looks exactly as today (FR-006) and "Original" stays
  pixel-identical (SC-003). *(Amended 2026-12-19: was "whenever the style is not `ORIGINAL`", which
  would have changed such non-white icons.)*

## R7. Picker

- **Decision**: `EmptyAreaMenu` gets an "Icon Backgrounds" item (tag `menu_icon_backgrounds`) right
  after "Background". It opens `IconBackgroundPicker`, a bottom sheet titled "Icon Backgrounds" with
  three choices side by side, each a sample tile (a white tile with a simple colored glyph, rendered
  through the same editor so it shows the real result), the label, a check mark and
  `Role.RadioButton` + `selected` semantics (tags `icon_background_ORIGINAL|TRANSPARENT|DARK`).
  Tapping applies at once and keeps the sheet open; Back or a swipe down closes it.
- **State**: `EmptyAreaMenuState` (`ui/home/EmptyAreaMenu.kt`) gains `iconPickerOpen`; its `Saver`
  writes five entries and still restores three- and four-entry lists; `tapsBlocked` in
  `HomeSurface.kt` includes it, so taps behind the sheet never count toward the Safe's triple tap.
  `HomeActions` (`ui/home/HomeActions.kt`) gains `onIconBackgroundChosen`.
- **Rationale**: Same pattern as `BackgroundPicker`, so users already know it.

## R8. Testing strategy

- **Unit (Robolectric)**: `WhiteBackgroundEditor` on synthetic bitmaps: a reference set of 20 tiles
  (8 white, 4 near-white, 8 colored or dark, including a white circle on a white plate, a black logo
  on white, light yellow, a white band on blue, a white tile crossed by a colored band, a gradient)
  checks SC-001 and FR-003; replacement also fills enclosed white (2026-12-20), keeps glints and leaves no fringe around a colored
  logo edge. SC-003: render Original, Dark, then Original again through the `IconSource` seam and
  compare pixels. `SettingsRepository` round trip and defaults. `HomeViewModel`:
  choose, persist, failed write, Reset keeps the choice. Picker semantics and tags. Menu order.
- **Screenshots (Roborazzi)**: home grid, dock, folder and Safe with synthetic white and colored
  icons fed through the seam and `LocalIconStyle` provided explicitly, three choices × light/dark.
  Existing goldens must still match (regression only: they show placeholders).
- **Connected (emulator)**: launches the real activity (`HomeScreen` with its view model, since
  `LocalIconStyle` is only provided there): menu → picker → each choice; SC-002 is measured by
  capturing a white icon's `icon_<id>` node and polling the luminance at mid-height about 8% in from
  its left edge (inside the squircle clip, on the white background) until it changes, within 1 s.
- **Restart (host script)**: force-stopping inside instrumentation kills the runner and an in-process
  relaunch only reads the cached DataStore, so `build/011/restart011.sh` picks a choice, runs
  `am force-stop`, clears logcat, starts the launcher and checks, for the new process id only, a
  marker of the loaded choice and that no `ICONBG011 load style=ORIGINAL suspended=false` line precedes
  it (SC-005, no flash). Runs on the debug build: `AppDiagnostics` logs nothing in release.
- **Performance (emulator, release build)**: `build/011/jank011.py` pages home five times per choice;
  pass when the median janky percentage with Dark or Transparent is ≤ Original's median + 1 point
  (SC-004).
