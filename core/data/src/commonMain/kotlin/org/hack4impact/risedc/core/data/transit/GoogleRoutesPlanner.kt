package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason
import kotlin.math.ceil

/**
 * [RoutePlanner] over Google's Routes API (computeRoutes, transit mode), called from the app with its own
 * restricted key (decision 0008). Asks only for the total duration and distance, which bills at the
 * cheapest Routes tier. [appIdentity] names the app, so a key restricted to it is accepted.
 *
 * Never throws except for cancellation: whatever Google or the network does becomes a [RouteSummaryResult].
 */
internal class GoogleRoutesPlanner(
    httpClient: HttpClient,
    private val apiKey: String,
    private val appIdentity: Map<String, String> = emptyMap(),
) : RoutePlanner {
    private val http = httpClient.config {
        install(HttpTimeout) {
            requestTimeoutMillis = TIMEOUT_MILLIS
            socketTimeoutMillis = TIMEOUT_MILLIS
        }
    }

    // The catch has to be broad because a wasmJs fetch failure is a plain Error. Cancellation and programming
    // errors are rethrown (toUnavailable); the ViewModel still guards against those.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult {
        if (!WmataServiceArea.contains(origin.lat, origin.lng) ||
            !WmataServiceArea.contains(destination.lat, destination.lng)
        ) {
            return RouteSummaryResult.OutsideServiceArea
        }
        return try {
            val response = http.post(ROUTES_URL) {
                expectSuccess = false
                header("X-Goog-Api-Key", apiKey)
                appIdentity.forEach { (name, value) -> header(name, value) }
                header("X-Goog-FieldMask", "routes.duration,routes.distanceMeters")
                contentType(ContentType.Application.Json)
                setBody(
                    ComputeRoutesRequest(
                        origin = Waypoint(Location(ApiLatLng(origin.lat, origin.lng))),
                        destination = Waypoint(Location(ApiLatLng(destination.lat, destination.lng))),
                        travelMode = "TRANSIT",
                        transitPreferences = TransitPreferences(METRO_TRAVEL_MODES),
                    ),
                )
            }
            when {
                response.status == HttpStatusCode.TooManyRequests -> RouteSummaryResult.Unavailable(
                    Reason.QuotaExceeded,
                )
                !response.status.isSuccess() -> RouteSummaryResult.Unavailable(Reason.Error)
                else -> response.body<ComputeRoutesResponse>().toResult()
            }
        } catch (e: Throwable) {
            e.toUnavailable() ?: throw e
        }
    }

    /** What a failed call means for the summary, or null for cancellation and bugs, which are rethrown. */
    private fun Throwable.toUnavailable(): RouteSummaryResult? = when (this) {
        is CancellationException -> null
        // Before IOException, which it extends.
        is HttpRequestTimeoutException -> RouteSummaryResult.Unavailable(Reason.Timeout)
        is IOException -> RouteSummaryResult.Unavailable(Reason.Offline)
        // Google answered, but not with the JSON asked for: malformed, or not JSON at all (e.g. a Wi-Fi sign-in
        // page), or an error status if expectSuccess ever applies.
        is ContentConvertException, is NoTransformationFoundException, is SerializationException,
        is ResponseException,
        -> RouteSummaryResult.Unavailable(Reason.Error)
        else -> if (isNonIoNetworkFailure()) RouteSummaryResult.Unavailable(Reason.Offline) else null
    }

    private fun ComputeRoutesResponse.toResult(): RouteSummaryResult {
        // An empty reply ({}) is how Routes says there is no transit route.
        val route = routes.firstOrNull()
        // Routes leaves out zero values, so a missing duration is a zero-second trip.
        val seconds = route?.let { (it.duration ?: "0s").removeSuffix("s").toDoubleOrNull() }
        return when {
            route == null -> RouteSummaryResult.NoRoute
            seconds == null -> RouteSummaryResult.Unavailable(Reason.Error)
            else -> RouteSummaryResult.Ready(
                // Rounded up: the summary never promises less time than the trip takes.
                minutes = ceil(seconds / SECONDS_PER_MINUTE).toInt().coerceAtLeast(1),
                distanceMeters = route.distanceMeters ?: 0,
            )
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val SECONDS_PER_MINUTE = 60.0
    }
}

/** No defaults here: RiseJson leaves default values out, and a missing travelMode means driving. */
@Serializable
private data class ComputeRoutesRequest(
    val origin: Waypoint,
    val destination: Waypoint,
    val travelMode: String,
    val transitPreferences: TransitPreferences,
)

@Serializable
private data class TransitPreferences(val allowedTravelModes: List<String>)

@Serializable
private data class Waypoint(val location: Location)

@Serializable
private data class Location(val latLng: ApiLatLng)

@Serializable
private data class ApiLatLng(val latitude: Double, val longitude: Double)

@Serializable
private data class ComputeRoutesResponse(val routes: List<ApiRoute> = emptyList())

/** Routes leaves out zero values, so both fields can be missing. Duration looks like "1563s". */
@Serializable
private data class ApiRoute(val distanceMeters: Int? = null, val duration: String? = null)
