# Contract: Pre-Opened Liquid Glass Safe (010)

Each row is a behaviour a test or golden pins. Tags in `code` style are the ones UI tests use.
Row IDs are 010 IDs; where 008 IDs are nearby (tests, task notes) write them as `010-S4` / `008-S5`.
This contract amends the 008 Home Safe contract (`specs/008-home-gestures-safe/contracts/home-008-contract.md`)
as follows: 008 S4 → 010 S1/S2/S7/S12, 008 S5 → 010 S4, 008 S6 → 010 S5, 008 S7 → 010 S10,
008 S8 → 010 S8/S9, 008 S9 → 010 S13, 008 S10 → 010 A2/A4, 008 S12 → 010 S11; 008 rows with no 010
counterpart (S1–S3, S11, S13, S14) keep their `008-S…` ID.

## Safe surface state (S)

| ID | Given / When | Then |
|----|--------------|------|
| S1 | Triple tap on empty space, Safe closed, nothing open, not in edit mode | One publish sets `safeOpen=true`, `safeRevealed=false`, `safeUnlocking=true`; `safe_panel`, `safe_title`, `safe_glass` and `safe_locked` exist before the authenticator returns. |
| S2 | A second triple tap while `Locked` or `Revealed` | Ignored; no second authenticator call, no state change. |
| S3 | `Locked` surface, semantics tree inspected | Zero Safe app labels, icon tags, badges, counts or menus; `safe_content`, `safe_empty`, any `icon_*` under `safe_panel` and any `icon_<stableId>` for a key in `layout.safe` are absent (home tiles behind the scrim keep theirs). `safe_locked` is present with no text nodes and only one centered lock glyph (glyph count/shape checked in goldens and pixels), no skeleton tiles. |
| S4 | `Locked`, authenticator returns `Granted` or `NoLock` | `safeRevealed=true`, `safeUnlocking=false`, `safeOpen` stays true; `safe_locked` is replaced by `safe_content` in the same `safe_panel`; the panel is never absent between the states. |
| S5 | `Locked`, authenticator returns `Denied` | `safeOpen=false`, `safeRevealed=false`, `safeUnlocking=false`; `safe_panel` absent; layout unchanged. |
| S6 | `Locked`, `onCloseSafe()` called | Ignored; still `Locked`, still `safeUnlocking`. |
| S7 | `Locked`, `onHomeHidden()` (`ON_STOP`) | Ignored; still `Locked`, still `safeUnlocking`; a later `Granted` reveals. |
| S8 | `Revealed`, `onCloseSafe()`, scrim tap or Back | `safeOpen=false`, `safeRevealed=false`; `safe_panel` absent; the next triple tap asks for the unlock again. |
| S9 | `Revealed`, `ON_STOP` | Closed (`safeOpen=false`); next triple tap asks again. |
| S10 | `Revealed`, app launched from Safe | App launches with `LaunchOrigin.InSafe`; Safe closes (`safeOpen=false`, `safeRevealed=false`). |
| S11 | `Revealed`, Reset confirmed / Undo Reset | Reset closes the Safe and empties `layout.safe`; Undo restores the Safe data. |
| S12 | `Closed` or `Revealed`, `onSafeAuthResult` without an unlock in progress | Ignored (008 behaviour kept). |
| S13 | Revealed empty Safe | `safe_empty` "No apps in Safe" is shown inside the glass panel. |
| S14 | `Locked`, no app data | No icon loader call is possible for Safe apps while locked: `SafeOverlay` receives `safeKeys = state.safeOverlayKeys()`, which is null unless revealed, so the locked branch holds no Safe app key (verified by a `HomeViewModelSafeTest` case on `safeOverlayKeys()` and by the absence of `icon_*` nodes; `IconLoader` is a final class, so no counting fake). |
| S15 | `Locked`, `onReset()` | The reset applies to the layout (`layout.safe` empties); the Safe flags are unchanged (still `Locked`, `safeUnlocking`), so the running prompt's result reveals the empty Safe or closes it and no stale prompt can answer a later request. |

## Liquid Glass visuals (V)

