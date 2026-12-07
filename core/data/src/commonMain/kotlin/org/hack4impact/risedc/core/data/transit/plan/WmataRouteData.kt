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
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason

/**
 * The WMATA data a planned trip needs that Google doesn't give: every stop on a ride. Endpoints and JSON
 * shapes are from WMATA's developer docs (Bus Route and Stop Methods, Rail Station Information) and match
 * [org.hack4impact.risedc.core.data.transit.TransitArrivals], which already calls jLines and jPath.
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

    /**
     * Every station code on [line], from its start terminal to its end terminal (Rail.svc jLines, then jPath
     * between the two). Null if WMATA doesn't list the line.
     */
    suspend fun linePath(line: RailLine): List<String>? {
        val info = get("$BASE_URL/Rail.svc/json/jLines", WmataLinesResponse.serializer()).lines
            .firstOrNull { it.lineCode == line.name } ?: return null
        val url = URLBuilder("$BASE_URL/Rail.svc/json/jPath").apply {
            parameters.append("FromStationCode", info.startStationCode)
            parameters.append("ToStationCode", info.endStationCode)
        }.buildString()
        return get(url, WmataPathResponse.serializer()).path
            .sortedBy { it.seqNum }
            .map { it.stationCode }
            .takeIf { it.isNotEmpty() }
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

@Serializable
private data class WmataLinesResponse(@SerialName("Lines") val lines: List<WmataLine> = emptyList())

@Serializable
private data class WmataLine(
    @SerialName("LineCode") val lineCode: String = "",
    @SerialName("StartStationCode") val startStationCode: String = "",
    @SerialName("EndStationCode") val endStationCode: String = "",
)

@Serializable
private data class WmataPathResponse(@SerialName("Path") val path: List<WmataPathStation> = emptyList())

@Serializable
private data class WmataPathStation(
    @SerialName("StationCode") val stationCode: String = "",
    @SerialName("SeqNum") val seqNum: Int = 0,
)
