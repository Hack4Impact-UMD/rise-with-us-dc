package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.transit.progress.Phase
import kotlin.time.Clock

private const val KEY = "trip_checkpoint.v1"
private const val SAVED_AT_KEY = "trip_checkpoint_saved_at.v1"

/** Where a trip in progress had got to. It has no position fields, so no position is ever saved. */
@Serializable
data class TripCheckpoint(val tripId: String, val stepIndex: Int, val phase: Phase, val lastStopPassed: Int? = null)

/** The one trip in progress on this device, kept so a closed app can offer "Keep going". */
class TripCheckpointStore(
    private val settings: Settings,
    private val json: Json,
    private val clock: Clock = Clock.System,
) {
    private val mutableCurrent = MutableStateFlow(read())

    /** The checkpoint as it changes, for Home's "Keep going". */
    val current: StateFlow<TripCheckpoint?> = mutableCurrent.asStateFlow()

    /** Null if there is none, or if it can't be read. */
    fun get(): TripCheckpoint? = mutableCurrent.value

    private fun read(): TripCheckpoint? = settings.getStringOrNull(KEY)?.let {
        try {
            json.decodeFromString<TripCheckpoint>(it)
        } catch (_: IllegalArgumentException) { // includes SerializationException
            null
        }
    }

    fun save(checkpoint: TripCheckpoint) {
        settings.putString(KEY, json.encodeToString(checkpoint))
        settings.putLong(SAVED_AT_KEY, clock.now().toEpochMilliseconds())
        mutableCurrent.value = checkpoint
    }

    /** When the checkpoint was last saved, or null (none, or saved before this was recorded). */
    fun savedAtMillis(): Long? = settings.getLongOrNull(SAVED_AT_KEY)

    fun clear() {
        settings.remove(KEY)
        settings.remove(SAVED_AT_KEY)
        mutableCurrent.value = null
    }
}
