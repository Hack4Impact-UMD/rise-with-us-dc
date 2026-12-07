package org.hack4impact.risedc.core.common.heading

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow

private const val FULL_TURN = 360.0
private const val MATRIX_SIZE = 9

internal class AndroidHeadingProvider(context: Context) : HeadingProvider {
    private val context = context.applicationContext

    override fun headings(lat: Double, lng: Double): Flow<Double> {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensors == null || sensor == null) return emptyFlow()
        val declination = GeomagneticField(lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis()).declination
        return updates(sensors, sensor, declination)
    }

    private fun updates(sensors: SensorManager, sensor: Sensor, declination: Float) = callbackFlow {
        val rotation = FloatArray(MATRIX_SIZE)
        val remapped = FloatArray(MATRIX_SIZE)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                remapForScreen(rotation, remapped)
                SensorManager.getOrientation(remapped, orientation)
                val magnetic = Math.toDegrees(orientation[0].toDouble())
                trySend(((magnetic + declination) % FULL_TURN + FULL_TURN) % FULL_TURN)
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensors.unregisterListener(listener) }
    }

    /** The sensor measures from the device's natural (portrait) top; turn that to the screen's top. */
    private fun remapForScreen(rotation: FloatArray, out: FloatArray) {
        val screen = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        val (x, y) = when (screen?.rotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(rotation, x, y, out)
    }
}
