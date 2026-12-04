package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.Settings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.Station

private const val CACHE_KEY = "stations.v1"
private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0

/**
 * Finds the nearest rail station on the device. Only the station list is requested from the backend; the user's
 * coordinates never leave the device.
 *
 * The list comes from [source] once per app run. If WMATA or the network is unreachable it falls back to the last
 * list saved on this device, then to [bundled]. Other failures (bugs) are not hidden by the fallback.
 */
class StationRepository(
    private val source: StationSource,
    private val settings: Settings,
    private val json: Json,
    private val bundled: List<Station>,
) {
    private val mutex = Mutex()
    private var loaded: List<Station>? = null

    /** @throws StationsUnavailableException if no station list is available from any source. */
    suspend fun nearest(lat: Double, lng: Double): NearestStation {
        require(lat in -MAX_LATITUDE..MAX_LATITUDE && lng in -MAX_LONGITUDE..MAX_LONGITUDE) {
            "Coordinates must be valid degrees."
        }
        return stations().nearestTo(lat, lng)
            ?: throw StationsUnavailableException("No stations with coordinates are available.")
    }

    private suspend fun stations(): List<Station> = mutex.withLock {
        loaded ?: try {
            fetchAndSave().also { loaded = it }
        } catch (e: StationsUnavailableException) {
            // Not remembered in `loaded`, so the next lookup tries the network again.
            readSaved() ?: bundled.takeIf { it.isNotEmpty() } ?: throw e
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
}
