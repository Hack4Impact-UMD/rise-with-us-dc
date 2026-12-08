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
import kotlin.math.abs

private const val FULL_TURN = 360.0
private const val MATRIX_SIZE = 9
private const val HEADING_ERROR_INDEX = 4
private val UPRIGHT_RADIANS = Math.toRadians(60.0)

internal class AndroidHeadingProvider(context: Context) : HeadingProvider {
    private val context = context.applicationContext

    override fun headings(lat: Double, lng: Double): Flow<Double?> {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensors == null || sensor == null) return emptyFlow()
        val declination = GeomagneticField(lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis()).declination
        return updates(sensors, sensor, declination)
    }

    private fun updates(sensors: SensorManager, sensor: Sensor, declination: Float) = callbackFlow<Double?> {
        val rotation = FloatArray(MATRIX_SIZE)
        val remapped = FloatArray(MATRIX_SIZE)
        val orientation = FloatArray(3)
        // Looked up once; its rotation is read on each event, as the screen can turn while this runs.
        val screen = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        var calibrated = true
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // The reading's own accuracy too: onAccuracyChanged isn't guaranteed to come first.
                val unreliable = event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                    event.accuracy == SensorManager.SENSOR_STATUS_NO_CONTACT
                if (!calibrated || unreliable || !closeEnough(event)) {
                    trySend(null)
                    return
                }
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                remapForScreen(screen, rotation, remapped)
                SensorManager.getOrientation(remapped, orientation)
                // Held upright to read (a steep pitch), the top of the screen points at the sky and its heading
                // swings; the back of the phone (where the person faces) is steady. Portrait only: the usual way.
                val upright = abs(orientation[1]) > UPRIGHT_RADIANS
                if (upright && (screen?.rotation ?: Surface.ROTATION_0) == Surface.ROTATION_0) {
                    SensorManager.remapCoordinateSystem(rotation, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
                    SensorManager.getOrientation(remapped, orientation)
                }
                val magnetic = Math.toDegrees(orientation[0].toDouble())
                trySend(((magnetic + declination) % FULL_TURN + FULL_TURN) % FULL_TURN)
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                calibrated = accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
            }
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensors.unregisterListener(listener) }
    }

    /** The rotation vector's fifth value, when there, is its heading error in radians (-1 if unknown). */
    private fun closeEnough(event: SensorEvent): Boolean {
        val error = event.values.getOrNull(HEADING_ERROR_INDEX)?.takeIf { it >= 0 } ?: return true
        return Math.toDegrees(error.toDouble()) <= MAX_HEADING_ERROR_DEGREES
    }

    /** The sensor measures from the device's natural (portrait) top; turn that to the screen's top. */
    private fun remapForScreen(screen: Display?, rotation: FloatArray, out: FloatArray) {
        val (x, y) = when (screen?.rotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(rotation, x, y, out)
    }
}
