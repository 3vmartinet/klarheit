# Research: Transparent Dock with Glass Divider

Phase 0 for [plan.md](./plan.md). The Technical Context had no open unknowns; each decision below was
checked against the current code (`ui/home/DockShelf.kt`, `ui/home/HomeSurface.kt`,
`ui/components/IosGridMetrics.kt`, `ui/home/PageGrid.kt`, the 005/006/008/010/011 contracts and tests).

## R1. What is removed

- **Decision**: Delete `DockShelf.kt` entirely and replace it with `DockDivider.kt`. Removed from the
  dock drawing:
  - the 005 S3 trapezoid glass surface (white 30% → 12% gradient from `shelfBackInset` at back to full
    width at front);
  - the 005 S4 back highlight line (white 60%);
  - the 005 S5 front lip band (white 55% → 20%) and the 1 dp black 35% line beneath it;
  - the 005 S6 mirrored icon reflections, including `rememberDockIcon`, the `Reflection` hierarchy,
    `drawReflection`, the `Dock`/`apps`/`iconLoader` parameters and all clipped `saveLayer` work;
  - the 008 R9 navigation-bar bottom extension (`bottomExtensionPx`, the `edge` calculation, and in
    `HomeSurface` the `shelfHeightPx` state, `onSizeChanged` modifier and extension expression).
- **Rationale**: The user asked to remove the glass panel and make the dock background transparent.
  The shelf surface, lip and reflections are the glass panel; the bottom extension existed only to hide
  the shelf's front lip under the navigation bar. Keeping any of them would contradict FR-001/FR-002.
  Dropping the reflection path also removes per-frame `saveLayer` + icon bitmap drawing from the dock
  layer, simplifying rendering.
- **Alternatives**: Keeping mirror reflections on a transparent background: rejected, reflections
  belong to the glass shelf look being removed. Keeping the composable named `DockShelf` and only
  changing its paint calls: rejected, misleading name and tag (`dock_shelf` would describe something
  that no longer exists).

## R2. Geometry: divider and shadow positions

- **Decision**: Add two derived metrics to `IosGridMetrics` (absolute, in grid coordinates, like
  `dockIconTop` and `dotsBottom`):

  ```text
  dockDividerY     = dockIconTop − 0.5 × dotsGap
                   = (dotsBottom + dockIconTop) / 2
  dockInsetBottomY = dockIconTop + 0.5 × iconEdge
  ```

  where the existing private `dotsGap = 0.03 × gridHeight` is unchanged. Reference values at
  393 × 852 (density 1, font scale 1; the 006 metrics):
  - `iconEdge = 67.29`, `dockIconTop = 748.65`, `dotsBottom = 723.09`;
  - `dockDividerY = 735.87` (12.78 below the dots and 12.78 above the dock icons);
  - `dockInsetBottomY = 782.30` (vertical middle of the icons); shadow depth = 46.42.

  The divider Canvas starts at `dockDividerY` and has height `dockInsetBottomY − dockDividerY`,
  spanning the full width. Remove the five shelf metrics (`shelfBackY`, `shelfFrontY`,
  `shelfLipHeight`, `shelfBackInset`, `reflectionHeight`).
- **Rationale**: The midpoint between `dotsBottom` and `dockIconTop` is the natural free band in the
  existing layout: it needs no new space, shifts nothing, is symmetric, and scales with any window
  size, orientation or font scale because `dotsGap` is a share of `gridHeight` and `dotsBottom` already
  follows `dockIconTop`. Ending the shadow at the icons' vertical middle makes the "top part of the
  dock pushed downwards" effect cover exactly the top half of the dock icon band behind the icons,
  while the lower half and the labels sit over untouched background. On the short landscape reference
  (852 × 393 dp, font scale 1) the gap is 11.79: divider top is 5.9 above the icon tops and the 2.5 dp
  border band leaves 3.4 dp clearance; at 200% font the gap is unchanged because `dotsGap` depends on
  `gridHeight` only. Nothing overlaps.
- **Alternatives**: A fixed dp offset above `dockIconTop`: rejected, it would not scale with window
  height and could collide with the dots on short landscape windows. Placing the divider at
  `dotsBottom` or at `dockIconTop`: rejected, it would touch the dots or the icons. Moving
  `dockIconTop` down to reserve space for the divider: rejected, icons and hit targets must not move
  (FR-006), and the existing gap already fits it.

## R3. Visual recipe: glass border and inner shadow