| ID | Given / When | Then |
|----|--------------|------|
| V1 | Safe surface on `BLACK`, `IOS4` or `IOS6` | Panel background is translucent frosted glass in the active theme: the blurred wallpaper crop is visible behind a dark smoked tint with light text in dark mode, or a light frosted tint with dark text in light mode; on `BLACK` a soft theme-tinted gradient; never the opaque `surfaceVariant` card. |
| V2 | Image background behind the panel | The backdrop is blurred (low-frequency image) and tinted; a golden/pixel check shows the panel interior is not a flat colour and differs from the unblurred wallpaper. |
| V3 | Panel shown | A refraction rim follows the rounded panel edge with brighter highlights at the top-left and bottom-right and fainter segments at the top-right and bottom-left; positions do not mirror under RTL. |
| V4 | Panel shown | A subtle brushed hairline texture is visible on the glass at normal scale (deterministic, no per-frame random). |
| V5 | Panel shown | A soft drop shadow falls outside the panel; the shadow never darkens the glass interior. |
| V6 | `Locked` vs `Revealed` | The glass card, title and position stay identical; only the body swaps (lock glyph → content). The panel never closes/reopens, scales or slides; the body swap may use at most a 150 ms alpha crossfade (instant under reduced motion). |
| V7 | `Revealed` over any bundled wallpaper in light or dark mode | "Safe" title and app labels use the active theme's text color; labels and `safe_empty` measure at least 4.5:1 against the glass and the title at least 4.5:1 against the scrim behind it, using the worst-case backdrop pixel inside each text's bounds (rendered again with the test-only `textAlpha = 0f`, which hides text and its shadow; brightest pixel in dark mode, darkest in light mode). |
| V8 | Reduced motion | No shimmer, slide, scale or crossfade animation plays; reveal is instant (≤ 0 ms extra). |
| V9 | Safe open, system theme switches light ↔ dark | Glass tint, sheen, rim, scrim, lock glyph, title, label and `safe_empty` colors update to the new palette without closing the Safe or re-running the unlock. The palette reads `MaterialTheme.colorScheme` (the same source as app labels), so `KlarheitTheme(darkTheme = …)` switches it in tests. |
| V10 | Safe scrim in light or dark mode | Theme-matched veil: dark mode `Black` α 0.60 on every background (tunable 0.60–0.75); light mode `Paper` (α 0.70 on images, 0.85 on `BLACK`, tunable 0.70–0.90); the title's worst-case pixel includes the home tiles behind the scrim; never a black veil under a dark title. |
| V11 | Wallpaper bitmap arrives after the panel opens, or the background changes while open | The backdrop is recomputed for the new bitmap; a bitmap decoded for another background is never blurred or cached under the new key. |

## Title and layout (T)

| ID | Given / When | Then |
|----|--------------|------|
| T1 | `Locked` or `Revealed` | `safe_title` text is exactly "Safe", centered, and its bounds lie entirely above `safe_glass` (with a gap ≥ 8 dp), not inside the glass card. |
| T2 | `Locked` → `Revealed` | `safe_glass` bounds and `safe_title` bounds do not change (fixed panel size with the lock glyph centered and the page-dots row reserved even for a multi-page Safe; content uses folder 3-column geometry). |
| T3 | Panel over a 393×852 phone | Horizontal margin matches the folder panel (28 dp each side); panel fits within the window without clipping the title. |
| T4 | RTL layout | Panel/title stay centered; rim highlight positions stay screen-fixed as V3. |
| T5 | Landscape window 852×393 | The cell size is the smaller of the width-based folder cell and the largest cell for which title + 12 dp gap + fixed panel fit the window height; `safe_title` and `safe_glass` are not clipped. |

## Accessibility and interaction (A)

| ID | Given / When | Then |
|----|--------------|------|
| A1 | `Locked` | The `safe_locked` node (only; the overlay does not repeat it) exposes content description "Safe, locked"; TalkBack does not reach any app tile or menu in the Safe. |
| A2 | `Revealed` | Title "Safe", app labels, click actions and long-press menu entries (`menu_remove_from_safe`, `menu_uninstall`) are exposed exactly as in 008. |
| A3 | `Locked` | Taps on the scrim/panel do not open apps, start drags or reveal content and never reach the home surface; an enabled no-op Back handler keeps Back from changing the home page; the system prompt is the only unlock path. |
| A4 | `Revealed` | Scrim tap and Back close the Safe; app taps launch; long-press opens the Safe menu; no drag starts (008 S10). |

## Performance and verification (P)

| ID | Given / When | Then |
|----|--------------|------|
| P1 | Triple tap | `safe_panel` exists while the authenticator is still suspended; blur computation runs off the main thread (no main-thread bitmap decode/blur). |
| P2 | `Granted` | `safe_content` appears within 150 ms (Robolectric/connected test with reduced motion = instant). |
| P3 | Safe open and scrolling a multi-page Safe | On the emulator with the release build: scrolling at most 5% janky frames in `dumpsys gfxinfo`, and no reveal frame over 50 ms over 10 reveals (owner decision 2026-12-19; the Pixel only receives the final release install); `drawWithCache` reuses rim/texture paths per size. |
| P4 | Existing 008 suite | `Put to Safe`, `Remove from Safe`, `Uninstall`, launch, Reset/Undo and paging tests stay green (with the pre-open assertions updated). |
