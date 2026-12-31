# Contract: Home Gestures, Safe and Ordering Fixes (008)

Each row is a behaviour a test pins. Test tags in `code` style are the ones UI tests use.

## Safe (S)

| ID | Given / When | Then |
|----|--------------|------|
| S1 | An app on the grid; its menu, `menu_put_to_safe` | The app leaves the grid with `removeApp` cell rules and is last in `layout.safe`; save is user-initiated (ends Undo window, FR-019). |
| S2 | An app in the dock / in a folder; Put to Safe | Dock slot becomes `null` / the folder loses it under the 006 folder rule; app last in `safe`. |
| S3 | The Safe holds apps | No page cell, dock slot, folder or page dot refers to the Safe; its apps are not rendered outside it. |
| S4 | A triple tap on empty space, Safe closed, nothing open, not in edit mode | `safeUnlocking` becomes true once; the activity runs the authenticator and reports through `onSafeAuthResult`. `ON_STOP` while unlocking keeps it; a result outside unlocking is ignored. |
| S5 | Authenticator `Granted` or `NoLock` | `safeOpen` is true; the panel `safe_panel` shows the title "Safe" and the apps in `safe` order. |
| S6 | Authenticator `Denied` | The Safe stays closed; layout unchanged. |
| S7 | The Safe is open; an app in it is tapped | The app launches and the Safe is closed (`safeOpen` false) at once. |
| S8 | The Safe is open; `ON_STOP` | The Safe is closed. The next triple tap asks for the unlock again. |
| S9 | An empty Safe, opened | Shows `safe_empty` "No apps in Safe". |
| S10 | An app in the open Safe; long press | `icon_menu` shows `menu_remove_from_safe` and `menu_uninstall` (if `canUninstall`), nothing else; no drag starts on hold and move. |
| S11 | Remove from Safe | The app leaves `safe` and is inserted by `insertSorted` with the name order; user-initiated save. |
| S12 | The Safe holds apps; Reset confirmed | `safe` is empty and those apps are on the grid in order; Undo Reset brings `safe` back exactly. |
| S13 | A Safe app is uninstalled | It leaves `safe`. A new install never goes to `safe`. |
| S14 | A v2 snapshot is loaded | It decodes with `safe = []` and saves as v3. A v3 snapshot read by a v2 reader is `NewerVersion`. |

## App menu (M)

| ID | Given / When | Then |
|----|--------------|------|
| M1 | Long press and release on a grid/dock app | `icon_menu` has, in order: App info, Move icon, `menu_uninstall` (only if `canUninstall`), `menu_put_to_safe`; no "Edit Home Screen". |
| M2 | The same on an app in a folder | In order: App info, `menu_remove_from_folder`, Move icon, `menu_uninstall` (if allowed), `menu_put_to_safe`. |
| M3 | Uninstall | Calls `AppLauncher.requestUninstall(app)`; the layout changes only through the later package-removed reconcile. |
| M4 | Empty-area menu | Still offers `menu_edit_home`. |

## Taps (T)

| ID | Given / When | Then |
|----|--------------|------|
| T1 | `TapSequence`: two taps 150 ms apart, then nothing | `Double` once, 300 ms after the second tap at the latest. |
| T2 | Three taps 150 ms apart | `Triple` once, no `Double`. |
| T3 | Two taps 400 ms apart | Nothing. |
| T4 | Two taps more than 100 dp apart | Nothing. |
| T5 | `reset()` between taps | The sequence restarts. |
| T6 | Page 3 shown; double tap on an empty cell | Pager on page 0, `currentPage` 0. |
| T7 | Page 0 shown; double tap | Nothing changes. |
| T8 | Double tap on an app icon | No page change; normal taps (launch). |
| T9 | Edit mode / drag / open folder / Safe / menu | Taps are ignored (FR-003). |

## Order and dock (O)

| ID | Given / When | Then |
|----|--------------|------|
| O1 | Vendor apps | Still first, by package name (007 O-rows unchanged). |
| O2 | Non-vendor "Zoom" (`us.zoom.videomeetings`), "Brave" (`com.brave.browser`) | Brave before Zoom. |
| O3 | "éclair", "Eclipse", "eclipse" in `Locale.FRENCH` | Case ignored, accents per Collator; equal labels then package name. |
| O4 | Missing label | The package name stands in for it. |
| O5 | Reset / fresh / insertSorted / removeFromSafe | All use the same name comparator. |
| O6 | `resolvePreferredDock` | Slot 3 is the default still-camera handler, or a fallback camera; never a music app. |
| O7 | An existing layout after the update | Not re-sorted; dock unchanged. |

## Folder preview (F)

| ID | Given / When | Then |
|----|--------------|------|
| F1 | A folder with 1–4 apps | `folder_preview_2x2`: 4 slots, apps row-major in added order. |
| F2 | A folder with 5–9 apps | 3 × 3 preview. |
| F3 | A folder with 12 apps | Preview shows `apps.take(9)` (the 9 added first). |
| F4 | Add, remove, drop inside | F-A1..F-A4 of the data model hold. |

## Return (R)

| ID | Given / When | Then |
|----|--------------|------|
| R1 | Launch from page icon, focus regained, icon still there | `ReturnAnimation.Bounce(origin)`; no full-screen overlay node (`return_zoom` absent). |
| R2 | Launch from a folder (still open on the same page) | Bounce targets the app's icon in the open folder; from the dock, the dock icon (`dock_N`). |
| R3 | Origin not on the shown page / app moved / stale record / animations off / launched from the Safe | `None`. |
| R4 | The bounce runs | Scale peaks at ≤ 1.15 and ends within 400 ms, then `None`. |
| R5 | Focus regained twice | Only the first produces a bounce (record consumed once). |

## Dock (D)

| ID | Given / When | Then |
|----|--------------|------|
| D1 | Navigation-bar inset of 48 dp | The shelf's glass runs past the bottom edge of the window: its lip and dark line lie below it (amended 2026-12-12), so the last rows are one uniform colour; icons keep their position. |
| D2 | Gesture and 3-button navigation on the emulator | Screenshot: no background visible between the shelf and the bottom edge; buttons/handle visible. |
