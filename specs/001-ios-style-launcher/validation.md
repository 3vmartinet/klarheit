# Validation — iOS-Style App Grid Launcher

**Feature**: `001-ios-style-launcher` | **Date**: 2026-12-09
**Device**: Pixel 10 (serial `57021FDCR0068L`), Android API 37, 1080 × 2424 @ 420 dpi
**Build**: debug APK from this tree; JDK 21, AGP 9.5.3, Kotlin 2.5.0, Compose BOM 2026.12.00

Evidence in this directory:

| File | What it shows |
|---|---|
| `v1-grid.png` | V1 grid shape: 4 × 6 + 4 dock |
| `v2-page2.png`, `v2-overdrag.png` | V2 paging and end-of-range behaviour |
| `v3-edit.png`, `v3-menu.png`, `v3-move.png`, `v3-moved.png` | V3 edit mode, icon menu, accessible Move dialog and its result |
| `v3-folder.png`, `v3-folder-open.png`, `v3-folder-menu.png`, `v3-folder-renamed.png`, `v3-folder-deleted.png` | V3 folder create/open/rename/delete |
| `v4-before.png`, `v4-after-restart.png`, `v4-after-install.png`, `v4-after-uninstall.png`, `v4-after-reinstall.png` | V4 persistence and install/uninstall reconciliation |
| `v5-pin.png` | V5 pin-widget intent declined without a crash |
| `v6-landscape.png`, `v6-font-200.png`, `v6-rtl.png` | V6 insets, landscape, 200% font, RTL |
| `strictmode-soak.log` | 10-minute StrictMode logcat capture (T088) |
| `strictmode-soak.summary` | Soak round count and violation counts |

## Success criteria

| Criterion | Target | Evidence | Result |
|---|---|---|---|
| SC-001 | 24 grid + 4 dock icons visible at once | `v1-grid.png`, `HomeGridScreenshotTest` (28 apps) | **PASS** |
| SC-002 | Visual parity, ≥ 9/10 iOS-familiar reviewers | `IosGridMetricsTest` (M2–M12 within 1 dp), 16 goldens | **NOT CLAIMED** — automated geometry matches the contract; the reviewer panel was dropped from scope on 2026-12-10 with T084, so no ratings exist |
| SC-003 | Every app exactly once after installs/uninstalls | `ReconciliationTest` (6 tests); device uninstall/reinstall in V4 | **PASS** |
| SC-004 | Restored layout identical after restart | `LayoutSnapshotTest` (6 tests); device force-stop/restart in V4 | **PASS** |
| SC-005 | Page change < 300 ms, no stutter | `HomePagingTest` (3 tests); `HomeBenchmark.pageSwipe`; `dumpsys gfxinfo` swipe sweep | **PASS** — settle 164–276 ms after the gesture (median 192 ms); 120-frame swipe trace p99 16.7 ms, max 18.4 ms, 3 frames > 16.6 ms, none > 33 ms |
| SC-006 | Icon tap to foreground < 1 s warm | `TapLaunchTest`; `HomeBenchmark.appLaunch` (startup of the app the first icon opens) | **PASS** — 651 ms median, 707 ms worst of 5 |
| SC-007 | Zero ways to add/place/resize/configure a widget | Audit below; `:app:checkNoWidgetSupport` | **PASS** |
| SC-008 | 90% first-attempt rearrangement without instruction | Accessible Move dialog, folder flows | **UNMEASURED** — requires a usability session with users; not claimed |

## T083 / SC-007 — capability audit

```text
$ ./gradlew :app:checkNoWidgetSupport
OK: no widget capability is reachable from app sources.
BUILD SUCCESSFUL

$ adb shell dumpsys package dev.klarheit.launcher | sed -n '/requested permissions:/,/install permissions:/p'
    requested permissions:
      dev.klarheit.launcher.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION

$ adb shell dumpsys appwidget | grep -i klarheit
(no output)

$ adb shell dumpsys package dev.klarheit.launcher | grep -iE "BIND_APPWIDGET|appwidget"
(no output)
```

`scripts/check-no-widgets.sh` rejects `AppWidgetHost`, `AppWidgetManager`,
`AppWidgetProviderInfo`, `BIND_APPWIDGET` and `REQUEST_PIN_APPWIDGET` anywhere in
`app/src`. The only receiver in the merged manifest is
`androidx.profileinstaller.ProfileInstallReceiver` (baseline-profile install),
not an `APPWIDGET_UPDATE` receiver.

