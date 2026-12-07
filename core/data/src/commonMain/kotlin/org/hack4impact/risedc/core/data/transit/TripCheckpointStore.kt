package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.transit.progress.Phase

private const val KEY = "trip_checkpoint.v1"

/** Where a trip in progress had got to. It has no position fields, so no position is ever saved. */
@Serializable
data class TripCheckpoint(val tripId: String, val stepIndex: Int, val phase: Phase, val lastStopPassed: Int? = null)

/** The one trip in progress on this device, kept so a closed app can offer "Keep going". */
class TripCheckpointStore(private val settings: Settings, private val json: Json) {
    /** Null if there is none, or if it can't be read. */
    fun get(): TripCheckpoint? = settings.getStringOrNull(KEY)?.let {
        try {
            json.decodeFromString<TripCheckpoint>(it)
        } catch (_: IllegalArgumentException) { // includes SerializationException
            null
        }
    }

    fun save(checkpoint: TripCheckpoint) = settings.putString(KEY, json.encodeToString(checkpoint))

    fun clear() = settings.remove(KEY)
}
