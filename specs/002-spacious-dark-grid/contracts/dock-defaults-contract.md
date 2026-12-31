# Contract: Default Dock App Resolution

**Feature**: `002-spacious-dark-grid` | **Type**: Platform + engine contract
**Consumers**: `DockAppResolver`, `LayoutEngine.initialise`, `HomeViewModel`,
`DockAppResolverTest`, `LayoutEnginePackTest`, quickstart V5.

This contract defines how the four fixed dock slots are populated when no saved
layout exists yet (FR-003, Clarifications Session 2026-12-10).

---

## 1. Slot order and categories

| Slot index | Category | Primary system-default signals | Fallback installed-app signals |
|---|---|---|---|
| `0` | **Telephone** | `RoleManager.ROLE_DIALER` holder; `TelecomManager.defaultDialerPackage`; `resolveActivity(ACTION_DIAL, MATCH_DEFAULT_ONLY)` | `queryIntentActivities(ACTION_DIAL)` matched against `installed` |
| `1` | **SMS** | `Telephony.Sms.getDefaultSmsPackage`; `RoleManager.ROLE_SMS` holder; `resolveActivity(ACTION_SENDTO, smsto:, MATCH_DEFAULT_ONLY)` | `queryIntentActivities(ACTION_MAIN + CATEGORY_APP_MESSAGING)` then `ACTION_SENDTO smsto:` matched against `installed` |
| `2` | **Web browser** | `RoleManager.ROLE_BROWSER` holder; `resolveActivity(ACTION_VIEW, https://, MATCH_DEFAULT_ONLY)` | `queryIntentActivities(ACTION_MAIN + CATEGORY_APP_BROWSER)` then `ACTION_VIEW + CATEGORY_BROWSABLE + https:` matched against `installed` |
| `3` | **Music player** | `resolveActivity(ACTION_MAIN + CATEGORY_APP_MUSIC, MATCH_DEFAULT_ONLY)` | `queryIntentActivities(ACTION_MAIN + CATEGORY_APP_MUSIC)`, then installed apps with `ApplicationInfo.category == CATEGORY_AUDIO` |

Resolver disambiguation activities (`packageName == "android"` or system
`ResolverActivity`) MUST be ignored as a "system default" — if no single user
default is chosen, resolution proceeds to fallback installed-app matching.

---

## 2. Package-to-`AppKey` mapping rules

1. Every candidate package MUST map to an `AppKey` present in the loaded
   `installed` apps list (never construct a synthetic or non-launchable key).
2. If the same package exists in multiple profiles, prefer the current user
   profile (`userSerial == currentUserSerial`).
3. If a package has multiple launcher activities, pick the first in `installed`
   order (deterministic).
4. An `AppKey` already assigned to an earlier dock slot MUST NOT be selected
   again for a later slot (invariant I1: no duplicate app in dock).
5. When multiple distinct installed packages match a fallback category query
   (including `CATEGORY_AUDIO`), select the first matching candidate in
   `installed` list order (deterministic, independent of `PackageManager` query order).

---

## 3. `LayoutEngine.initialise` filling algorithm

Signature:
```kotlin
fun initialise(
    installed: List<AppKey>,
    preferredDock: List<AppKey?> = List(DOCK_SLOTS) { null },
): HomeLayout
```

Steps:
1. Deduplicate `installed` preserving order (`distinct`). If empty, return `HomeLayout.empty()`.
2. Create a 4-element mutable dock array initialized to `null`, and a `used` set.
3. **Pass 1 (preferred slots)**: for `slot in 0 until DOCK_SLOTS`:
   - Read `candidate = preferredDock.getOrNull(slot)`.
   - If `candidate != null && candidate in distinctSet && candidate !in used`, assign `dock[slot] = candidate` and add `candidate` to `used`.
4. **Pass 2 (fallback fill)**: for `slot in 0 until DOCK_SLOTS` where `dock[slot] == null`:
   - Take the next app from `distinct` not in `used`; if found, assign `dock[slot] = app` and add `app` to `used`.
5. **Grid packing**: take `gridApps = distinct.filterNot { it in used }` and chunk into `HomePage`s of `PAGE_CELLS` (`16`) cells each (or one empty page if `gridApps` is empty).
6. Return `HomeLayout(pages, Dock(dock.map { it?.let(ItemRef::App) })).validate()`.

---

## 4. Manifest visibility (no new permissions)

`AndroidManifest.xml` `<queries>` declares only intent filters needed for
package visibility on API 30+:
- `android.intent.action.DIAL`
- `android.intent.action.SENDTO` (`scheme="smsto"`)
- `android.intent.action.MAIN` + `android.intent.category.APP_MESSAGING`
- `android.intent.action.VIEW` + `android.intent.category.BROWSABLE` (`scheme="https"`)
- `android.intent.action.MAIN` + `android.intent.category.APP_BROWSER`
- `android.intent.action.MAIN` + `android.intent.category.APP_MUSIC`

No `QUERY_ALL_PACKAGES` or runtime permission is requested.
