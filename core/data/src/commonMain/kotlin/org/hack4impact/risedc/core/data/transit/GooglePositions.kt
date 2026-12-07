package org.hack4impact.risedc.core.data.transit

import kotlinx.coroutines.flow.first
import org.hack4impact.risedc.core.data.model.Place
import kotlin.time.Duration.Companion.days

/**
 * Google's terms let an app keep coordinates from the Places API for 30 days at most (place ids for good).
 * Saved places found by address search are refreshed before then; when a refresh can't happen in time, their
 * coordinates are cleared (kept as 0, 0 with no fetch time) until Google can be asked again. A trip is always
 * planned to fresh coordinates when Google can be reached.
 */
object GooglePositions {
    /** Google's limit. Older coordinates aren't used, and are cleared. */
    val MAX_AGE_MILLIS = 30.days.inWholeMilliseconds

    /** Refreshed when the app starts after this, leaving days to spare for a tablet that's off for a while. */
    val REFRESH_AFTER_MILLIS = 25.days.inWholeMilliseconds

    /** [place]'s coordinates can be used at [now]: not from Google, or fetched no more than 30 days ago. */
    fun usable(place: Place, now: Long): Boolean = place.googlePlaceId == null ||
        place.positionFetchedAtMillis?.let { now - it in 0..MAX_AGE_MILLIS } == true

    /** [place] with its Google coordinates removed, for when they can't be kept any longer. */
    fun cleared(place: Place): Place = place.copy(lat = 0.0, lng = 0.0, positionFetchedAtMillis = null)

    sealed interface Fresh {
        data class Ready(val place: Place) : Fresh

        /** Google no longer knows the place. */
        data object Gone : Fresh

        /** Google couldn't be asked, and the saved coordinates are too old to use. */
        data object Unreachable : Fresh
    }

    /**
     * [place] with Google's current coordinates, also saved in [store] if it's saved there; [place] itself if it
     * isn't Google's.
     */
    suspend fun fresh(place: Place, search: PlaceSearch?, store: PlaceStore, now: Long): Fresh {
        val id = place.googlePlaceId ?: return Fresh.Ready(place)
        return when (val position = search?.position(id) ?: PlacePosition.Unreachable) {
            is PlacePosition.Found -> {
                val at = position.at
                val change = { p: Place -> p.copy(lat = at.lat, lng = at.lng, positionFetchedAtMillis = now) }
                Fresh.Ready(store.update(place.id, change) ?: change(place))
            }
            PlacePosition.Gone -> Fresh.Gone
            PlacePosition.Unreachable -> if (usable(place, now)) Fresh.Ready(place) else Fresh.Unreachable
        }
    }

    /**
     * On app start: refreshes every saved Google place fetched over 25 days ago, and clears the coordinates of any
     * that can't be refreshed and are over 30 days old (or that Google no longer knows).
     */
    suspend fun refreshSaved(store: PlaceStore, search: PlaceSearch?, now: Long) {
        val due = store.observeAll().first()
            .filter { it.googlePlaceId != null && now - (it.positionFetchedAtMillis ?: 0) > REFRESH_AFTER_MILLIS }
        for (place in due) {
            if (fresh(place, search, store, now) !is Fresh.Ready) {
                store.update(place.id) { if (usable(it, now)) it else cleared(it) }
            }
        }
    }
}