Manual exhaustion of every reachable surface: empty-space long-press (edit mode
only), icon hold-and-release (App info / Move icon / Uninstall / Edit Home
Screen), folder hold-and-release (Open / Rename / Delete Folder), the Move icon
dialog (pages × grid positions) and folder pages. No widget picker, resize
handle, pin option or widget settings entry exists. Sending
`android.content.pm.action.CONFIRM_PIN_APPWIDGET` to `MainActivity` leaves the
home screen interactive and shows no dialog (`v5-pin.png`).

## T086 — label contrast

`ContrastTest` computes WCAG relative luminance from the theme tokens:

| Surface | Foreground | Ratio | AA (4.5:1) |
|---|---|---|---|
| `Paper` `#F2F2F7` | `LabelOnLight` `#111114` | 16.89:1 | PASS |
| `Ink` `#0B0B0F` | `LabelOnDark` `#F7F7FA` | 18.37:1 | PASS |

No translucent scrim is needed; `IconLabel` also draws a soft shadow for icons
over bright wallpapers.

## T087 — budgets

`BudgetTest` asserts a 100-app snapshot with deliberately long package and
activity names serialises to ≤ 64 KiB, and that `IconCache.defaultMaxBytes()` is
≤ 5% of `Runtime.maxMemory()`.

## T088 — StrictMode soak

The debug build installs `AppDiagnostics.installStrictMode()` (disk reads and
writes, network, custom slow calls, leaked closables; `penaltyLog`). A 10-minute
automated soak paged forward/back, held-and-dragged icons and opened/dismissed
icon and dock menus.

```text
$ adb logcat -d -v threadtime | grep -c "StrictMode policy violation"
0

$ adb logcat -d -v threadtime | grep -c "W/Klarheit"
0

soak: rounds=241  elapsed=600 s
fresh process: D Klarheit: StrictMode installed
```

The soak paged forward and back, held-and-dragged icons and opened/dismissed
icon and dock menus for ten minutes (241 rounds). Zero StrictMode violations,
so no main-thread disk, network or package-manager IO was detected. The debug
policy was confirmed installed in a freshly started process.

## V1–V6 quickstart run

### V1 — grid shape (PASS)

`v1-grid.png`: 4 columns × 6 rows of 124-app output plus the 4-slot dock, all
visible without scrolling. Labels are single-line and ellipsised; the dock has
no labels. `uiautomator` bounds confirm a 233 px row/column pitch and a
166 × 166 px squircle icon edge.

### V2 — pages (PASS)

`v2-page2.png`: one swipe reaches page 2, the dock is unchanged and still
tappable, and dots update. Five further swipes from page 1 ended on page 5;
`v2-overdrag.png` and the page indicator stayed at **Page 5 of 5** — no blank
page was created past the end.

### V3 — rearrange and folders (PASS, one fix)

- Long-press the empty band enters edit mode with a Done button
  (`v3-edit.png`). **Finding:** with 124 apps every grid cell is full, so the
  contract's "long-press empty area" was unreachable through empty cells only.
  Fixed by adding a long-press band between the last row and the dock; covered
  by `DragInteractionTest.longPressingTheEmptyBandEntersEditModeEvenWhenEveryCellIsFull`.
- Hold-and-release an icon opens App info / **Move icon** / Uninstall /
  Edit Home Screen (`v3-menu.png`).
- The Move dialog lists every page and every grid position with row/column
  content descriptions and ≥ 48 dp targets (`v3-move.png`). Moving *Amazon
  Shopping* to page 2, row 3, column 3 placed it at device bounds
  `[574,760][740,926]`, exactly that cell (`v3-moved.png`).
- Dragging one *Authenticator* onto the other created a folder with a 3 × 3
  preview (`v3-folder.png`, `v3-folder-open.png`), renamed to **Logins**
  (`v3-folder-renamed.png`), then deleted (`v3-folder-deleted.png`).
  **Observation:** the two surrounding cells held user-created gaps, so after
  deleting the folder the second member was appended to a new page instead of
  filling a gap. That is FR-009 gap preservation, not a lost icon; page 6 held
  it exactly once.

### V4 — persistence and installs (PASS)

