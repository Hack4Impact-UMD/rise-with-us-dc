package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.model.Station

/** The station list could not be loaded because WMATA, the backend or the network is unreachable. */
class StationsUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Where the full station list comes from. Never receives the user's location. */
fun interface StationSource {
    /** @throws StationsUnavailableException if the list can't be reached; any other exception is a bug. */
    suspend fun fetchStations(): List<Station>
}

private const val TIMEOUT_MILLIS = 10_000L

// The backend answers 502 when WMATA is down, and 503/504 when the function itself can't answer in time.
// A plain 500 (or any 4xx) is a bug on our side, so it is not treated as "unavailable".
private val UNAVAILABLE_STATUSES = setOf(
    HttpStatusCode.BadGateway,
    HttpStatusCode.ServiceUnavailable,
    HttpStatusCode.GatewayTimeout,
)

/** Gets the station list from the backend (functions/), which holds the WMATA key. */
class HttpStationSource(httpClient: HttpClient) : StationSource {
    private val http = httpClient.config {
        install(HttpTimeout) { requestTimeoutMillis = TIMEOUT_MILLIS }
    }

    // The last catch has to be broad because a wasmJs fetch failure is a plain Error; anything that is not a
    // network failure (including CancellationException) is rethrown unchanged.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun fetchStations(): List<Station> = try {
        http.get("transit/stations").body<List<Station>>()
    } catch (e: IOException) {
        throw StationsUnavailableException("Could not reach the station service.", e)
    } catch (e: ServerResponseException) {
        if (e.response.status in UNAVAILABLE_STATUSES) {
            throw StationsUnavailableException("WMATA stations are unavailable.", e)
        }
        throw e
    } catch (e: Throwable) {
        if (e.isNonIoNetworkFailure()) throw StationsUnavailableException("Could not reach the station service.", e)
        throw e
    }
}
