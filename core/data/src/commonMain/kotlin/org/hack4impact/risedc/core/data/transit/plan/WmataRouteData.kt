package org.hack4impact.risedc.core.data.transit.plan

import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason

/**
 * The WMATA bus data a planned trip needs that Google doesn't give: every stop on a ride. developer.wmata.com
 * refused automated fetches, so the JSON shapes are from a copy of WMATA's Bus Route OpenAPI description and a
 * client library's docs (task 21); fix the DTOs below if a live reply differs. Rail lines come from
 * [org.hack4impact.risedc.core.data.transit.TransitArrivals.lineStations].
 *
 * [stopsNear] sends a stop's position (Google's boarding or exit stop), never the person's.
 *
 * @throws PlanFailure for an error status; network and parsing errors are left to the caller.
 */
internal class WmataRouteData(private val http: HttpClient, private val apiKey: String) {
    /** Bus stops within [radiusMeters] of [point] (Bus.svc jStops). */
    suspend fun stopsNear(point: LatLng, radiusMeters: Int): List<WmataStop> {
        val url = URLBuilder("$BASE_URL/Bus.svc/json/jStops").apply {
            parameters.append("Lat", point.lat.toString())
            parameters.append("Lon", point.lng.toString())
            parameters.append("Radius", radiusMeters.toString())
        }.buildString()
        return get(url, WmataStopsResponse.serializer()).stops
    }

    /** A bus route's stops in each direction, for today (Bus.svc jRouteDetails). */
    suspend fun routeDetails(routeId: String): WmataRouteDetails {
        val url = URLBuilder("$BASE_URL/Bus.svc/json/jRouteDetails")
            .apply { parameters.append("RouteID", routeId) }
            .buildString()
        return get(url, WmataRouteDetails.serializer())
    }

    private suspend fun <T> get(url: String, deserializer: DeserializationStrategy<T>): T {
        val response = http.get(url) {
            expectSuccess = false
            header("api_key", apiKey)
        }
        if (!response.status.isSuccess()) throw PlanFailure(Reason.BadResponse)
        return RiseJson.decodeFromString(deserializer, response.bodyAsText())
    }

    private companion object {
        const val BASE_URL = "https://api.wmata.com"
    }
}

@Serializable
private data class WmataStopsResponse(@SerialName("Stops") val stops: List<WmataStop> = emptyList())

/**
 * A bus stop as WMATA lists it. [routes] holds every route and variant that serves it on any day, e.g. "D10"
 * and "D10v1". WMATA's docs say a missing StopID can be "0".
 */
@Serializable
internal data class WmataStop(
    @SerialName("StopID") val stopId: String? = null,
    @SerialName("Name") val name: String = "",
    @SerialName("Lat") val lat: Double? = null,
    @SerialName("Lon") val lon: Double? = null,
    @SerialName("Routes") val routes: List<String> = emptyList(),
)

@Serializable
internal data class WmataRouteDetails(
    @SerialName("RouteID") val routeId: String = "",
    @SerialName("Direction0") val direction0: WmataDirection? = null,
    @SerialName("Direction1") val direction1: WmataDirection? = null,
)

/** One direction of a bus route; [stops] are in travel order. */
@Serializable
internal data class WmataDirection(
    @SerialName("DirectionNum") val directionNum: String = "",
    @SerialName("Stops") val stops: List<WmataStop> = emptyList(),
)
