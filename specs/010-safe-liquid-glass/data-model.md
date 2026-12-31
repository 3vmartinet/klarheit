# Data Model: Pre-Opened Liquid Glass Safe (010)

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Research**: [research.md](./research.md)

This feature adds no persisted data and no snapshot change. Everything below is UI state or
derived display geometry.

## 1. Safe surface state

`HomeUiState` (UI-only) gains one boolean; the visible surface is derived.

| Field | Type | Meaning |
|-------|------|---------|
| `safeOpen` | `Boolean` | The Safe surface is visible, pre-opened or revealed. Already exists; now true from the triple tap onward. |
| `safeRevealed` | `Boolean` | New. The unlock succeeded (or no screen lock) and the real Safe contents may be composed. |
| `safeUnlocking` | `Boolean` | The platform unlock is in progress (`SafeUnlockDriver` watches this). Already exists. |

Derived helper on `HomeUiState`:

```kotlin
val safeLocked: Boolean get() = safeOpen && !safeRevealed

/** The only Safe keys the overlay may receive: null unless revealed (contract S14). */
fun HomeUiState.safeOverlayKeys(): List<AppKey>? = layout.safe.takeIf { safeRevealed }
```

### States

| State | `safeOpen` | `safeRevealed` | `safeUnlocking` | Surface |
|-------|-----------|----------------|-----------------|---------|
| `Closed` | false | false | false | No Safe node; home interactive. |
| `Locked` | true | false | true | Scrim + title + glass panel + locked placeholder. No Safe app data composed. |
| `Revealed` | true | true | false | Scrim + title + glass panel + real Safe content. |

Invariants (enforced in `HomeViewModel.publish()` and tests):

1. `safeRevealed` implies `safeOpen`.
2. `Locked` always has `safeUnlocking == true`; `Revealed` always has `safeUnlocking == false`.
3. `safeOpen` and `safeRevealed` are false while `layoutKnown` is false (same guard as 008).
4. No state exposes the Safe's contents while `Locked`.

### Transitions

| From | Trigger | To | Side effects |
|------|---------|----|--------------|
| `Closed` | `onSafeRequested()` (guards: `resetBlocked`, `editMode`, not already open/unlocking) | `Locked` | `publish()` once; driver starts the authenticator; panel composes immediately. |
| `Locked` | `onSafeRequested()` | `Locked` | Ignored. |
| `Locked` | `onSafeAuthResult(Granted \| NoLock)` | `Revealed` | `safeUnlocking = false`, `safeRevealed = true`; panel stays composed, content swaps in place. |
| `Locked` | `onSafeAuthResult(Denied)` | `Closed` | Clears `safeOpen`, `safeRevealed`, `safeUnlocking`. |
| `Locked` | `onCloseSafe()` | `Locked` | Ignored; only the prompt result resolves a locked surface. |
| `Locked` | `onHomeHidden()` (`ON_STOP`) | `Locked` | Ignored; credential activity may stop the launcher (008 R2). |
| `Locked` | `onReset()` | `Locked` | Reset applies to the layout; Safe flags unchanged so the running prompt resolves this request (Amended 2026-12-19: clearing `safeUnlocking` here let a stale prompt answer a later request). |
| `Revealed` | `onCloseSafe()`, scrim tap, Back | `Closed` | Clears `safeOpen`, `safeRevealed`. |
| `Revealed` | `onAppTap(..., LaunchOrigin.InSafe)` | `Closed` | Launches the app; closes the Safe as in 008. |
| `Revealed` | `onHomeHidden()` (`ON_STOP`) | `Closed` | Closes on leaving home/screen off. |
| `Revealed` | `onReset()` | `Closed` | Reset empties the Safe and closes it. |
| `Revealed` | `Put to Safe` / `Remove from Safe` | `Revealed` | Layout updates; panel content recomposes. |
| `Locked` or `Revealed` | System theme switches light ↔ dark | Same state | Glass palette, title and labels redraw for the new theme; no close, no new unlock. |

`onSafeAuthResult` outside `Locked` stays ignored (008 S4).

## 2. Locked placeholder

Not persisted, no app data. A fixed display model:

- One centered frosted lock glyph, with no text and no skeleton grid.
- The glass panel keeps a fixed folder-like size (same 3-column interior width as the folder panel, and a
  fixed height: 3 folder rows + a reserved page-dots row of 14 dp + 24 dp top/bottom padding, so the reveal
  does not resize the panel even when the Safe has multiple pages). In landscape the cell size is the
  smaller of the width-based folder cell and the largest cell for which title + 12 dp gap + panel fit the
  window height.
- No app keys, labels, icons, badges, counts or menus are read or composed.
- Test tag `safe_locked`; semantics content description `"Safe, locked"` (only on this node).
- The glyph tint follows the active light/dark palette.

## 3. Glass panel model

`LiquidGlass` is a drawing spec, not persisted state.

