# Feature Specification: Pre-Opened Liquid Glass Safe

**Feature Branch**: `010-safe-liquid-glass`

**Created**: 2026-12-19

**Status**: Draft

**Input**: User description: "Pre-open the safe on triple-tap, but keep its content hidden/blurred until unlocking happens. That, we can spare the user the animation time of the opening safe. Style the Safe background as a Liquid Glass panel that had refraction and a brushed blur transparent background. Add a "Safe" title on top of it"

## Clarifications

### Session 2026-12-19

- Q: While the Safe is locked and the unlock prompt is showing, what should the panel body display? → A: A single centered frosted lock glyph with no text and no skeleton grid.
- Q: How should the Liquid Glass panel be tinted over the blurred wallpaper? → A: Follow light and dark mode theming (dark smoked glass with light text in dark mode; light frosted glass with dark text in light mode).

### Alignment 2026-12-19

- The frosted backdrop is blurred and theme-tinted; desaturation is not a separate requirement, so US2 scenario 1 now matches FR-006 and the glass model.
- The panel never closes/reopens, scales or slides on reveal. The body swap may use an alpha crossfade of at most 150 ms, and is instant under reduced motion; US1 scenario 2, US2 scenario 5 and FR-004/FR-012 say so explicitly.
- FR-006 describes the brushed grain as being on the glass over the blurred background (not a "brushed version" of the background).
- FR-009 now makes clear that the system unlock result, or the direct reveal when no screen lock is set, is the only way to reveal the contents.
- Development performance checks run on the emulator (`emulator-5554`); the reference phone is only touched for the final release install, per the owner's device rule (see Assumptions).

### Analyze-and-fix 2026-12-19

- The "Safe" title sits above the glass, on the Safe scrim, so its 4.5:1 contrast is measured against the
  theme-matched scrim over the wallpaper, and the labels against the glass (FR-007, SC-008). The scrim now
  follows the theme too (FR-015): a dark veil in dark mode, a light veil in light mode, because a dark title
  over today's black folder scrim would be unreadable.
- Contrast is measured against the worst-case backdrop pixel inside each text's bounds, so the check has a
  defined pass condition over a varying blurred backdrop.
- With no screen lock, the result still arrives a dispatch after the triple tap, so US1 scenario 4 and the
  edge case allow at most one locked frame before the normal reveal.
- FR-012 and SC-004 no longer claim a measurement on the reference phone, which is never benchmarked: the
  60 fps target is checked on the emulator as at most 5% janky frames in `dumpsys gfxinfo`.

### Owner decision 2026-12-19 (T026)

- Q: A reveal renders only about 3 frames, and the overlay's first frames are slow even without any glass, so
  "at most 5% janky frames" cannot hold for it. How should SC-004 judge the reveal? → A: By its slowest frame
  (option A): every reveal frame stays at or under 50 ms (about three refreshes), measured on the emulator
  with the release build over 10 reveals, skipping the first after an install. Scrolling keeps the 5% janky-frame
  limit, measured on the release build (the debug build is not representative). FR-012 and SC-004 now say so.
- The "No apps in Safe" message is part of the themed text (FR-015): today it has no colour and falls
  back to black, which would be unreadable on dark smoked glass.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See the Safe surface while the unlock is still in progress (Priority: P1)

A person triple-taps empty home space. The Safe panel appears immediately, already in place, while the device
unlock prompt is shown on top of it. The panel's contents are hidden: the person sees the glass surface, the
"Safe" title and a single centered frosted lock glyph with no text, but no app icons, labels or counts. If the unlock succeeds (or the
device has no screen lock), the real Safe contents appear in that same panel. If the unlock is denied or
cancelled, the panel closes and the home screen is unchanged.

**Why this priority**: it removes the dead time between the triple tap and the unlock result, which is the
core request. It also keeps the Safe private while the device is still locked.

**Independent Test**: triple-tap empty space with a fake authenticator that waits, verify that the Safe
panel and title exist before the result, that no Safe app tile or label is present, then grant and verify the
contents appear without the panel closing and reopening.

