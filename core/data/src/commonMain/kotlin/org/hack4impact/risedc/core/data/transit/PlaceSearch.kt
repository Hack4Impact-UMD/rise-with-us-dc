package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place

/** A match for typed text: [name] ("Eastern Market") and, when known, the rest of its address. */
data class PlaceSuggestion(val id: String, val name: String, val address: String?)

/** An image to show, and the name Google says must be shown with it. */
class PlacePhoto(val bytes: ByteArray, val credit: String?)

/** Finds places for text typed in staff mode (task 19). Searches only the WMATA area. */
interface PlaceSearch {
    /**
     * Up to [MAX_SUGGESTIONS] matches for [text], best first; empty if none, null if the search failed (no
     * network, a bad reply). [session] groups a search's calls with the [place] call that ends it, as Google
     * bills them together; start a new one after each pick.
     */
    suspend fun suggest(text: String, session: String): List<PlaceSuggestion>?

    /** The place [suggestion] names, with its position, or null if it couldn't be looked up. */
    suspend fun place(suggestion: PlaceSuggestion, session: String, newId: String): Place?

    /**
     * A photo of the place Google knows as [googlePlaceId], sized for a phone, with the photographer to credit;
     * null if it has none or it couldn't be loaded. Not to be stored: Google's terms allow showing it only.
     */
    suspend fun photo(googlePlaceId: String): PlacePhoto?

    /** Where the place Google knows as [googlePlaceId] is now; null if it couldn't be looked up. */
    suspend fun position(googlePlaceId: String): LatLng?

    companion object {
        const val MAX_SUGGESTIONS = 5
    }
}