| Element | Value (start) | Notes |
|---------|---------------|-------|
| Theme source | `MaterialTheme.colorScheme.background.luminance() < 0.5` → dark palette | Same source as app labels (`onBackground`); never `isSystemInDarkTheme()` directly; no `Theme.kt` API change; tests switch it with `KlarheitTheme(darkTheme = …)`. |
| Scrim | dark: `Black` α 0.60 (tunable 0.60–0.75) on every background; light: `Paper` α 0.70 image / 0.85 `BLACK` (tunable 0.70–0.90) | Theme-matched; tuned so the title keeps 4.5:1 against the worst-case scrim pixel behind it, home tiles included (a white home label under `Black` 0.32 gives only ≈ 2.1:1, under 0.60 ≈ 5.4:1). Not the folder scrim. |
| Corner radius | 36 dp | Matches the folder panel silhouette. |
| Backdrop | blurred crop of effective background | `BLACK` → theme tint gradient only; image → frosted crop. |
| Blur | downsample long edge ≤ 160 px, 3× box blur, radius 6–10 px | CPU, off main, cached; independent of theme. |
| Dark palette | `Black` α 0.45 (0.35–0.65) tint; `White` 0.14 → 0.04 sheen; `LabelOnDark` title/labels | Dark smoked glass with light text. |
| Light palette | `Paper`/white α 0.60 (0.50–0.75) tint; soft white sheen; `LabelOnLight` title/labels | Light frosted glass with dark text. |
| Refraction rim | width `max(1.5 dp, 0.0045 × panel width)` (≈ 1.5 dp on a phone); highlight sweep at 225°/45°, lowlight at 315°/135° | Screen-fixed, never mirrored under RTL; palette swaps alpha/colors for light vs dark glass. |
| Inner edge | 1 dp: light top line, dark bottom line | Lens edge depth; alpha tuned per palette. |
| Refraction ring | backdrop redrawn at 1.02× clipped to outer ~8 dp ring | Cheap optical bend at the edges. |
| Brushed grain | ~3 dp spacing hairlines, widths 0.5–1.5 px, palette-specific white/black α 0.015–0.035 | Deterministic from size and palette, cached with `drawWithCache`. |
| Shadow | outside the clip only | `Paint.setShadowLayer` + `clipOutPath`, same as `IconChrome`. |
| Title | `"Safe"`, `headlineMedium`, theme text color (`LabelOnDark`/`LabelOnLight`) with contrasting shadow, 12 dp above the panel | Outside the glass card; visible in `Locked` and `Revealed`. |

Backdrop cache key: `GlassBackdropKey(background, imageIdentity, windowW, windowH, panel: IntRect)`,
a pure data class (`imageIdentity` is `System.identityHashCode(hoistedWallpaper.image)`, the `ImageBitmap` instance, 0 when none). `background` is the
selected (effective) background passed to `SafeOverlay`, not `HoistedWallpaper.background`; the scrim
alpha also follows the selected background. The hoisted wallpaper is a `HoistedWallpaper(background,
image)` pair; the blur only runs on an image decoded for the current background, so a stale or
not-yet-decoded bitmap is never blurred and cached under the new key. Theme is not in the key (the blurred crop is the same); tint, rim,
grain and text colors are applied at draw time from the active palette. Any key change (rotation,
resize, wallpaper change) recomputes off main; the previous backdrop stays visible until the new
one is ready to avoid flicker. A theme switch redraws immediately without recomputing the blur.

## 4. Test-facing semantics and tags

| Tag / semantics | Where | Appears when |
|-----------------|-------|--------------|
| `safe_panel` | Full-screen Safe overlay (scrim) | `Locked`, `Revealed` |
| `safe_title` | "Safe" title above the panel | `Locked`, `Revealed` |
| `safe_glass` | Glass card | `Locked`, `Revealed` |
| `safe_locked` | Locked placeholder body | `Locked` only |
| `safe_content` | Revealed pager/grid container | `Revealed` only |
| `safe_empty` | "No apps in Safe" message | `Revealed` and Safe empty |
| `safe_dots` | Safe page dots (via `FolderPager`'s `dotsTag`) | `Revealed` with more than one page (the row is reserved but untagged otherwise) |
| `icon_<stableId>` | App tiles inside Safe | `Revealed` only (never under `safe_locked`) |
| `menu_remove_from_safe` / `menu_uninstall` | Long-press menu in Safe | `Revealed` only |
| `safe_backdrop_ready` | Blurred backdrop drawn; `stateDescription` = `"<background>:<imageIdentity>"` from the returned `GlassBackdrop.key` it was built from (not the current inputs) | `Revealed`/`Locked` on image background once ready (tests); absent for `BLACK` |

Semantics:
- `Locked`: the `safe_locked` node has content description `"Safe, locked"` (the overlay does not repeat
  it); children are not clickable for app content; pointer input never reaches the home surface; the
  overlay consumes Back with an enabled no-op handler so the home page behind does not change (Back on the
  system prompt itself still cancels it).
- `Revealed`: title text "Safe" and app labels/actions are exposed exactly as in 008; scrim and Back
  close the Safe.
