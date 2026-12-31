# Contract: Icon Backgrounds (UI and rendering)

Test tags and semantics are part of the contract; tests rely on them.

## Menu and picker

| ID | Behavior |
|----|----------|
| IB1 | Long-press on empty home space opens `empty_area_menu` with "Background" then "Icon Backgrounds" (`menu_icon_backgrounds`), followed by Reset/Undo Reset when offered. No "Edit Home Screen". |
| IB2 | "Icon Backgrounds" closes the menu and opens `icon_background_picker`, a bottom sheet titled "Icon Backgrounds". |
| IB3 | The sheet shows three choices in order Original, Transparent, Dark (`icon_background_ORIGINAL`, `…_TRANSPARENT`, `…_DARK`), each with a sample tile and a label; content descriptions "Original icon backgrounds", "Transparent icon backgrounds", "Dark icon backgrounds"; `Role.RadioButton` and `selected` on the active one, whose label starts with "✓". |
| IB4 | Tapping a choice applies it on the next frame, persists it and keeps the sheet open; Back or swipe down closes it. |
| IB5 | While the sheet is open, taps on the home screen behind it are blocked (no triple tap reaches the Safe); its open state survives a configuration change. |

## Rendering

| ID | Behavior |
|----|----------|
| IR1 | `ORIGINAL`: every icon is pixel-identical to the build before this feature (same cache keys and bitmaps). |
| IR2 | White-background classification and edge-connected replacement follow research R2/R3; white not connected to the tile border is kept. |
| IR3 | `DARK`: the white region is drawn in the system dark color (R4) in light and dark mode; gloss, rim, label, size and position unchanged. |
| IR4 | `TRANSPARENT`: the white region is transparent; no placeholder color is painted under edited icons (only those); gloss and the light rim stay; the surface behind shows through. |
| IR5 | Applies on home pages, the dock (icon and reflection), folders, the Safe and the drag ghost. Folder icons (color squares), suspended apps (re-rendered when their suspension changes), placeholders and the launcher's own neutral plate are unchanged. An older icon whose white shape has a baked-in gray shadow keeps that shape (known limitation). |
| IR6 | Non-white icons are unchanged under every choice. |

## Persistence and performance

| ID | Behavior |
|----|----------|
| IP1 | The choice survives a launcher restart (checked by a host-side force-stop and relaunch) and a reboot; Reset keeps it. |
| IP2 | After a change, every visible icon shows the new look within 1 s (a white icon's tile, sampled at mid-height ~8% in from its left edge, changes luminance); work runs off the main thread. |
| IP5 | At launch with a saved non-Original choice, no icon is rendered as Original first. |
| IP3 | On the emulator with the release build, the median janky-frame percentage over five home paging runs with `TRANSPARENT` or `DARK` is at most 1 point above the median with `ORIGINAL`. |
| IP4 | No new permission, network access or dependency. |
