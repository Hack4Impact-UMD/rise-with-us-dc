package org.hack4impact.risedc.core.data.transit

import kotlinx.coroutines.flow.first
import org.hack4impact.risedc.core.data.model.Place
import kotlin.time.Duration.Companion.days

/**
 * Google's terms let an app keep coordinates from the Places API for 30 days at most (place ids for good).
 * Saved places found by address search are refreshed before then, and a trip is always planned to fresh
 * coordinates when Google can be reached.
 */
object GooglePositions {
    /** Google's limit. Older coordinates aren't used. */
    val MAX_AGE_MILLIS = 30.days.inWholeMilliseconds

    /** Refreshed when opened after this, leaving days to spare for a tablet that's off for a while. */
    val REFRESH_AFTER_MILLIS = 25.days.inWholeMilliseconds

    /** [place] can still use its saved coordinates at [now]: not from Google, or fetched under 30 days ago. */
    fun usable(place: Place, now: Long): Boolean = place.googlePlaceId == null ||
        place.positionFetchedAtMillis?.let { now - it in 0..MAX_AGE_MILLIS } == true

    /**
     * [place] with Google's current coordinates, saved in [store] if it's saved there; [place] itself if it isn't
     * Google's. Null if they couldn't be fetched and the saved ones are too old to use.
     */
    suspend fun fresh(place: Place, search: PlaceSearch?, store: PlaceStore, now: Long): Place? {
        val at = place.googlePlaceId?.let { search?.position(it) }
        return when {
            place.googlePlaceId == null -> place
            at == null -> place.takeIf { usable(it, now) }
            else -> place.copy(lat = at.lat, lng = at.lng, positionFetchedAtMillis = now).also { updated ->
                if (store.get(place.id) != null) store.save(updated)
            }
        }
    }

    /** Refreshes every saved Google place fetched over 25 days ago (on opening Home). */
    suspend fun refreshSaved(store: PlaceStore, search: PlaceSearch, now: Long) {
        store.observeAll().first()
            .filter { it.googlePlaceId != null && now - (it.positionFetchedAtMillis ?: 0) > REFRESH_AFTER_MILLIS }
            .forEach { fresh(it, search, store, now) }
    }
}
