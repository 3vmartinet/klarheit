# Quickstart: Spacious Black Home Grid

**Feature**: `002-spacious-dark-grid` | **Date**: 2026-12-10

Runnable validation path for the 4 × 4 grid, vertical spacing, two-line white
labels, black home surface, and default dock app resolution. Contracts:
[home grid](./contracts/home-grid-contract.md),
[dock defaults](./contracts/dock-defaults-contract.md). Model:
[data-model.md](./data-model.md).

---

## 1. Prerequisites

| Requirement | Value | Verify |
|---|---|---|
| JDK | **21** (Robolectric refuses to create the SDK 36 sandbox on 17) | `java -version` |
| Android SDK | platform 37, build-tools 37.0.0 | `ls "$ANDROID_HOME/platforms"` |
| Device/emulator | API 36+; physical Pixel preferred for screenshots | `adb devices` |
| Gradle | wrapper only (9.9.3) | `./gradlew --version` |

```bash
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 21)}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
java -version                              # must report 21
```

---

## 2. Build, unit tests and goldens

```bash
./gradlew :app:assembleDebug --console=plain
./gradlew :app:testDebugUnitTest --console=plain
./gradlew :app:verifyRoborazziDebug --console=plain
```

Expected: `BUILD SUCCESSFUL`; the JVM suite covers 4 × 4 metrics, 16-cell
packing, dock defaults/fallback, two-line label clearance, contrast, and
16-cell snapshot bounds.

After updating metrics, colours, and two-line labels, regenerate the goldens
once and inspect every diff before committing:

```bash
./gradlew :app:recordRoborazziDebug --console=plain
ls app/src/test/screenshots/                     # 16 updated + home_longnames_393x852
```

---

## 3. Install and become the home app

```bash
./gradlew :app:installDebug --console=plain
adb shell cmd role add-role-holder android.app.role.HOME dev.klarheit.launcher
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

Expected: pure black home screen, 4 × 4 grid, white two-line-capable names,
four dock icons, light status/navigation bar icons.

---

## 4. Device scenarios

### V1 — Grid shape and vertical spacing (P1, FR-001/002/004, SC-001/002)

Numeric proof, no device needed:

```bash
./gradlew :app:testDebugUnitTest --tests '*IosGridMetricsTest' --console=plain
```

Expected at `393 × 852`: 4 columns × 4 rows, 16 cells; `columnPitch = 84.9 pt`
and `iconEdge = 60.3 pt` (horizontal size/gaps unchanged from 001), while
`rowPitch = 159.5 pt` (versus `84.9 pt` in 001, **+87.9%**, floor +25%).

Visual check:

```bash
adb exec-out screencap -p > /tmp/grid.png
```

- Exactly 4 columns and 4 rows; no fifth or sixth row.
- Icons top-left anchored; a partly empty last row leaves remaining cells empty.
- Vertical spacing between rows is noticeably larger than the 4 × 6 grid.

### V2 — Two-line centred labels and clearance (P2, FR-005/006/007, SC-003/004)

```bash
adb exec-out screencap -p > /tmp/labels.png
```

- Short names stay on a single centred line.
- Long names wrap onto two centred lines; a third line never appears; excess text
  on line 2 ends with `…`.
- Reserved clearance below two-line labels is `62.2 pt` at `393 × 852`
  (`fontScale = 1`, floor `6.0 pt`) and `29.1 pt` at `fontScale = 2.0`.

### V3 — Black surface, white names, system bars (P3, FR-008/009/010/011, SC-005/006)

```bash
adb shell cmd uimode night no
adb exec-out screencap -p > /tmp/light.png
adb shell cmd uimode night yes
adb exec-out screencap -p > /tmp/dark.png
```

Both screenshots show pure `#000000` background, pure `#FFFFFF` names, white
page dots, and light status/navigation bar icons. `ContrastTest` asserts
`#FFFFFF` on `#000000` = `21:1`.

### V4 — Paging boundary and page indicator (P1, FR-012, SC-009)

Installed-app boundary with 4 dock slots: **20 apps = 1 page** (4 dock + 16
grid) and **21 apps = 2 pages** (4 dock + 16 + 1).

```bash
./gradlew :app:testDebugUnitTest --tests '*LayoutEnginePackTest' --console=plain
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=dev.klarheit.launcher.HomePagingTest
```

### V5 — Default dock apps on fresh install (FR-003)

Clear app data before launching so no persisted layout exists:

```bash
adb shell pm clear dev.klarheit.launcher
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

- Dock slots `0..3` show **Telephone**, **SMS**, **Web browser**, and **Music
  player** in order, using the user's configured default app when set, else a
  matching installed app, and filling any missing category with the next
  available installed app.
- None of the 4 docked apps are duplicated in the grid pages.

### V6 — Persistence & existing interactions (P4, FR-013/014, SC-007/008)

- Arrange icons, folders, pinned gaps, and dock apps; force-stop or reboot;
  verify all items, gaps, folders, and dock slots restore with zero loss or
  reordering (`LayoutSnapshotTest` verifies 100-app persistence across 6 pages).
- Tap launch, 300 ms long-press menu, drag/drop, folder creation, dock full
  snackbar, accessible Move dialog (`0..15`), and reduced-motion mode all pass.

### V7 — Landscape, 200% fonts, RTL (FR-016, SC-004)

```bash
adb shell settings put system user_rotation 1
adb shell settings put system font_scale 2.0
adb shell cmd locale set-app-locales dev.klarheit.launcher --locales ar
adb exec-out screencap -p > /tmp/edge.png
```

- Landscape: still 4 × 4; icons shrink (`~38.7 pt` at `fontScale = 1`,
  `~29.6 pt` at `fontScale = 2.0`), maintaining ≥ `4 dp` clearance above dots
  and dock.
- RTL: fill order mirrors right-to-left; labels stay centred.

Reset afterwards:

```bash
adb shell settings put system user_rotation 0
adb shell settings put system font_scale 1.0
adb shell cmd locale set-app-locales dev.klarheit.launcher --locales ""
```

### V8 — Open folder popup & dialogs (FR-015)

- Open a folder: the popup card keeps the system `MaterialTheme` surface and
  one-line app names; the home grid behind it stays black, and the folder icon
  name on the home grid uses two-line centred white text.

---

## 5. Automated suites

```bash
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 21)}"
./gradlew :app:checkNoWidgetSupport --console=plain
./gradlew :app:testDebugUnitTest --console=plain
./gradlew :app:verifyRoborazziDebug --console=plain
./gradlew :app:connectedDebugAndroidTest --console=plain
./gradlew :benchmark:connectedBenchmarkAndroidTest --console=plain
```

Expected: all green, and macrobenchmark maintains the 001 budgets (p99 frame
time ≤ 16.6 ms, page settle ≤ 300 ms, cold first frame ≤ 900 ms, warm ≤ 400 ms).
