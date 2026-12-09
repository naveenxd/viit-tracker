package com.vignan.tracker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset

/**
 * How far the device is tilted away from the pose it was held in, each axis
 * normalised to -1..1 (about 25 degrees = full deflection).
 *
 * x is positive when the right edge tips away from the viewer, y is positive
 * when the top edge tips away. The value is already low-pass filtered, so it
 * can be read straight from a draw/graphicsLayer lambda without extra smoothing.
 *
 * Returns a constant (0, 0) when [enabled] is false, when the device has no
 * rotation sensor, or when the user has turned animations off. Listening stops
 * on dispose and whenever the app is not resumed.
 */
@Composable
expect fun rememberDeviceTilt(enabled: Boolean): State<Offset>
