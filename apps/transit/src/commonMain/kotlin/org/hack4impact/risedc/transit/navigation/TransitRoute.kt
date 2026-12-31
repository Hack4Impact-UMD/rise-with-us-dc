package org.hack4impact.risedc.transit.navigation

import kotlinx.serialization.Serializable
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place

/**
 * Every screen in the Transit app (spec: Screens). All of them are open to everyone; there is no staff mode:
 *   Home (saved places) → TripOverview → TripStep(0..n) → YouMadeIt, with TripHelp from any step
 *   Home → Settings (pinned locations) → EditPlace
 * MyTrips and Places are the spec's old entry screens; Home replaces them for now (task 19). They and TripBuilder are
 * placeholders that nothing links to. Dev is in debug builds only.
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
     * and not saved isn't in the place list, so it comes with its name, position and photo. Navigation routes
     * can only hold simple values, not a [Place].
     */
    @Serializable
    data class TripOverview(
        val tripId: String? = null,
        val placeId: String? = null,
        val placeName: String? = null,
        val placeLat: Double? = null,
        val placeLng: Double? = null,
        val placePhoto: String? = null,
    ) : TransitRoute {
        /** The unsaved place this route carries, or null for a saved one (found by [placeId]). */
        val unsaved: Place?
            get() {
                val id = placeId ?: return null
                val name = placeName ?: return null
                return if (placeLat != null && placeLng != null) {
                    Place(id, name, placeLat, placeLng, placePhoto?.let(::PhotoRef))
                } else {
                    null
                }
            }

        companion object {
            /** Planning to [place]: a saved place by id, so planning uses its current copy (or finds it gone). */
            fun to(place: Place, saved: Boolean) = if (saved) {
                TripOverview(placeId = place.id)
            } else {
                TripOverview(null, place.id, place.name, place.lat, place.lng, place.photo?.path)
            }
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

    /** [tripId] null = new trip. */
    @Serializable
    data class TripBuilder(val tripId: String? = null) : TransitRoute

    /** Pinned Locations: the places saved on this device (Figma "Add Pinned Location"). */
    @Serializable
    data object Settings : TransitRoute

    /** Add Location ([placeId] null) or Edit Location for a saved place. */
    @Serializable
    data class EditPlace(val placeId: String? = null) : TransitRoute

    @Serializable
    data object Dev : TransitRoute

    /** The shared components, opened from [Dev]. */
    @Serializable
    data object Components : TransitRoute
}
