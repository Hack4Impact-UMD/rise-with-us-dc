package org.hack4impact.risedc.core.data.transit.plan

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.isValidCoordinate
import org.hack4impact.risedc.core.data.transit.METRO_TRAVEL_MODES
import org.hack4impact.risedc.core.data.transit.ROUTES_URL
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason

/**
 * The step-by-step transit route from Google's Routes API (computeRoutes), restricted to bus and subway. Field
 * names follow the v2 REST reference (developers.google.com/maps/documentation/routes/reference/rest/v2),
 * checked 2026-12-07. Returns null when Google has no route.
 *
 * @throws PlanFailure for an error status; network and parsing errors are left to the caller.
 */
internal class GoogleTransitRoutes(
    private val http: HttpClient,
    private val apiKey: String,
    private val appIdentity: Map<String, String>,
) {
    suspend fun route(origin: LatLng, destination: LatLng): ApiRoute? {
        val response = http.post(ROUTES_URL) {
            expectSuccess = false
            header("X-Goog-Api-Key", apiKey)
            appIdentity.forEach { (name, value) -> header(name, value) }
            header("X-Goog-FieldMask", FIELD_MASK)
            contentType(ContentType.Application.Json)
            setBody(
                TransitRoutesRequest(
                    origin = ApiWaypoint(ApiLocation(ApiLatLng(origin.lat, origin.lng))),
                    destination = ApiWaypoint(ApiLocation(ApiLatLng(destination.lat, destination.lng))),
                    travelMode = "TRANSIT",
                    transitPreferences = ApiTransitPreferences(allowedTravelModes = METRO_TRAVEL_MODES),
                ),
            )
        }
        if (!response.status.isSuccess()) throw PlanFailure(Reason.BadResponse) // including 429 (quota)
        // An empty reply ({}) is how Routes says there is no transit route.
        return response.body<ApiRoutesResponse>().routes.firstOrNull()
    }

    private companion object {
        private const val STEP = "routes.legs.steps"

        // Only what the trip needs: each step's mode, instruction, end, distance, time and ride details,
        // and the route's total time (for the first wait).
        val FIELD_MASK = listOf(
            "routes.duration",
            "$STEP.travelMode",
            "$STEP.navigationInstruction",
            "$STEP.startLocation",
            "$STEP.endLocation",
            "$STEP.distanceMeters",
            // The ride's line, to follow rides WMATA doesn't run.
            "$STEP.polyline",
            "$STEP.staticDuration",
            "$STEP.transitDetails",
            // transitDetails covers transitLine, but agencies is named so a narrower mask can't drop it.
            "$STEP.transitDetails.transitLine.agencies",
        ).joinToString(",")
    }
}

/** No defaults here: RiseJson leaves default values out, and a missing travelMode means driving. */
@Serializable
private data class TransitRoutesRequest(
    val origin: ApiWaypoint,
    val destination: ApiWaypoint,
    val travelMode: String,
    val transitPreferences: ApiTransitPreferences,
)

@Serializable
private data class ApiTransitPreferences(val allowedTravelModes: List<String>)

@Serializable
private data class ApiWaypoint(val location: ApiLocation)

@Serializable
internal data class ApiLocation(val latLng: ApiLatLng? = null)

/** Routes leaves out zero values, but no point in the WMATA area has a zero. */
@Serializable
internal data class ApiLatLng(val latitude: Double? = null, val longitude: Double? = null)

@Serializable
private data class ApiRoutesResponse(val routes: List<ApiRoute> = emptyList())

/** Routes leaves out zero values, so every field can be missing. Durations look like "1563s". */
@Serializable
internal data class ApiRoute(val duration: String? = null, val legs: List<ApiLeg> = emptyList())

@Serializable
internal data class ApiLeg(val steps: List<ApiStep> = emptyList())

/** RouteLegStep. [travelMode] is WALK or TRANSIT here. */
@Serializable
internal data class ApiStep(
    val travelMode: String? = null,
    val navigationInstruction: ApiNavigationInstruction? = null,
    val startLocation: ApiLocation? = null,
    val endLocation: ApiLocation? = null,
    val distanceMeters: Int? = null,
    val staticDuration: String? = null,
    val polyline: ApiPolyline? = null,
    val transitDetails: ApiTransitDetails? = null,
)

@Serializable
internal data class ApiPolyline(val encodedPolyline: String? = null)

@Serializable
internal data class ApiNavigationInstruction(val maneuver: String? = null, val instructions: String? = null)

/** RouteLegStepTransitDetails. [stopCount] includes the arrival stop and leaves out the departure stop. */
@Serializable
internal data class ApiTransitDetails(
    val stopDetails: ApiStopDetails? = null,
    val headsign: String? = null,
    val transitLine: ApiTransitLine? = null,
    val stopCount: Int? = null,
)

/** Times are RFC 3339, e.g. "2026-12-07T15:04:00Z". */
@Serializable
internal data class ApiStopDetails(
    val arrivalStop: ApiTransitStop? = null,
    val arrivalTime: String? = null,
    val departureStop: ApiTransitStop? = null,
    val departureTime: String? = null,
)

@Serializable
internal data class ApiTransitStop(val name: String? = null, val location: ApiLocation? = null)

/** [color] is a hex string like "#bf0d3e". */
@Serializable
internal data class ApiTransitLine(
    val agencies: List<ApiTransitAgency> = emptyList(),
    val name: String? = null,
    val nameShort: String? = null,
    val color: String? = null,
    val vehicle: ApiTransitVehicle? = null,
)

/** TransitAgency. */
@Serializable
internal data class ApiTransitAgency(val name: String? = null, val uri: String? = null)

/** True for WMATA (Metrobus, Metrorail), by its web address or name. */
internal fun ApiTransitAgency.isWmata(): Boolean = uri?.contains("wmata.com", ignoreCase = true) == true ||
    name?.let { WMATA_NAME.containsMatchIn(it) } == true

private val WMATA_NAME = Regex("WMATA|Metrobus|Metrorail|Washington Metropolitan Area Transit", RegexOption.IGNORE_CASE)

/** [type] is a TransitVehicleType, e.g. BUS or SUBWAY. */
@Serializable
internal data class ApiTransitVehicle(val type: String? = null)

internal fun ApiLocation?.toLatLng(): LatLng? = pointOrNull(this?.latLng?.latitude, this?.latLng?.longitude)

/** The point, or null if either part is missing or out of range. */
internal fun pointOrNull(lat: Double?, lng: Double?): LatLng? =
    if (lat == null || lng == null || !isValidCoordinate(lat, lng)) null else LatLng(lat, lng)
