package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.Place

/** A point in degrees. */
data class LatLng(val lat: Double, val lng: Double)

/** Plans a transit trip and answers only its totals, for the summary line on Transit Home (task 19). */
fun interface RoutePlanner {
    suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult
}

sealed interface RouteSummaryResult {
    data class Ready(val minutes: Int, val distanceMeters: Int) : RouteSummaryResult

    /** The planner found no transit route between the two points. */
    data object NoRoute : RouteSummaryResult

    /** One end is outside the area WMATA serves, so the planner wasn't asked. */
    data object OutsideServiceArea : RouteSummaryResult

    /** The planner couldn't answer right now; worth trying again later. */
    data class Unavailable(val reason: Reason) : RouteSummaryResult {
        enum class Reason { Offline, Timeout, QuotaExceeded, NoKey, Error }
    }
}

/**
 * A generous box around the WMATA service area (DC, and the Maryland and Virginia suburbs out to Shady Grove,
 * Greenbelt, Largo, Franconia and Ashburn). Trips with an end outside it get [RouteSummaryResult.OutsideServiceArea]
 * without a paid request.
 */
object WmataServiceArea {
    private const val SOUTH = 38.70
    private const val NORTH = 39.20
    private const val WEST = -77.55
    private const val EAST = -76.75

    fun contains(lat: Double, lng: Double): Boolean = lat in SOUTH..NORTH && lng in WEST..EAST
}