- **Decision** (Amended 2026-12-30: "Canvas" here means the one draw-only layer; it is implemented as a `Spacer` with `drawWithCache { onDrawBehind { … } }`, the primitive `Canvas` is built on, so the brushes are built once per size.) `DockDivider` draws, full width and in this order, starting at Canvas y = 0
  (`dockDividerY`):

  | Layer | Vertical extent | Paint (start values, tunable within ranges) |
  |-------|-----------------|----------------------------------------------|
  | Glass highlight | 0 … 1.5 dp | `Brush.verticalGradient(White α 0.65 → White α 0.28)`, α ranges 0.55–0.70 / 0.20–0.35 |
  | Dark seam | 1.5 dp … 2.5 dp | solid `Black α 0.32`, range 0.25–0.38 |
  | Inner shadow | 2.5 dp … `dockInsetBottomY − dockDividerY` | `Brush.verticalGradient` from `Black α 0.30` at 0% to `Black α 0.10` at 45% to `Transparent` at 100%, top range 0.24–0.34, mid range 0.08–0.14 |

  All colors are fixed translucent white/black, never theme colors. The Canvas is drawn behind
  `DockRow` (same place `DockShelf` was), so the inner shadow only darkens the backdrop behind icons
  and labels. Nothing is drawn above y = 0. The Canvas has no pointer input.
- **Rationale**: A bright top highlight over a thin dark seam is the same visual vocabulary as the
  removed shelf's highlight + dark line and the Safe's glass rim, so it reads as a glass edge rather
  than a plain rule, and it works on pure black and on both wallpapers in light or dark mode because
  the home background is a wallpaper, not a theme surface. The top-weighted inner shadow is the
  classic recessed/negative-elevation cue: light from above hits the divider rim, the pane just below
  falls into shadow and recovers with depth, so the dock top looks pushed down. A multi-stop gradient
  (`0.30 → 0.10 at 45% → 0`) makes the darkening strongest right under the seam and smoothly zero at
  the icons' middle; because the end stop is alpha 0 the remaining shadow below is a no-op.
- **Alternatives**:
  - Material `Surface`/`shadowElevation` with negative offset: rejected — elevation shadows are
    outer-only and there is no negative elevation; tonal overlay would tint the transparent dock,
    violating FR-002.
  - Reusing `LiquidGlass` / `GlassSpec`: rejected — that is a blurred, theme-palette panel with corner
    radius and refraction; a full-width straight border needs none of it and would look like a panel.
  - Blurred wallpaper backdrop under the dock: rejected — that is a glass panel again.
  - Theme-adaptive divider colors: rejected — the surface behind the dock is the wallpaper; fixed
    translucent white/black matches the existing home labels and the removed shelf's approach.

## R4. Composable wiring and z-order

- **Decision** (Amended 2026-12-30: physical-edge widening and tag placement; "Canvas" in this section means the draw-only `Spacer` + `drawWithCache` layer, see R3): New `ui/home/DockDivider.kt` with

  ```kotlin
  @Composable
  fun DockDivider(metrics: IosGridMetrics, modifier: Modifier = Modifier)
  ```

  In `HomeSurface`, replace the `DockShelf(...)` call with `DockDivider(metrics, modifier = Modifier
  .align(Alignment.TopStart).offset { IntOffset(0, metrics.dockDividerY.roundToInt()) })`; the `dock_divider` test tag is applied
  inside `DockDivider` itself (as `dock_shelf` was inside `DockShelf`), so direct and HomeSurface tests
  both find it. The Canvas height is
  `with(density) { (metrics.dockInsetBottomY - metrics.dockDividerY).toDp() }`, width `fillMaxWidth()`
  plus the horizontal safe-area insets via
  `Modifier.layout { m, c -> val w = c.maxWidth + l + r; val p = m.measure(c.copy(minWidth = w, maxWidth = w)); layout(c.maxWidth, p.height) { p.place(-l, 0) } }`.
  The layout must report the parent's width (`c.maxWidth`), not `w`: reporting `w` makes the parent
  coerce and re-centre the placeable by −(l + r)/2, shifting the divider. `place` (not `placeRelative`)
  keeps the physical left inset in RTL. `l`/`r` are
  `safeInsets.getLeft/getRight(density, layoutDirection)`, where `safeInsets` is a new last, defaulted
  `HomeSurface` parameter (a documented test hook; Kotlin has no visibility modifier for parameters) defaulting to `WindowInsets.safeDrawing.union(WindowInsets.displayCutout)` and
  used for both the surface's `windowInsetsPadding` and the divider widening, so padding and widening
  share one source and JVM tests can pass deterministic insets (`WindowInsets(left = 48.dp, …)`)
  instead of dispatching window insets, which no existing test does.
  `HomeSurface`'s `BoxWithConstraints` does not clip, so the divider and shadow reach the physical
  window edges under a side navigation bar or display cutout (clarification 2026-12-30: physical edges,
  not the safe content area).
  The call stays immediately before the dock `Box`/`DockRow` block, so background → divider/shadow →
  icons/labels → page dots ordering is unchanged. Delete `shelfHeightPx` state, the `.onSizeChanged`
  modifier and the `bottomExtensionPx = …` expression; `HomeSurface` no longer needs `constraints`
  for the dock. `DockRow` is not modified.