**Acceptance Scenarios**:

1. **Given** the home screen and a locked device, **When** the person triple-taps empty space, **Then** the
   Safe panel and its "Safe" title are on screen before the unlock prompt returns, and the panel shows a single
   centered frosted lock glyph with no text.
2. **Given** the pre-opened locked panel, **When** the unlock is granted, **Then** the real Safe contents
   replace the placeholder in the same panel, without the panel closing, reopening, scaling or sliding (the
   body may alpha-crossfade in at most 150 ms, instantly under reduced motion).
3. **Given** the pre-opened locked panel, **When** the unlock is denied or cancelled, **Then** the panel
   closes and the home screen is unchanged.
4. **Given** a device with no screen lock, **When** the person triple-taps empty space, **Then** no prompt is
   shown and the contents appear in the pre-opened panel at once (the lock glyph may show for at most one
   frame, then the normal reveal of at most 150 ms, instant under reduced motion).
5. **Given** the locked panel, **When** accessibility or test tooling inspects the screen, **Then** no Safe
   app icon, label, badge or count is exposed; the panel is announced as locked.

---

### User Story 2 - Read the Safe as a Liquid Glass panel (Priority: P2)

The Safe looks like a frosted, translucent glass panel floating over the home screen: the wallpaper behind it
is softly blurred and tinted, a fine brushed grain sits on the glass, a bright refraction rim follows the
panel edge, and a large "Safe" title sits above the panel. The glass follows the app's light or dark theme: dark smoked glass with a light title and
light app labels in dark mode, and light frosted glass with a dark title and dark app labels in light mode.
The apps inside stay readable in either mode.

**Why this priority**: it is the visual identity requested for the Safe and makes the pre-opened state feel
intentional rather than like an empty panel.

**Independent Test**: render the locked and revealed Safe over the black and both image backgrounds in both
light and dark modes, then check the goldens: translucent blurred backdrop, visible rim highlights at the
top-left and bottom-right, fine brushed texture, the title above the panel, theme-matched tint and text, and
readable labels inside.

**Acceptance Scenarios**:

1. **Given** any home background, **When** the Safe panel is shown, **Then** the area behind the panel is
   visible but softly blurred and tinted for the active light or dark mode, not an opaque flat card.
2. **Given** the glass panel, **When** it is shown, **Then** a thin refraction rim follows its rounded edge
   with bright highlights at the top-left and bottom-right and fainter sides elsewhere.
3. **Given** the glass panel, **When** it is shown, **Then** a very subtle brushed grain is visible at normal
   viewing distance without obscuring the contents.
4. **Given** the Safe in light or dark mode over an image wallpaper, **When** the contents are revealed,
   **Then** the "Safe" title and app labels remain legible in that mode's text color.
5. **Given** reduced motion, **When** the Safe opens or reveals, **Then** no shimmer, slide, scale or
   crossfade animation plays.
6. **Given** the Safe is open, **When** the system switches between light and dark mode, **Then** the glass
   tint, title and app labels update without closing the Safe or asking to unlock again.

---

### User Story 3 - Keep the existing Safe lifecycle intact (Priority: P3)

Putting apps in the Safe, removing them, launching them, Reset/Undo and leaving the home screen keep working
exactly as before. A launch from the Safe closes it; the Safe closes when the home screen is left; the
unlock prompt is never cancelled by the home screen going to the background.

**Why this priority**: the new pre-open state must not weaken the existing privacy and lifecycle rules.

**Independent Test**: run the existing Safe flow (put, unlock, launch, close, Reset, Undo) and verify the
panel is pre-opened before each unlock and closes on every existing trigger.

**Acceptance Scenarios**:

1. **Given** an open Safe, **When** an app is launched from it, **Then** the Safe closes and the app
   launches.
2. **Given** the pre-opened locked panel, **When** the device credential screen or biometric prompt moves
   the launcher to the background, **Then** the panel stays prepared and the unlock is not cancelled; the
   result still reveals or closes it.
