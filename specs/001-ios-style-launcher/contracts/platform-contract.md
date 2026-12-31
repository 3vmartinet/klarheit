# Contract: Platform Integration

**Feature**: `001-ios-style-launcher` | **Type**: Android/platform boundary
**Consumers**: `InstalledAppsRepository`, `AppLauncher`, `RoleRequester`,
`MainActivity`, manifest, and the instrumented test suite.

Everything the app asks of Android, and everything Android asks of the app, is
listed here. No other platform surface may be used.

---

## 1. Declared capabilities (manifest)

| Entry | Value | Why |
|---|---|---|
| `MainActivity` intent filter | `ACTION_MAIN`, `CATEGORY_HOME`, `CATEGORY_DEFAULT` | Required to be selectable as home app (FR-001) |
| `MainActivity.launchMode` | `singleTask` | Home is a singleton task |
| `MainActivity.stateNotNeeded` | `true` | Home is always reconstructible from DataStore |
| `MainActivity.excludeFromRecents` | `true` | Home must not appear in recents |
| `MainActivity.clearTaskOnLaunch` | `true` | Re-entering home starts fresh |
| `MainActivity.configChanges` | `orientation`, `screenSize`, `smallestScreenSize`, `screenLayout`, `density`, `uiMode`, `fontScale`, `layoutDirection`, `keyboard`, `keyboardHidden`, `navigation` | Launcher must not recreate on rotation/font/theme changes; the grid re-measures |
| `uses-permission` | **none** | Nothing is requested: no `QUERY_ALL_PACKAGES`, no `BIND_APPWIDGET`, no `INTERNET`, no storage |

**Forbidden by contract**

- No `AppWidgetHost`, `AppWidgetManager`, `AppWidgetProviderInfo`,
  `requestPinAppWidget`, `ACTION_APPWIDGET_*` handling.
- No widget picker, resizer, stack or preview screen.
- No `ACTION_CONFIRM_PIN_APPWIDGET` acceptance (see §4).
- No `QUERY_ALL_PACKAGES`; no `<queries>` broadening beyond what launch-by-package
  verification requires.

---

## 2. Home role

| Step | API | Contract |
|---|---|---|
| Check | `RoleManager.isRoleAvailable(ROLE_HOME)` then `isRoleHeld(ROLE_HOME)` | On every `onStart`; drives `HomeUiState.isDefaultLauncher` |
| Request | `RoleManager.createRequestRoleIntent(ROLE_HOME)` via `ActivityResultContracts.StartActivityForResult` | Single primary action on the role screen |
| Fallback | `Settings.ACTION_HOME_SETTINGS` (API < 29 or role unavailable) | Secondary text link |
| Denied | Role not held on resume | Role screen remains; grid stays non-interactive behind it |

`minSdk = 29` makes `RoleManager` the only path; `ACTION_CHANGE_DEFAULT` is not
used.

---

## 3. Installed-app source

**Input**: `LauncherApps`
**Output**: `Flow<Set<InstalledApp>>`, errors surfaced as `AppSourceError` states.

| Operation | Call | Rules |
|---|---|---|
| Profiles | `getProfiles()` | Skip profiles where `isProfileAccessible` is false; include work/secondary users |
| List | `getActivityList(null, user)` | Called on `Dispatchers.IO`; may throw `IllegalStateException` when a profile is locked → retry on next callback, never crash |
| Filter | keep only packages where `PackageManager.getLaunchIntentForPackage` resolves | Drops synthesized app-details entries and libraries |
| Deduplicate | by `AppKey` | One entry per activity per profile (I1) |
| Badging | `LauncherActivityInfo.getBadgedIcon(density)` | Must be called with user unlocked; profile badge included for work apps (FR-018) |
| Label | `getLabel()` | Empty → `packageName` |

**Callbacks** (`LauncherApps.Callback`, registered on `onStart`, unregistered on
`onStop` to avoid leaks):

| Callback | Effect |
|---|---|
| `onPackageAdded` | refresh set → `appendNewApp` for genuinely new `AppKey`s (FR-013) |
| `onPackageRemoved` | refresh set → `removeApp` + compaction (FR-011) |
| `onPackageChanged` | refresh flags; refresh icon if `lastUpdateTime` changed; keep cell (edge case) |
| `onPackagesSuspended` / `onPackagesUnavailable` | mark apps suspended/unavailable; no layout change |
| `onPackagesUnsuspended` / `onPackagesAvailable` | clear flags |
| Profile add/remove (`ACTION_MANAGED_PROFILE_ADDED/REMOVED`) | full refresh; newly visible apps append; removed profile's apps are removed |

