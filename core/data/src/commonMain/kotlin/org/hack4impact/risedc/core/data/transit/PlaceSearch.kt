package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place

/** A match for typed text: [name] ("Eastern Market") and, when known, the rest of its address. */
data class PlaceSuggestion(val id: String, val name: String, val address: String?)

sealed interface PlacePosition {
    data class Found(val at: LatLng) : PlacePosition

    /** Google no longer knows the place (an old id), or it's now outside the area: it can't be planned to. */
    data object Gone : PlacePosition

    /** Google couldn't be asked (no network, no key, a server error): try again later. */
    data object Unreachable : PlacePosition
}

/** An image to show, and who Google says must be credited with it (each with a link, when given). */
class PlacePhoto(val bytes: ByteArray, val credits: List<PhotoCredit>)

data class PhotoCredit(val name: String, val uri: String?)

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

    /** Where the place Google knows as [googlePlaceId] is now. */
    suspend fun position(googlePlaceId: String): PlacePosition

    companion object {
        const val MAX_SUGGESTIONS = 5
    }
}
