package dev.klarheit.launcher.ui.components

import androidx.compose.runtime.compositionLocalOf

/**
 * 013 (research R12, data-model.md §7 `LabelProtection.enabled`, FR-014–FR-016): whether icon labels
 * draw the subtle dark halo that keeps them legible over an image background. Provided by `HomeSurface`
 * around the pager and the dock only; false everywhere else.
 */
val LocalLabelProtection = compositionLocalOf { false }

/**
 * The halo needs an unbounded blurred copy of the text (API 31+); below that a text `Shadow` would be
 * clipped to the ellipsised text box, so API 29–30 draw no halo (research R12).
 */
fun labelHaloEnabled(protection: Boolean, sdkInt: Int): Boolean = protection && sdkInt >= 31