Reconciliation on every emission: layout `AppKey`s not present in the set are
removed exactly once; apps present with no layout slot are appended. This is the
only path that guarantees SC-003.

---

## 4. Launcher responsibilities Android expects

| Request | Handling |
|---|---|
| `LauncherApps.ACTION_CONFIRM_PIN_APPWIDGET` | **Declined and ignored.** No dialog, no widget added, no error shown (FR-014). App stays responsive |
| `ACTION_CONFIRM_PIN_SHORTCUT` | Acknowledged minimally: no shortcuts are rendered on the home screen; request is ignored |
| `ACTION_MAIN`/`CATEGORY_HOME` from system | Render home on the saved page |
| `ACTION_MY_PACKAGE_REPLACED` | Re-read layout; icons reload |
| `ACTION_CONFIGURATION_CHANGED` / locale change | Re-measure grid; re-resolve labels |
| `ACTION_USER_UNLOCKED` / `ACTION_USER_LOCKED` | Re-query profiles after unlock; show placeholders when locked |
| `ACTION_LOCALE_CHANGED` | Labels re-resolve; layout unchanged |

---

## 5. Launch, app info, uninstall

| Action | API | Failure contract |
|---|---|---|
| Launch | `LauncherApps.startMainActivity(component, user, sourceBounds, opts)` with icon bounds | `ActivityNotFoundException` / `SecurityException` → snackbar "Can't open <label>", stay home (FR-016) |
| App info | `LauncherApps.startAppDetailsActivity(component, user, sourceBounds, null)` | Same |
| Uninstall | `Intent(ACTION_DELETE, "package:<pkg>")` with `FLAG_ACTIVITY_NEW_TASK`, no extras | User cancels → no layout change; failure → snackbar |

Never call `startActivity` directly for another profile.

---

## 6. Persistence contract

| Aspect | Contract |
|---|---|
| Storage | DataStore Preferences, one key `layout_snapshot` holding JSON (schema v1) |
| Write | Whole document, serialised, after every completed transition; debounced 0 ms (must be durable before the user can kill the process) |
| Read | On `Application` start, off main thread; blocking first frame is allowed only for the empty-layout fallback |
| Atomicity | DataStore guarantees single-document atomicity; migrations are pure functions |
| Backup | Layout excluded from Android auto-backup (`android:allowBackup` data extraction rules) |
| Size budget | ≤ 256 KB for 500 apps across 25 pages; screenshot test asserts a serialised 100-app layout stays under 64 KB |

---

## 7. Performance contract

| Metric | Target | Measured by |
|---|---|---|
| Frame time while swiping | p99 ≤ 16.6 ms on a mid-range reference device | Macrobenchmark `StartupTimingMetric`/`FrameTimingMetric` |
| Page settle | ≤ 300 ms (SC-005) | Macrobenchmark + Compose UI test timeout |
| First frame cold | ≤ 900 ms; warm ≤ 400 ms | Macrobenchmark `StartupTimingMetric` |
| Icon load | cache hit on scroll-back; no main-thread disk or package-manager IO | StrictMode in debug + benchmark |
| Memory | icon LruCache ≤ `0.05 × maxMemory` | Debug inspection |
| Recomposition | no icon recomposition on page swipe; `@Immutable` UI models; keys stable | Compose layout inspector + benchmark |

---

## 8. Test-facing contract

| Observable | Exposed as |
|---|---|
| Grid cells | `testTag = "cell_<page>_<index>"` |
| Icon | `testTag = "icon_<stableId>"` + `contentDescription = <label>` |
| Dock slot | `testTag = "dock_<index>"` |
| Page dots | `testTag = "dots"`, current index in semantics |
| Folder overlay | `testTag = "folder_overlay"`, `contentDescription = folder name` |
| Role screen | `testTag = "role_screen"` |
| Snackbar | `testTag = "snackbar"` |

Instrumented tests drive the launcher through these tags only; they must not
depend on colours, icon bitmaps or internal state.
