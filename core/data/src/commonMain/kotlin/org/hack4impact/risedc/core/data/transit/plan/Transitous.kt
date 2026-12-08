package org.hack4impact.risedc.core.data.transit.plan

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.sendsUserAgent
import kotlin.time.Instant

/**
 * Transitous (transitous.org), the community-run MOTIS 2 routing service, built from the agencies' published
 * timetables (GTFS) and OpenStreetMap. No key. Its usage policy asks for a User-Agent naming the app and a way
 * of contact, a visible link to its sources, and a word before heavy use (over ~720 plans a day). Only the two
 * ends of the trip are sent.
 */
internal class TransitousClient(httpClient: HttpClient, private val userAgent: String) {
    private val http = httpClient.config {
        install(HttpTimeout) {
            requestTimeoutMillis = TIMEOUT_MILLIS
            socketTimeoutMillis = TIMEOUT_MILLIS
        }
    }

    /** Up to [ITINERARIES] transit itineraries leaving from [at], and the walk-only one when it's faster. */
    suspend fun plan(from: LatLng, to: LatLng, at: Instant): MotisPlan {
        val response = http.get(PLAN_URL) {
            expectSuccess = false
            // Not from a browser (sendsUserAgent): the web build's page names the app instead (Referer).
            if (sendsUserAgent) header(HttpHeaders.UserAgent, userAgent)
            parameter("fromPlace", "${from.lat},${from.lng}")
            parameter("toPlace", "${to.lat},${to.lng}")
            parameter("time", at.toString())
            parameter("numItineraries", ITINERARIES)
            parameter("language", "en")
        }
        if (!response.status.isSuccess()) throw PlanFailure(Reason.BadResponse)
        return response.body()
    }

    companion object {
        const val PLAN_URL = "https://api.transitous.org/api/v6/plan"

        /** Where its sources are credited, as its policy asks: shown wherever its trips are. */
        const val SOURCES_URL = "https://transitous.org/sources/"
        private const val TIMEOUT_MILLIS = 15_000L
        private const val ITINERARIES = 3
    }
}

/** The MOTIS 2 `/api/v6/plan` reply, only the fields used (checked live on 2026-12-07). */
@Serializable
internal data class MotisPlan(
    val itineraries: List<MotisItinerary> = emptyList(),
    /** Direct connections (walking), returned when walking is as fast as transit. */
    val direct: List<MotisItinerary> = emptyList(),
)

@Serializable
internal data class MotisItinerary(
    val duration: Int,
    val startTime: String,
    val endTime: String,
    val legs: List<MotisLeg> = emptyList(),
)

/** [mode] is WALK or a transit mode (BUS, SUBWAY, TRAM, RAIL, ...). Times are RFC 3339 instants. */
@Serializable
internal data class MotisLeg(
    val mode: String,
    val from: MotisPlace,
    val to: MotisPlace,
    val duration: Int = 0,
    val startTime: String,
    val endTime: String,
    val distance: Double? = null,
    val headsign: String? = null,
    /** The trip's last stop: where the vehicle is heading. */
    val tripTo: MotisPlace? = null,
    val routeId: String? = null,
    val routeShortName: String? = null,
    val routeLongName: String? = null,
    val agencyName: String? = null,
    /** Every stop between [from] and [to], in order. */
    val intermediateStops: List<MotisPlace> = emptyList(),
    val legGeometry: MotisPolyline? = null,
    val steps: List<MotisStep> = emptyList(),
)

/**
 * A stop or a point. [stopId] is Transitous's ("us-dc-WMATA-rail_PF_C01_C", "us-dc-WMATA-bus_16323"); [stopCode]
 * is the agency's own (for WMATA buses, the stop number WMATA's arrivals use).
 */
@Serializable
internal data class MotisPlace(
    val name: String = "",
    val stopId: String? = null,
    val stopCode: String? = null,
    val lat: Double,
    val lon: Double,
) {
    val position get() = LatLng(lat, lon)
}

@Serializable
internal data class MotisPolyline(val points: String, val precision: Int = 6)

/** Transitous gives no turns (every step is CONTINUE); only the street name, when known, is used. */
@Serializable
internal data class MotisStep(
    val distance: Double = 0.0,
    val streetName: String = "",
    val polyline: MotisPolyline? = null,
)

internal fun MotisPolyline.decode(): List<LatLng>? = decodePolyline(points, precision)

internal fun instant(text: String): Instant = runCatching { Instant.parse(text) }.getOrNull()
    ?: throw PlanFailure(Reason.BadResponse)