3. **Given** a revealed Safe, **When** the home screen is left (home gesture, screen off, app switch),
   **Then** the Safe closes.
4. **Given** a revealed Safe, **When** Reset or Undo Reset changes the Safe contents, **Then** the panel
   updates or closes exactly as today.

---

### Edge Cases

- The person triple-taps while the layout is still loading or read-only: the request is ignored as today.
- The person triple-taps again while the panel is pre-opened or unlocking: the second request is ignored.
- The unlock prompt is dismissed with Back: the result is denied, so the panel closes.
- The person taps the locked panel or scrim while the prompt is showing: nothing happens; only the unlock
  result reveals or closes the Safe.
- The device has no screen lock: the panel appears pre-opened and reveals immediately (at most one locked
  frame, then the normal reveal).
- The system switches between light and dark mode while the Safe is open: the glass tint, title and labels
  switch without closing the Safe or re-running the unlock.
- The wallpaper changes while the Safe is open: the blurred backdrop updates without closing the Safe.
- The window rotates or resizes during the unlock: the pre-opened panel and locked state survive; the result
  still reveals or closes it.
- The Safe is empty: the revealed panel shows the existing "No apps in Safe" message inside the glass.
- An app is suspended or belongs to a work profile: the existing dimming and badge behavior applies after
  reveal; nothing about it is visible while locked.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: A triple tap on empty home space MUST make the Safe surface visible immediately, before the
  unlock result, so the panel is already open when the prompt finishes.
- **FR-002**: While the Safe is locked, the surface MUST show the glass panel, the "Safe" title and a single
  centered frosted lock glyph with no text and no skeleton grid; it MUST NOT compose, load or expose any Safe
  app icon, label, badge, count or menu.
- **FR-003**: The existing device unlock (biometric or device credential) MUST still be required before any
  Safe content is shown. With no screen lock, the content is revealed directly.
- **FR-004**: On a successful unlock, the contents MUST be revealed in the already-visible panel. The panel
  MUST NOT close, reopen, scale or slide, and the content reveal may take at most 150 ms (an alpha crossfade
  is allowed) and MUST be instant under reduced motion.
- **FR-005**: On a denied, cancelled or failed unlock, the Safe MUST close and the home screen MUST remain
  unchanged.
- **FR-006**: The Safe panel background MUST be a Liquid Glass surface: translucent, showing a softly
  blurred version of the home background behind it with a fine brushed grain on the glass, a thin
  refraction rim whose highlights follow the panel's rounded edge, and a soft drop shadow.
- **FR-007**: The Safe panel MUST be legible over black and image wallpapers in both light and dark modes:
  app labels keep at least the launcher's 4.5:1 text-contrast threshold against the glass behind them, the
  "Safe" title (above the glass, on the Safe scrim) keeps 4.5:1 against the theme-matched scrim over the
  wallpaper behind it, and the revealed grid stays readable. Contrast is measured against the worst-case
  backdrop pixel inside each text's bounds.
- **FR-008**: A "Safe" title MUST sit on top of the glass panel (above it, not inside the scrolling content)
  and remain visible in both the locked and revealed states.
- **FR-009**: The locked panel MUST NOT accept Safe-content interactions (app taps, long-press menus, drags
  or paging of hidden apps) and MUST NOT let pointer input fall through to the home surface behind it. The
  system unlock result (or the direct reveal when no screen lock is set) remains the only way to reveal the
  contents; Back on the prompt cancels and closes.
- **FR-010**: The existing Safe lifecycle MUST be preserved: a launch from the Safe closes it; leaving the
  home screen closes a revealed Safe; a pre-opened Safe MUST survive the launcher going to the background
  for the credential screen while the unlock is in progress.
- **FR-011**: The locked and revealed states MUST be accessible: the locked panel announces itself as
  locked, and the revealed panel exposes the same titles, labels and actions as today.
