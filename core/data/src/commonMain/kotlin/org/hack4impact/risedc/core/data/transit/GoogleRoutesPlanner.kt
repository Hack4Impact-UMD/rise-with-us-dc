package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason
import kotlin.math.ceil

/**
 * [RoutePlanner] over Google's Routes API (computeRoutes, transit mode), called from the app with its own
 * restricted key (decision 0008). Asks only for the total duration and distance, which bills at the
 * cheapest Routes tier.
 */
internal class GoogleRoutesPlanner(httpClient: HttpClient, private val apiKey: String) : RoutePlanner {
    private val http = httpClient.config {
        install(HttpTimeout) {
            requestTimeoutMillis = TIMEOUT_MILLIS
            socketTimeoutMillis = TIMEOUT_MILLIS
        }
    }

    // The last catch has to be broad because a wasmJs fetch failure is a plain Error; anything that is not a
    // network failure (including CancellationException) is rethrown unchanged, as in HttpStationSource.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult {
        if (!WmataServiceArea.contains(origin.lat, origin.lng) ||
            !WmataServiceArea.contains(destination.lat, destination.lng)
        ) {
            return RouteSummaryResult.OutsideServiceArea
        }
        return try {
            val response = http.post(URL) {
                expectSuccess = false
                header("X-Goog-Api-Key", apiKey)
                header("X-Goog-FieldMask", "routes.duration,routes.distanceMeters")
                contentType(ContentType.Application.Json)
                setBody(
                    ComputeRoutesRequest(
                        origin = Waypoint(Location(ApiLatLng(origin.lat, origin.lng))),
                        destination = Waypoint(Location(ApiLatLng(destination.lat, destination.lng))),
                        travelMode = "TRANSIT",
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
        } catch (_: HttpRequestTimeoutException) {
            RouteSummaryResult.Unavailable(Reason.Timeout)
        } catch (_: IOException) {
            RouteSummaryResult.Unavailable(Reason.Offline)
        } catch (_: ContentConvertException) {
            // Google answered, but not with the JSON asked for.
            RouteSummaryResult.Unavailable(Reason.Error)
        } catch (e: Throwable) {
            if (e.isNonIoNetworkFailure()) RouteSummaryResult.Unavailable(Reason.Offline) else throw e
        }
    }

    private fun ComputeRoutesResponse.toResult(): RouteSummaryResult {
        // An empty reply ({}) is how Routes says there is no transit route.
        val route = routes.firstOrNull()
        val seconds = route?.duration?.removeSuffix("s")?.toDoubleOrNull()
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
        const val URL = "https://routes.googleapis.com/directions/v2:computeRoutes"
        const val TIMEOUT_MILLIS = 15_000L
        const val SECONDS_PER_MINUTE = 60.0
    }
}

/** No defaults here: RiseJson leaves default values out, and a missing travelMode means driving. */
@Serializable
private data class ComputeRoutesRequest(val origin: Waypoint, val destination: Waypoint, val travelMode: String)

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
