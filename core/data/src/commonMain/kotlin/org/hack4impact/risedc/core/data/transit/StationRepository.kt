package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.Settings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.model.isValidCoordinate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private const val CACHE_KEY = "stations.v1"

/**
 * Finds the nearest rail station on the device. Only the station list is requested from the backend; the user's
 * coordinates never leave the device.
 *
 * The list comes from [source] once per app run. If WMATA or the network is unreachable it falls back to the last
 * list saved on this device, then to [bundled], and serves that fallback without asking [source] again until
 * [RETRY_COOLDOWN] has passed on [timeSource], so a slow network doesn't add a timeout to every lookup. Other
 * failures (bugs) are not hidden by the fallback.
 */
class StationRepository(
    private val source: StationSource,
    private val settings: Settings,
    private val json: Json,
    private val bundled: List<Station>,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    private class Fallback(val stations: List<Station>, val retryAt: TimeMark)

    private val mutex = Mutex()
    private var loaded: List<Station>? = null
    private var fallback: Fallback? = null

    /** The station nearest to ([lat], [lng]). Bad coordinates or no station list are results, not exceptions. */
    suspend fun nearest(lat: Double, lng: Double): NearestStationResult {
        if (!isValidCoordinate(lat, lng)) return NearestStationResult.InvalidCoordinates
        return try {
            stations().nearestTo(lat, lng)?.let(NearestStationResult::Found)
                ?: NearestStationResult.Unavailable("No stations with coordinates are available.")
        } catch (e: StationsUnavailableException) {
            NearestStationResult.Unavailable(e.message.orEmpty())
        }
    }

    /**
     * Every station, one entry per platform code, from the same sources as [nearest].
     * @throws StationsUnavailableException if no station list is available from any source.
     */
    suspend fun all(): List<Station> = stations()

    private suspend fun stations(): List<Station> = mutex.withLock {
        loaded ?: fallback?.takeIf { it.retryAt.hasNotPassedNow() }?.stations ?: try {
            fetchAndSave().also {
                loaded = it
                fallback = null
            }
        } catch (e: StationsUnavailableException) {
            val stations = readSaved() ?: bundled.takeIf { it.isNotEmpty() } ?: throw e
            fallback = Fallback(stations, timeSource.markNow() + RETRY_COOLDOWN)
            stations
        }
    }

    private suspend fun fetchAndSave(): List<Station> {
        val fetched = source.fetchStations()
        if (fetched.isEmpty()) throw StationsUnavailableException("The station list was empty.")
        settings.putString(CACHE_KEY, json.encodeToString(ListSerializer(Station.serializer()), fetched))
        return fetched
    }

    // A saved copy this version can't read (for example after a model change) is treated as missing.
    @Suppress("SwallowedException")
    private fun readSaved(): List<Station>? = settings.getStringOrNull(CACHE_KEY)?.let { text ->
        try {
            json.decodeFromString(ListSerializer(Station.serializer()), text).takeIf { it.isNotEmpty() }
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    internal companion object {
        /** How long a fallback list is served before [source] is tried again. Same as STALE_RETRY_MS in wmata.ts. */
        val RETRY_COOLDOWN = 1.minutes
    }
}
