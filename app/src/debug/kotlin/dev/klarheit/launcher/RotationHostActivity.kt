package dev.klarheit.launcher

import androidx.activity.ComponentActivity

/**
 * 013 T043: an empty debug-only [ComponentActivity] with exactly [MainActivity]'s `configChanges`, so
 * connected tests that rotate the device (LandscapeHomeConnectedTest) keep their composition, as the
 * production launcher does. Tests call `setContent` on it through `createAndroidComposeRule`.
 */
class RotationHostActivity : ComponentActivity()
