package org.hack4impact.risedc.core.data.transit

import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.network.KeyApi

/** The station list could not be loaded because WMATA, the key API or the network is unreachable. */
class StationsUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Where the full station list comes from. Never receives the user's location. */
fun interface StationSource {
    /** @throws StationsUnavailableException if the list can't be reached; any other exception is a bug. */
    suspend fun fetchStations(): List<Station>
}

private const val TIMEOUT_MILLIS = 10_000L

/** Gets the station list from the key API (functions/), which holds the WMATA key. */
class HttpStationSource(api: KeyApi) : StationSource {
    private val api = api.withTimeout(TIMEOUT_MILLIS)

    // The limit covers getting an App Check token too, which the HTTP timeout doesn't.
    override suspend fun fetchStations(): List<Station> = withTimeoutOrNull(TIMEOUT_MILLIS) { fetch() }
        ?: throw StationsUnavailableException("The station service took too long.")

    // Any refusal (no token, a rate limit, our own bug) counts as unavailable, because the caller has a saved and a
    // bundled list to fall back on, and trip planning needs one. The last catch has to be broad because a wasmJs fetch
    // failure is a plain Error; anything that is not a network failure (including CancellationException) is rethrown.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun fetch(): List<Station> = try {
        api.get("/transit/stations").body<List<Station>>()
    } catch (e: IOException) {
        throw StationsUnavailableException("Could not reach the station service.", e)
    } catch (e: ResponseException) {
        throw StationsUnavailableException("The station service answered ${e.response.status}.", e)
    } catch (e: Throwable) {
        if (e.isNonIoNetworkFailure()) throw StationsUnavailableException("Could not reach the station service.", e)
        throw e
    }
}
