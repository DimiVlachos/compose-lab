package dev.dimvlachos.lab.core.platform

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun TurnRates(enabled: Boolean, onTurn: (rate: Float, seconds: Float) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onTurn)
    DisposableEffect(context, enabled) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val display = if (enabled) context.display else null
        if (manager == null || sensor == null || display == null) {
            return@DisposableEffect onDispose {}
        }

        // Turning the phone from one landscape straight to the other changes no configuration.
        var quarterTurns = display.rotation
        val displays = context.getSystemService(DisplayManager::class.java)
        val rotation =
            object : DisplayManager.DisplayListener {
                override fun onDisplayChanged(displayId: Int) {
                    if (displayId == display.displayId) quarterTurns = display.rotation
                }

                override fun onDisplayAdded(displayId: Int) = Unit

                override fun onDisplayRemoved(displayId: Int) = Unit
            }
        displays.registerDisplayListener(rotation, null)

        var last = 0L
        val listener =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val before = last
                    last = event.timestamp
                    if (before == 0L) return
                    val rate = turnAboutScreenUp(event.values[0], event.values[1], quarterTurns)
                    latest(rate, (event.timestamp - before) / 1e9f)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            manager.unregisterListener(listener)
            displays.unregisterDisplayListener(rotation)
        }
    }
}
