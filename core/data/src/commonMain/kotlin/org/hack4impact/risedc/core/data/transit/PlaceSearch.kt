package org.hack4impact.risedc.core.data.transit

/**
 * A match for typed text: [name] ("Adele H. Stamp Student Union"), the rest of its address when known, and where
 * it is. From OpenStreetMap, whose data may be kept (with credit), so a picked place is saved like any other.
 */
data class PlaceSuggestion(val id: String, val name: String, val address: String?, val lat: Double, val lng: Double)

/** Finds places for typed text. Searches only the WMATA area. */
fun interface PlaceSearch {
    /** Up to [MAX_SUGGESTIONS] matches for [text], best first; empty if none, null if the search failed. */
    suspend fun suggest(text: String): List<PlaceSuggestion>?

    companion object {
        const val MAX_SUGGESTIONS = 5
    }
}