- **Rationale**: One Canvas at the exact top of the visual band is the smallest change that preserves
  the existing stacking. Using the absolute `dockDividerY` offset removes the old relative-coordinate
  juggling. No `onSizeChanged`/extension state means no recomposition on layout and no nav-bar
  coupling. The tag change makes the new contract explicit and prevents stale shelf assertions from
  passing accidentally.
- **Alternatives**: Keeping `DockShelf`'s offset at `dockIconTop` with negative Canvas coordinates:
  works but is harder to read and test; rejected. Drawing the divider inside `DockRow`: rejected,
  `DockRow` is measured per-slot and clipped to the row height; the divider sits above it and must
  span full screen width regardless of slots.

## R5. Obsolete metrics/code cleanup and 011 impact

- **Decision**: Remove the five shelf metrics and their test assertions; update the `IosGridMetrics`
  KDoc ("S1–S8 shelf" → 012 divider geometry), `PageGrid`'s DockRow comment ("on the shelf" → "in the
  dock") and `HomeSurface`'s 005/008 comments. `DockShelf.kt` is deleted, so its imports and
  `rememberDockIcon` disappear. Dock icons continue to load through `AppIcon` with `LocalIconStyle`
  (011); only the shelf's reflection stops using 011 styling because it no longer exists.
- **Rationale**: FR-009 requires removing dead shelf code rather than leaving unused metrics and
  reflection helpers. The 011 rendering path for real icons is untouched (`AppIcon` in `DockRow`), so
  Original/Transparent/Dark still applies in the dock. Spec 011 FR-007/IR5 mention "the dock and its
  reflection"; the 012 contract records that the reflection clause is superseded while dock icons keep
  the chosen style.
- **Alternatives**: Leaving the shelf metrics in `IosGridMetrics` "for reference": rejected, they
  would encode a look that no longer exists and invite drift. Editing old spec files: not done; the
  new contract states the supersession, matching how 005/006/008/010 handled changes.

## R6. Tests, goldens and validation

