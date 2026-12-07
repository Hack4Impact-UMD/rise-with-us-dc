package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.model.Trip

/**
 * Plans a trip from where the person is to [Place], step by step, so the trip screens can follow it. The origin
 * goes only to the route planner; it is never logged or saved (decision 0008).
 */
fun interface TripPlanner {
    suspend fun plan(origin: LatLng, place: Place): TripPlanResult
}

sealed interface TripPlanResult {
    /** A new AD_HOC trip, with every position the trip engine needs. */
    data class Planned(val trip: Trip) : TripPlanResult

    data class Unavailable(val reason: Reason) : TripPlanResult {
        enum class Reason {
            /** No transit route between the two points, or one end is outside the area WMATA serves. */
            NoRoute,

            /** The network or a service couldn't be reached, or took too long. */
            NoNetwork,

            /** This build has no key for the route planner (always the case on web). */
            NoKey,

            /** A service answered with something we couldn't read, an error status, or a quota limit. */
            BadResponse,

            /**
             * A route exists, but it can't be followed automatically: a ride that isn't Metrobus or Metrorail,
             * a stop or station WMATA doesn't list, or a step without the position the engine needs.
             */
            CantFollow,
        }
    }
}