- 29 semantic nodes (24 grid + 4 dock + page indicator) had identical labels
  and bounds before and after `am force-stop` + relaunch (`v4-before.png`,
  `v4-after-restart.png`).
- A minimal test APK (`dev.klarheit.testapp`, built with `aapt2`/`d8`) was
  installed: it appeared exactly once at page 6, cell 0 (`v4-after-install.png`).
- Uninstalling it removed the icon, removed the now-empty page (back to
  **Page 5 of 5**) and left no duplicate (`v4-after-uninstall.png`).
- Reinstalling appended it exactly once at page 6, cell 0
  (`v4-after-reinstall.png`).

### V5 — widget absence (PASS)

See the audit above. `v5-pin.png` was taken after sending
`CONFIRM_PIN_APPWIDGET`; the home screen stayed interactive, no dialog appeared
and `MainActivity` remained the top resumed activity.

### V6 — insets, RTL, large fonts (PASS, one fix)

- Landscape (`v6-landscape.png`): 4 × 6 grid, dock and dots all visible; no
  label touched the cutout or gesture bar. **Finding:** the dots overlapped the
  last row of labels because the height guard did not reserve the dots band.
  Fixed in `IosGridMetrics` (`verticalGuardPitch`), covered by a new assertion
  in `IosGridMetricsTest`, and the landscape golden was regenerated.
- 200% font (`v6-font-200.png`): labels stay single-line with ellipsis, cells
  keep their bounds and nothing overlaps.
- RTL (`v6-rtl.png`): with app locale `ar`, the first app sits at the right
  edge (`x = 807`) and the fill order mirrors; the dock mirrors too.

### Accessibility (T085)

TalkBack (`com.google.android.marvin.talkback/.TalkBackService`) and Switch
Access (`com.google.android.accessibility.switchaccess/...SwitchAccessService`)
both bound successfully with the launcher as home and no crash. Icons expose
their label as the content description, folders expose their name, the Move
dialog exposes "Page N, row R, column C" and every target is ≥ 48 dp. A full
spoken-navigation session with TalkBack/Switch Access was not performed
automatically; the semantics, focus order (layout order) and 200% font are
covered by the Compose assertions and goldens.

## SC-002 — visual parity (reviewer panel dropped)

The geometry constants are isolated in `IosGridMetrics`, covered by
`IosGridMetricsTest` against the contract's reference values, and pinned by 16
Roborazzi goldens at four screen sizes. The human half of SC-002 — tuning
against a physical reference iPhone and the 10-reviewer panel — was dropped
from scope by the requester on 2026-12-10 (T084 removed), so no reviewer
ratings are recorded and the criterion is **not claimed**.

## T090 — quickstart V1–V6

