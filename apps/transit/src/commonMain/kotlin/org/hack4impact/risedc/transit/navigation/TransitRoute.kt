package org.hack4impact.risedc.transit.navigation

import kotlinx.serialization.Serializable
import org.hack4impact.risedc.core.data.model.Place

/**
 * Every screen in the Transit app (spec: Screens). Participant flow:
 *   Home (saved places) → TripOverview → TripStep(0..n) → YouMadeIt, with TripHelp from any step
 * MyTrips and Places are the spec's old entry screens; Home replaces them for now (task 19).
 * Staff: StaffHome → TripBuilder / StaffPlaces
 */
sealed interface TransitRoute {
    @Serializable
    data object Home : TransitRoute

    @Serializable
    data object MyTrips : TransitRoute

    @Serializable
    data object Places : TransitRoute

    /**
     * Either a saved trip ([tripId]) or a new route to a place ([placeId]). A place picked from address search
     * and not saved isn't in the place list, so it comes whole, as [unsaved] (with its Google id and photo).
     */
    @Serializable
    data class TripOverview(val tripId: String? = null, val placeId: String? = null, val unsaved: Place? = null) :
        TransitRoute {
        companion object {
            /** Planning to [place]: a saved place by id, so planning uses its current copy (or finds it gone). */
            fun to(place: Place, saved: Boolean) =
                if (saved) TripOverview(placeId = place.id) else TripOverview(placeId = place.id, unsaved = place)
        }
    }

    /** One destination per step (walk / wait / ride). [index] is zero-based. */
    @Serializable
    data class TripStep(val tripId: String, val index: Int) : TransitRoute

    @Serializable
    data class YouMadeIt(val tripId: String) : TransitRoute

    /** "Ask a staff member for help", from any trip step. */
    @Serializable
    data object TripHelp : TransitRoute

    @Serializable
    data object StaffHome : TransitRoute

    /** [tripId] null = new trip. */
    @Serializable
    data class TripBuilder(val tripId: String? = null) : TransitRoute

    @Serializable
    data object StaffPlaces : TransitRoute

    @Serializable
    data object Dev : TransitRoute
}
