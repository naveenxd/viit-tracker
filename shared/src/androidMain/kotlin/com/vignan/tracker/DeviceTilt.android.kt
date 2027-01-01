package com.vignan.tracker

import android.animation.ValueAnimator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

import kotlin.math.abs

/** Angle that counts as full deflection (radians, about 25 degrees). */
private const val FULL_TILT = 0.436f

/** Share of each new reading blended into the filtered value. */
private const val SMOOTHING = 0.18f

/** How quickly the resting pose follows a slowly changing grip. */
private const val RECENTER = 0.004f

/** Ignore sub-pixel sensor jitter so resting devices never trigger draw passes. */
private const val DEADZONE = 0.004f

private fun animationsAllowed(): Boolean =
    AppSettings.motionEnabled &&
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled())

@Composable
actual fun rememberDeviceTilt(enabled: Boolean): State<Offset> {
    val tilt = remember { mutableStateOf(Offset.Zero) }
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val allowed = enabled && animationsAllowed()

    DisposableEffect(allowed, owner) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        // Game rotation vector skips the magnetometer: no compass drift, no
        // jitter near magnets, and the tilt is all we need.
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        if (!allowed || manager == null || sensor == null) {
            tilt.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }

        val rotation = FloatArray(9)
        val orientation = FloatArray(3)
        var baseRoll = 0f
        var basePitch = 0f
        var hasBase = false
        var x = 0f
        var y = 0f
        var lastEmittedX = 0f
        var lastEmittedY = 0f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                SensorManager.getOrientation(rotation, orientation)
                val pitch = orientation[1]
                val roll = orientation[2]
                if (!hasBase) {
                    basePitch = pitch
                    baseRoll = roll
                    hasBase = true
                }
                // The pose the phone is held in is "flat"; it drifts toward the
                // current one so a lean-back grip doesn't pin the card to a corner.
                basePitch += (pitch - basePitch) * RECENTER
                baseRoll += (roll - baseRoll) * RECENTER

                val targetX = ((roll - baseRoll) / FULL_TILT).coerceIn(-1f, 1f)
                val targetY = ((pitch - basePitch) / FULL_TILT).coerceIn(-1f, 1f)
                x += (targetX - x) * SMOOTHING
                y += (targetY - y) * SMOOTHING
                if (abs(x - lastEmittedX) >= DEADZONE || abs(y - lastEmittedY) >= DEADZONE) {
                    lastEmittedX = x
                    lastEmittedY = y
                    tilt.value = Offset(x, y)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        var registered = false
        fun start() {
            if (!registered) {
                hasBase = false
                registered = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
        fun stop() {
            if (registered) {
                manager.unregisterListener(listener)
                registered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> start()
                Lifecycle.Event.ON_PAUSE -> stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start()

        onDispose {
            owner.lifecycle.removeObserver(observer)
            stop()
        }
    }
    return tilt
}
