# Research: Home Gestures, Safe and Ordering Fixes

## R1. Safe storage

- **Decision**: add `safe: List<AppKey>` to `HomeLayout`, kept in the order apps were added
  (oldest first). The snapshot gets `safe: List<AppKeyRecord> = []` and `CURRENT_VERSION = 3`.
  - v1/v2 documents decode as v3 with an empty Safe.
  - `validate()` requires every app once across the grid, dock, folders and the Safe.
  - `allApps` includes the Safe, so `reconcile` never re-inserts a Safe app.
  - `removeApp` also removes from the Safe.
- **Rationale**:
  - A separate list keeps the Safe off pages and the dock by construction (FR-013).
  - The Undo copy (007) is a whole snapshot, so FR-016's Undo needs no extra work.
  - The version bump makes a 007 build read the document as `NewerVersion` (read-only) instead
    of silently dropping `safe` (it decodes with `ignoreUnknownKeys`) and then re-inserting
    those apps on the grid when it saves.
- **Alternatives considered**:
  - A `Folder` with a reserved id that no page references: this breaks `validate` I2 (every
    folder is referenced once) and invites UI code to treat it as a normal folder.
  - Keeping v2 with an optional field: an older build would leak the hidden apps back onto the
    grid.

## R2. Safe unlock

- **Decision**: use the platform `android.hardware.biometrics.BiometricPrompt`, behind a
  `SafeAuthenticator` interface (`suspend fun authenticate(): SafeAuth` returning `Granted`,
  `Denied` or `NoLock`).
  - API 30+: `setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)`.
  - API 29: `setDeviceCredentialAllowed(true)`.
  - `KeyguardManager.isDeviceSecure == false` → `NoLock`, and the Safe opens without a prompt
    (spec assumption).
  - Title "Open Safe", no negative button (the credential option provides cancel).
- **Rationale**:
  - The platform class works with the existing `ComponentActivity`. `androidx.biometric`
    needs a `FragmentActivity` and adds a dependency.
  - The device credential satisfies "PIN, pattern, password or fingerprint" (FR-014).
- **Alternatives considered**:
  - `KeyguardManager.createConfirmDeviceCredentialIntent`: deprecated, and has no biometrics.
  - Our own PIN: rejected by the spec.
- **Ownership (amended 2026-12-11)**: the view model never holds the authenticator, because it
  outlives the activity. `onSafeRequested()` only sets `safeUnlocking`. `MainActivity` sees that
  flag through a small `SafeUnlockDriver` (shared with the connected test, which plugs in a fake
  authenticator), runs `PlatformSafeAuthenticator(this)` in its `lifecycleScope` and reports
  the result
  with `viewModel.onSafeAuthResult(result)`. If the activity is destroyed mid-prompt, it reports
  `Denied`. A result that arrives when not unlocking is ignored.
- **ON_STOP while unlocking**: it does not cancel the unlock. On API 29 the credential screen is
  a separate activity that stops the launcher, so cancelling on `ON_STOP` would drop every PIN
  unlock. Screen-off and an app switch cancel the prompt itself (`onAuthenticationError`), which
  is reported as `Denied`. Only an Open Safe closes on `ON_STOP`. Device checks run on the API 37
  emulator; API 29 is covered only by the JVM test of this rule.
- **Testing**:
  - JVM and connected tests call `onSafeAuthResult` directly (fake authenticator in the
    activity-less test hosts).
  - The emulator check sets a PIN with `adb shell locksettings set-pin 1234`, types it with
    `adb shell input text 1234` plus Enter, and clears it afterwards with
    `locksettings clear --old 1234`.

## R3. Uninstallable apps

- **Decision**: `InstalledApp.canUninstall = (applicationInfo.flags and FLAG_SYSTEM) == 0`, read
  in `LauncherAppsSource` from `LauncherActivityInfo.applicationInfo`.
  - Updated system apps (`FLAG_UPDATED_SYSTEM_APP`) count as system apps: the system dialog
    would only offer to remove updates.
- **Rationale**: FR-011 hides "Uninstall" when it cannot work.
- **Alternatives considered**: always show it and let the system refuse; that is confusing.

## R4. Double exit animation

- **Finding**: an emulator recording (gesture navigation, `build/008/anim/gesture_sheet2.png`)
  shows the sequence on a return home:
  1. the system shrinks the app window to the screen centre and fades it out;
  2. the wallpaper shows alone for about 0.7 s;
  3. the home screen appears;
  4. `ReturnZoomOverlay` draws a full-screen card and shrinks it into the icon.

  The card is driven only by `onWindowFocusChanged(true)` with a pending launch record, and
  the record is consumed once (`HomeViewModel.onLauncherVisible`), so the card itself plays once.
- **Decision** (spec clarification): delete `ReturnZoomOverlay`. `decideReturn` returns
  `ReturnAnimation.Bounce(origin, app)` or `None`, reusing the existing stale, size and bounds
  checks.
  - `None` covers: no record, a stale record (older than `RETURN_RECORD_MAX_AGE_MS`, 30 min, or
    after a configuration change; unchanged from 006), an
    app moved since launch, an origin not on the shown page, an app launched from the Safe, or
    animations off.
  - For `Bounce`, the icon at the origin scales 1.0 → 1.12 → 1.0 over 300 ms (amended 2026-12-11 from 360 ms: frame start-up added about 90 ms, so 360 ms ended after the 400 ms limit): the grid icon,
    the dock icon (`DockRow` in `PageGrid.kt`), or, for `InFolder` origins, the app's icon in
    the folder, which 006 keeps open across a launch (the existing `InFolder` visibility check
    stays). Then
    `onReturnAnimationFinished` resets the state.