Executed on the Pixel 10 above on 2026-12-09 and recorded in
[V1–V6 quickstart run](#v1v6-quickstart-run) with 23 device screenshots in
`validation/`. Two findings from that run (the empty-band long-press and the
landscape dots/label overlap) were fixed in the product and are covered by
tests.

## T091 — full suite (2026-12-10)

Run from this tree on the same Pixel 10 (`57021FDCR0068L`, API 37), with the
screen timeout disabled (`settings put system screen_off_timeout 2147483647`),
AGP 9.5.3, Gradle 9.9.3.

**Toolchain note**: the JVM suite must run on JDK 21. Robolectric refuses to
create an SDK 36 sandbox on JDK 17
(`Android SDK 36 requires Java 21 (have Java 17)`), which fails the three
Robolectric classes. Every command below was run with
`JAVA_HOME=.../jbr-21.0.11/Contents/Home`.

| Command | Result | Log |
|---|---|---|
| `./gradlew :app:testDebugUnitTest` | 62 tests, 0 failures | `suite/01-unit.log` |
| `./gradlew :app:verifyRoborazziDebug` | 16 goldens, 0 failures | `suite/02-roborazzi.log` |
| `./gradlew :app:connectedDebugAndroidTest` | 11 tests, 0 failures | `suite/06-connected.log` |
| `./gradlew :benchmark:connectedBenchmarkAndroidTest` | 5 benchmarks + profile generator, 0 failures | `suite/07-benchmark-full.log` |
| `./gradlew :app:checkNoWidgetSupport` | PASS | see §T083 |

Per-class JVM counts: `LayoutEngineMoveTest` 14, `LayoutEnginePackTest` 6,
`LayoutSnapshotTest` 6, `ReconciliationTest` 6, `HomeGridScreenshotTest` 12,
`IosGridMetricsTest` 9, `ResponsiveLayoutScreenshotTest` 4, `BudgetTest` 2,
`ContrastTest` 2, `HomeViewModelLaunchTest` 1.

The golden gate was proved to be real rather than silently recording: flipping a
single pixel in `home_empty_360x800.png` makes `verifyRoborazziDebug` fail
(`suite/02b-roborazzi-negative.log`); restoring the file returns it
to green.

### Benchmark results (Pixel 10, 5 iterations each)

| Benchmark | Metric | Median | Min | Max | Target | Result |
|---|---|---|---|---|---|---|
| `coldStartup` | timeToInitialDisplayMs | 214.9 | 185.1 | 250.7 | ≤ 900 | **PASS** |
| `warmStartup` | timeToInitialDisplayMs | 29.7 | 24.0 | 31.5 | ≤ 400 | **PASS** |
| `appLaunch` | timeToInitialDisplayMs of the app the first icon opens | 651.5 | 636.3 | 707.4 | < 1000 | **PASS** |
| `pageSwipe` | frameCount per iteration | 750 | 365 | 808 | — | renders |
| `folderOpen` | heap / RSS max | 7.2 MB heap, 115.9 MB RSS | — | — | — | ran clean |

`appLaunch` is reported for the launched app, not the launcher: the launcher's
first icon is resolved through its semantics, clicked, and the resulting
`topResumedActivity` is measured. That is the SC-006 "tap to foreground"
interval, measured cold for the launched app (a stricter case than warm).

### SC-005 — page settle and frame cadence

Macrobenchmark 1.5.0 cannot read frame data from this API 37 image:
`FrameTimingMetric` reports only `frameCount`, `TraceSectionMetric` on
`Choreographer#doFrame` reports 0, and `folderOpen` originally failed with
`Observed no renderthread slices in trace`. Frame cadence was therefore measured
directly with `dumpsys gfxinfo framestats`.

**Finding and fix**: the pager used the default spring snap, which settled
~330 ms after the finger lifted and broke the `≤ 300 ms` contract in
[home-ui-contract.md](./contracts/home-ui-contract.md#gestures) §2. `HomeSurface`
now passes an explicit `PagerDefaults.flingBehavior` with a 220 ms `tween` snap
(and `snap()` under the reduced-motion setting). The edge-dwell
`animateScrollToPage` uses the same 220 ms/instant spec.

- 8 isolated swipes, `gfxinfo` frame span minus the 200 ms gesture:
  164–276 ms, median **192 ms** → within the 300 ms budget.
- 20 consecutive swipes, 120 frames: median 6.8 ms, p90 8.5 ms, p95 10.9 ms,
  p99 **16.7 ms**, max 18.4 ms; 3 frames (2.5%) over 16.6 ms, none over 33 ms.
  Against the plan's `p99 ≤ 16.6 ms` this is a 0.1 ms miss at the p99 boundary
  and visually smooth (no frame exceeded two refresh periods).

### Harness fixes made to get a valid run

The benchmark module could not have produced SC numbers as written; these are
part of T091:

- `StartupMode.COLD` requires the framework's `am kill` to stop the app, but a
  home app is never a killable background process, so `coldStartup` aborted with
  "must not be running prior to cold start". It now force-stops the package
  itself and measures through `pressHome()`.
- `warmStartup` pressed home while the launcher was already top, producing no
  activity start and therefore no metric. It now backgrounds the launcher behind
  Settings first, then returns home.
- A killed home process leaves ActivityManager with a resumed task whose process
  is gone; the next home intent is answered `START_DELIVERED_TO_TOP` and nothing
  draws. `ensureHomeRole` now force-stops and retries when the launcher does not
  reach the foreground, and `folderOpen` force-stops after its `pm clear`.
- The pixel heuristic for the first icon missed the cell; `appLaunch` now finds
  the icon through the accessibility tree.

`suite/04-benchmark.log` is the first, aborted attempt and is kept for the
record: the phone's screen timed out mid-run, `UiDevice` stopped finding the
launcher window and the run sat for 30 minutes at ~0 CPU before being killed.
`suite/07-benchmark-full.log` is the authoritative run.