- **Decision**:
  - **`IosGridMetricsTest`**: replace `shelf geometry follows S1 to S6…` with divider geometry tests:
    - at 393 × 852: `dockDividerY == (dotsBottom + dockIconTop) / 2`, `dockInsetBottomY ==
      dockIconTop + 0.5 × iconEdge`;
    - across sizes 360 × 740, 393 × 852, 411 × 870, 411 × 923, 800 × 1280, 852 × 393, 915 × 393 and
      font scales 1 / 1.3 / 2: `dotsBottom < dockDividerY < dockIconTop` and
      `dockIconTop < dockInsetBottomY < dockIconTop + iconEdge`;
    - replace the old `dockIconTop + shelfFrontY + shelfLipHeight ≤ gridHeight` assertion with
      `dockInsetBottomY ≤ gridHeight` (and keep `dockIconTop + dockSlotHeight ≤ gridHeight`).
  - **New `DockDividerTest`** (Robolectric/Compose, deterministic pixels):
    - direct `DockDivider` over a mid-gray box (393 × 852 dp, xhdpi): above `dockDividerY` pixels are
      exactly gray; at the divider all columns are brighter than gray; immediately below the seam the
      pixel is darker than gray; sampled luminance increases monotonically with depth (≤ 1/255 row-to-row dithering tolerated) and returns to
      exact gray by `dockInsetBottomY`; the border band is checked by fixed rows (highlight `[0, 1.5 dp)` brighter than gray, seam
      `[1.5 dp, 2.5 dp)` at the seam composite ±2/255, no brighter row at or below 2.5 dp; amended 2026-12-30);
    - full-width: pixels at x = 0 and x = width − 1 in the divider band are highlight (non-gray);
    - physical edges: HomeSurface in a landscape window with injected left/right safe-area insets
      (48 dp side navigation bar, 32 dp cutout; passed through `HomeSurface(safeInsets = …)`, proven applied
      by the `dock_N` bounds matching `IosGridMetrics` for the inset-reduced grid), over the `IOS6` wallpaper (after `home_background_ready`), compared with a background-only capture (`HomeBackgroundLayer` rendered alone at the same size) of the same landscape window and insets (empty dock, no dock layer): the divider's
      highlight row is strictly brighter than the reference at every column `0 … windowWidth − 1`, and the
      first row below the seam is strictly darker at x = 0 and x = windowWidth − 1 (not on `BLACK`, where
      nothing can darken);
    - HomeSurface with empty dock over `BLACK`: `dock_divider` exists, `dock_shelf` does not; every
      pixel below `dockInsetBottomY` down to the last row is pure black (no fill, no bottom lip);
    - HomeSurface with a full dock over `BLACK`: pixels in the gaps between slots below the shadow are
      pure black; directly under an icon (at the icon's lower corner, clear of label glyphs) is pure
      black (no reflection, no placeholder tint);
    - HomeSurface over `IOS6`: with the dock layer the pixels below `dockInsetBottomY` equal a render of
      the same background without the dock row (compare against `HomeBackgroundLayer(IOS6)` rendered alone at the same size, empty dock),
      proving transparency on an image wallpaper.
  - **`HomeGridScreenshotTest`**: `DockShelf` import → `DockDivider`; `dock_shelf` assertions →
    `dock_divider`; keep `dock_full_393x852`, `dock_empty_slot_393x852`, `dock_folder_393x852`,
    `dock_rtl_393x852`, `dock_under_navbar_393x852` file names and re-record them; rewrite
    `dockShelfReachesTheBottomUnderTheNavigationBar` as a check that the dock band has no bottom
    edge/lip under a fake 48 dp nav bar (bottom rows pure black with empty dock on BLACK; icon bounds
    unchanged).
  - **`ResponsiveLayoutScreenshotTest`**: `dock_shelf` → `dock_divider`; re-record its goldens.
  - **Goldens**: record once with `:app:recordRoborazziDebug`, inspect dock goldens by eye, and verify
    with `:app:verifyRoborazziDebug` that all diffs are confined to the dock band (plus nothing above
    it) except the dock_* goldens. Do not hand-edit PNGs.
  - **Connected tests**: re-run the existing connected suite (`TapLaunchTest`, `DragInteractionTest`,
    `FolderDragOutTest`, `SafeFlowTest`, etc.) with the APK left installed; no dock shelf tag is
    referenced there, so no source change is expected.
  - **Emulator release check**: scripted screenshots over `BLACK`/`IOS6`/`IOS4`, light and dark mode
    (`cmd uimode night`), portrait/landscape, RTL, empty dock, folder in dock, 200% font, gesture and
    3-button nav; inspect for transparent background, full-width divider, inner shadow fading by icon
    mid-height, no shelf/reflection/lip. Log to `build/012/device-check.md`.
- **Rationale**: The visual contract is mostly pixel-level (transparency, full width, gradient
  monotonicity), so geometry + direct pixel sampling on a controlled backdrop is stronger than golden
  eyeballing alone. Goldens then guard integration. Using the existing dock_* file names keeps golden
  history comparable.
- **Alternatives**: Only updating goldens: rejected, a golden has no assertion about transparency vs
  a similar-looking fill and would not catch a 1-column divider gap on another density. Adding
  screenshot tests to connected suite: unnecessary since Robolectric captures real Compose pixels for
  draw-only code; connected tests cover interaction.

## R7. Scope, persistence and dependency check

- **Decision**: No DataStore key, layout snapshot, icon cache, manifest entry, Gradle dependency or
  permission changes. `checkNoWidgetSupport` stays green. A scope check compares
  `app/src/main/AndroidManifest.xml` and `app/build.gradle.kts` against a pre-change copy and logs to
  `build/012/scope-check.md`.
- **Rationale**: FR-008; the change is purely a draw-layer and metrics refactor.
- **Alternatives**: A setting to turn the old shelf back on: rejected by the user's request ("Remove
  the glass panel"); it would add unused persistence and UI.