- **Rationale**: a non-system launcher cannot register remote transitions
  (`START_TASKS_FROM_RECENTS` and the shell transition APIs are signature-protected), so the
  system animation cannot be removed or aimed at the icon.
- **Alternatives considered**:
  - `overridePendingTransition(0, 0)` in `onNewIntent`: it does not affect the gesture go-home
    transition, and `overrideActivityTransition` (API 34+) only affects our own activity.
  - A card that starts where the system animation ends: the 0.7 s wallpaper gap separates them
    anyway.
- **Observation (out of scope)**: the 0.7 s wallpaper-only gap is the system's handling of a
  non-recents home; it is noted, not changed.

## R5. Telling double from triple taps

- **Decision**: a pure `TapSequence` (no Android types) receives
  `tap(uptimeMillis, position)` and emits `Double` or `Triple` through a callback.
  - Taps join a sequence if each comes within `doubleTapTimeoutMillis` (300 ms, from
    `ViewConfiguration`) of the previous one and within `doubleTapSlop` (100 dp) of the first.
  - A third tap emits `Triple` at once.
  - After a second tap, a coroutine waits for the rest of the window. If no third tap comes,
    it emits `Double`, so the worst case is 300 ms wait + 100 ms scroll = 400 ms after the second tap (SC-002 allows 500 ms). Amended 2026-12-11 from 150 ms: on the emulator, frame overhead pushed 300 + 150 to 476–584 ms.
  - `reset()` runs when edit mode, a drag, an open folder, the Safe or a menu starts (FR-003).
- **Feeding it**: the existing `detectTapGestures` on empty cells and the band get an `onTap`
  that forwards to it. They have no `onDoubleTap`, so `onTap` fires immediately on release.
  The same goes for empty dock slots in `DockRow`, which already open the empty-area menu on a
  long press. Taps on app icons, folders and dock icons never reach it (FR-001, US3 scenario 4).
- **Pager**: `Double` with `currentPage > 0` calls `pagerState.animateScrollToPage(0)` with `animationSpec = if (reducedMotion) snap() else tween(durationMillis = 150)` (the default spring settles in 400–500 ms) and
  `onPageChanged(0)`. `Triple` calls `viewModel.onSafeRequested()`.
- **Alternatives considered**: Compose `onDoubleTap`. It has no triple-tap support, and it
  delays every single tap.

## R6. Name order

- **Decision**: `AppOrder.comparator(labelOf: (AppKey) -> String?, locale: Locale)`:
  1. vendor apps first, by package name lowercased (`Locale.ROOT`), then the exact package name
     (unchanged from 007);
  2. other apps by `Collator.getInstance(locale)` at `SECONDARY` strength on the label (with the
     package name as a fallback when there is no label);
  3. then package name, user serial, class name.
  - `AppOrder.comparator` (package-only, 007) stays as the default for pure engine tests, now
    named `AppOrder.byPackage`.
- **Rationale**:
  - `SECONDARY` ignores case but keeps accent order, which matches US4 scenario 2.
  - The label lookup comes from `appsByKey`, which the view model already holds.
- **Alternatives considered**: sorting on `label.lowercase()`. It is wrong for accents and for
  locale rules.

## R7. Default camera

- **Decision**: `DockCategory.CAMERA` replaces `MUSIC_PLAYER`.
  - Primary: `resolveDefaultActivityPackage(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))`.
  - Fallback: any handler of that intent or of `MediaStore.ACTION_IMAGE_CAPTURE`.
  - The manifest `<queries>` gets both actions.
- **Rationale**: this is the intent the system camera shortcut uses, so its default handler is
  the default camera app.
- **Alternatives considered**: matching package names: brittle.

## R8. Folder order is already added order

- **Finding**: in `LayoutEngine`:
  - `moveIntoFolder` appends (`folder.apps + app`);
  - `createFolder` stores the target app first, then the dropped app;
  - removals repack with `packFolderPages`;
  - drops inside a folder are no-ops (`to is SlotLocation.InsideFolder -> layout`).

  So `Folder.apps` is already in added order, and `previewApps = apps.take(9)` is "the 9 added
  first".
- **Decision**: no data change. Only `FolderIcon` changes (2 × 2 for 1–4 apps). Tests pin the
  order rules.

## R9. Dock under the navigation bar

- **Finding**: `HomeSurface` pads everything with `WindowInsets.safeDrawing`, so `DockShelf`'s
  Canvas ends above the navigation bar.
- **Decision**: `DockShelf` takes `bottomExtensionPx = navigationBars.bottom + surface padding
  below the shelf`. The front face (below the lip) is drawn that much further down, past the
  Canvas's own bounds. A layout size would be capped by the padded parent's constraints, but
  drawing is not clipped unless `clipToBounds`/`graphicsLayer(clip = true)` is set. So the
  shelf's measured size stays as it is, and only the drawing reaches the screen edge.
  - **Amended 2026-12-12** (owner feedback): instead of a separate front face below the lip,
    the glass surface itself continues straight down and the front edge (lip and dark line) is
    drawn 2 dp past the bottom of the screen, so the dock overflows the screen border with no
    visible edge.
  - Icons and their hit areas do not move.
  - Gesture handle and 3-button bar: the system draws them above app content.
- **Testing**: a Roborazzi golden with a fake 48 dp navigation-bar inset, and emulator
  screenshots in both navigation modes (`cmd overlay enable
  com.android.internal.systemui.navbar.threebutton`, then back to gestural).
