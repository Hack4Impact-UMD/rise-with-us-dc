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
     * and not saved isn't in the place list, so it comes with its [placeName] and position too.
     */
    @Serializable
    data class TripOverview(
        val tripId: String? = null,
        val placeId: String? = null,
        val placeName: String? = null,
        val placeLat: Double? = null,
        val placeLng: Double? = null,
    ) : TransitRoute {
        /** The place this route carries itself, or null if it only has an id. */
        val unsavedPlace: Place?
            get() {
                val id = placeId ?: return null
                val name = placeName ?: return null
                return if (placeLat != null && placeLng != null) Place(id, name, placeLat, placeLng) else null
            }

        companion object {
            /** Planning to [place], saved or not. */
            fun to(place: Place) = TripOverview(
                placeId = place.id,
                placeName = place.name,
                placeLat = place.lat,
                placeLng = place.lng,
            )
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
