# Data Model: White Icon Backgrounds

## IconBackground (saved setting)

| Value | Meaning |
|-------|---------|
| `ORIGINAL` | Default. Icons look exactly as today. |
| `TRANSPARENT` | The white background of white-background icons is removed (clear glass tile). |
| `DARK` | The white background of white-background icons becomes the system dark color. |

- Stored as the value's name under the Preferences key `icon_background` in the `settings` DataStore.
- `fromStored(null | unknown)` → `ORIGINAL`. A read error → `ORIGINAL`.
- One value for the whole launcher; no per-app overrides.
- Not touched by Reset or Undo Reset, nor by choosing a home background.

## IconStyle (in memory, per configuration)

| Field | Type | Notes |
|-------|------|-------|
| `background` | `IconBackground` | From `HomeUiState.iconBackground` |
| `darkArgb` | `Int` | System dark color (research R4); only used for `DARK` |
| `cacheKeyPart` | `String` | `""` / `"t"` / `"d<argb>"`; the *effective* part (`""` for suspended apps, else this) is appended to the icon cache key and used as the `produceState` key |

Suspended apps are always rendered with `ORIGINAL`. `LocalIconStyle` defaults to `ORIGINAL` when no
provider exists (tests); `HomeScreen` provides `null` until the saved choice is read, and icons wait.

`HomeUiState.iconBackground` is `IconBackground?`: `null` until the first DataStore emission.

## Cached icon (in memory)

| Field | Type | Notes |
|-------|------|-------|
| `bitmap` | `ImageBitmap` | Rendered tile (returned by `IconLoader` as `LoadedIcon(bitmap, edited)`) |
| `edited` | `Boolean` | True only when the editor replaced a white region; controls the placeholder (research R6) |

## White-background icon (derived, never stored)

An icon whose composed full-bleed tile has ≥ 90% near-white outer-silhouette samples on each of its four
sides (research R2).
Its *white region* is the set of near-white pixels connected to the tile border (R3).

## State and transitions

```text
HomeUiState.iconBackground: ORIGINAL ──choose──▶ TRANSPARENT | DARK ──choose──▶ any
  • applied in memory on the next frame, then persisted
  • failed write: the in-memory choice stays for the session
  • system palette change (Android 12+): darkArgb changes → DARK icons re-render
```