- **FR-012**: The glass effects MUST respect reduced motion (no shimmer, slide, scale or crossfade), and
  the panel MUST target 60 fps during scrolling and stay free of visible hitches on reveal, verified on the
  emulator with the release build: at most 5% janky frames in `dumpsys gfxinfo` while scrolling a
  multi-page Safe, and no reveal frame over 50 ms (`gfxinfo framestats`, 10 reveals, the first after an
  install skipped). The Pixel only receives the final release install and no frame benchmark, per the
  owner's device rule.
- **FR-013**: No new permission, network access or app-data access may be introduced; the feature is visual
  and stateful only.
- **FR-014**: Existing behavior MUST continue without regression: Put to Safe, Remove from Safe, Uninstall,
  Reset/Undo, paging, folder behavior, background picker, launch animation and persistence.
- **FR-015**: The Safe glass tint, scrim, refraction rim, lock glyph, "Safe" title, app-label and empty-message colors MUST follow
  the app's active light or dark theme: dark smoked glass with light text in dark mode, light frosted glass
  with dark text in light mode. If the system theme changes while the Safe is open, the surface MUST update
  without closing the Safe or requiring another unlock.

### Key Entities

- **Safe surface state**: the panel is either `Closed`, `Locked` (visible, pre-opened, contents hidden) or
  `Revealed` (visible, unlocked contents). `Locked` always has an unlock in progress.
- **Locked placeholder**: a single centered frosted lock glyph shown while locked, with no text and no
  skeleton grid; it contains no app data.
- **Glass panel**: the rounded surface that draws the theme-tuned blurred backdrop with a fine brushed grain
  on the glass, refraction rim, shadow and the title above it; dark mode uses a smoked dark glass with light
  text, light mode a light frosted glass with dark text.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: The Safe panel and title are present while the unlock prompt is pending, before the unlock
  result (verified by a test with a suspended authenticator).
- **SC-002**: The locked semantics tree contains zero Safe app labels or icon tags (verified by a test).
- **SC-003**: After a granted unlock, the real contents are visible within 150 ms and the panel did not
  disappear in between.
- **SC-004**: On the emulator with the release build, scrolling a multi-page Safe shows at most 5% janky
  frames in `dumpsys gfxinfo` (the 60 fps proxy), and no frame of a reveal takes more than 50 ms
  (`gfxinfo framestats` over 10 reveals, the first after an install skipped); the Pixel only receives the
  final release install.
- **SC-005**: Goldens for black, iOS 4 and iOS 6 backgrounds in both light and dark modes show a visibly
  translucent, blurred panel, the refraction rim, the title above the panel, dark smoked glass with light
  text in dark mode and light frosted glass with dark text in light mode.
- **SC-006**: The full existing Safe flow (put, denied, granted, launch, close, Reset, Undo) stays green.
- **SC-007**: Switching the system light/dark mode while the Safe is open updates the glass tint and text
  colors without closing the Safe or requiring another unlock.
- **SC-008**: In both light and dark modes, revealed app labels meet at least 4.5:1 contrast against the
  glass, and the "Safe" title against the scrim behind it, on black and both bundled image backgrounds
  (worst-case backdrop pixel inside each text's bounds).

## Assumptions

- The device prompt remains the platform `BiometricPrompt` with device credential fallback; this feature
  only changes what is behind it.
- The locked placeholder is a single centered frosted lock glyph with no text (no skeleton grid and no blurred
  real content), so no sensitive content is rendered before the unlock and the visible surface stays minimal.
- The blurred backdrop is a still image of the current launcher background; a real-time blur of the whole
  window is not required. The home background is static, so a cached blurred crop is visually equivalent.
- The glass effect is visual only. "Follow light and dark mode theming" means the app's existing system
  light/dark theme: dark mode uses smoked glass with light title and labels; light mode uses light frosted
  glass with dark title and labels.
- "Title on top" means above the glass panel, centered, not the existing folder-style title inside the card.
- Frame-rate verification uses the emulator (`emulator-5554`) during development; the reference phone is
  only touched for the final release install, per the owner's device rule.
