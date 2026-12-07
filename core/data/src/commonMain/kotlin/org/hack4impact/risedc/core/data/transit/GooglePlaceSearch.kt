package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place

/**
 * [PlaceSearch] over Google's Places API (New): Autocomplete for the matches, then Place Details for the one
 * picked, in one session so they bill as one search. Uses the build's Google Maps key (the Routes key; decision
 * 0008). Only the picked place's name and position are kept, and only if staff save it.
 *
 * Never throws except for cancellation: a failure is null.
 */
internal class GooglePlaceSearch(
    httpClient: HttpClient,
    private val apiKey: String,
    private val appIdentity: Map<String, String> = emptyMap(),
) : PlaceSearch {
    // The photo from the last lookup of each place, held only until it's shown (never saved). Callers are on the
    // main thread (ViewModels, TripSession); the map isn't safe from several threads at once.
    private val photoNames = mutableMapOf<String, ApiPhoto>()

    private val http = httpClient.config {
        install(HttpTimeout) {
            requestTimeoutMillis = TIMEOUT_MILLIS
            socketTimeoutMillis = TIMEOUT_MILLIS
        }
    }

    override suspend fun suggest(text: String, session: String): List<PlaceSuggestion>? = orNull {
        val response = http.post(AUTOCOMPLETE_URL) {
            expectSuccess = false
            identify()
            contentType(ContentType.Application.Json)
            setBody(
                AutocompleteRequest(
                    input = text,
                    sessionToken = session,
                    includedRegionCodes = listOf("us"),
                    locationRestriction = LocationRestriction(SERVICE_AREA),
                ),
            )
        }
        // A refused or failed call is null, not "no matches".
        response.bodyIfOk<AutocompleteResponse>()?.let { reply ->
            reply.suggestions.orEmpty().mapNotNull {
                it.placePrediction?.toSuggestion()
            }.take(PlaceSearch.MAX_SUGGESTIONS)
        }
    }

    override suspend fun place(suggestion: PlaceSuggestion, session: String, newId: String): Place? = orNull {
        val response = http.get("$DETAILS_URL/${suggestion.id.encodeURLPathPart()}") {
            expectSuccess = false
            identify()
            // id and photos are Google's free IDs Only group, location its Essentials group (10,000 free a month).
            // The name comes from the match: displayName would make it a Pro lookup.
            header("X-Goog-FieldMask", "id,location,photos")
            parameter("sessionToken", session)
        }
        val details = response.bodyIfOk<PlaceDetails>() ?: return@orNull null
        val at = details.location ?: return@orNull null
        // A place outside the area can't be planned to; Autocomplete shouldn't offer one, but check.
        if (!WmataServiceArea.contains(at.latitude, at.longitude)) return@orNull null
        details.photos.firstOrNull()?.let { photoNames[suggestion.id] = it }
        Place(
            newId,
            suggestion.name,
            at.latitude,
            at.longitude,
            googlePlaceId = suggestion.id,
        )
    }

    override suspend fun photo(googlePlaceId: String): PlacePhoto? = orNull {
        val photo = photoNames[googlePlaceId] ?: photoOf(googlePlaceId) ?: return@orNull null
        // Used once: Google's photo names expire and mustn't be kept.
        photoNames.remove(googlePlaceId)
        val name = photo.name ?: return@orNull null
        val media = http.get("https://places.googleapis.com/v1/$name/media") {
            expectSuccess = false
            identify()
            parameter("maxWidthPx", PHOTO_WIDTH_PX)
            // Returns the image's address instead of the image, so the key isn't sent to the image server.
            parameter("skipHttpRedirect", true)
        }.bodyIfOk<PhotoMedia>()?.photoUri ?: return@orNull null
        // Google's examples include addresses without the scheme ("//lh3.googleusercontent.com/...").
        val image = http.get(if (media.startsWith("//")) "https:$media" else media) { expectSuccess = false }
        if (!image.status.isSuccess()) return@orNull null
        val credits = photo.authorAttributions.mapNotNull { author ->
            val uri = author.uri?.let { if (it.startsWith("//")) "https:$it" else it }
            author.displayName?.let { PhotoCredit(it, uri) }
        }
        PlacePhoto(image.body(), credits)
    }

    // Location only: Google's Essentials group (10,000 free a month).
    override suspend fun position(googlePlaceId: String): PlacePosition = orNull {
        val response = http.get("$DETAILS_URL/${googlePlaceId.encodeURLPathPart()}") {
            expectSuccess = false
            identify()
            header("X-Goog-FieldMask", "location")
        }
        // 404 (NOT_FOUND) and 400 (INVALID_REQUEST) are how Places answers an id it no longer knows.
        if (response.status.value == NOT_FOUND || response.status.value == BAD_REQUEST) return@orNull PlacePosition.Gone
        val at = response.bodyIfOk<PlaceDetails>()?.location ?: return@orNull PlacePosition.Unreachable
        if (WmataServiceArea.contains(at.latitude, at.longitude)) {
            PlacePosition.Found(LatLng(at.latitude, at.longitude))
        } else {
            PlacePosition.Gone
        }
    } ?: PlacePosition.Unreachable

    /** The place's first photo, from a fresh lookup (only the photos field: Google's free IDs Only group). */
    private suspend fun photoOf(googlePlaceId: String): ApiPhoto? = http.get(
        "$DETAILS_URL/${googlePlaceId.encodeURLPathPart()}",
    ) {
        expectSuccess = false
        identify()
        header("X-Goog-FieldMask", "photos")
    }.bodyIfOk<PlaceDetails>()?.photos?.firstOrNull()

    private fun io.ktor.client.request.HttpRequestBuilder.identify() {
        header("X-Goog-Api-Key", apiKey)
        appIdentity.forEach { (name, value) -> header(name, value) }
    }

    private suspend inline fun <reified T> HttpResponse.bodyIfOk(): T? = if (status.isSuccess()) body<T>() else null

    // Broad on purpose: a wasmJs fetch failure is a plain Error. Cancellation is rethrown.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T> orNull(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }

    private companion object {
        const val AUTOCOMPLETE_URL = "https://places.googleapis.com/v1/places:autocomplete"
        const val DETAILS_URL = "https://places.googleapis.com/v1/places"
        const val TIMEOUT_MILLIS = 10_000L
        const val PHOTO_WIDTH_PX = 800
        const val NOT_FOUND = 404
        const val BAD_REQUEST = 400
        val SERVICE_AREA = Rectangle(LatLngLiteral(38.70, -77.55), LatLngLiteral(39.20, -76.75))
    }
}

private fun ApiPlacePrediction.toSuggestion(): PlaceSuggestion? {
    val main = structuredFormat?.mainText?.text ?: text?.text
    return if (placeId == null ||
        main == null
    ) {
        null
    } else {
        PlaceSuggestion(placeId, main, structuredFormat?.secondaryText?.text)
    }
}

@Serializable
private data class AutocompleteRequest(
    val input: String,
    val sessionToken: String,
    val includedRegionCodes: List<String>,
    val locationRestriction: LocationRestriction,
)

@Serializable
private data class LocationRestriction(val rectangle: Rectangle)

@Serializable
private data class Rectangle(val low: LatLngLiteral, val high: LatLngLiteral)

@Serializable
private data class LatLngLiteral(val latitude: Double, val longitude: Double)

@Serializable
private data class AutocompleteResponse(val suggestions: List<ApiSuggestion>? = null)

@Serializable
private data class ApiSuggestion(val placePrediction: ApiPlacePrediction? = null)

@Serializable
private data class ApiPlacePrediction(
    val placeId: String? = null,
    val text: ApiText? = null,
    val structuredFormat: ApiStructuredFormat? = null,
)

@Serializable
private data class ApiStructuredFormat(val mainText: ApiText? = null, val secondaryText: ApiText? = null)

@Serializable
private data class ApiText(val text: String? = null)

@Serializable
private data class PlaceDetails(
    val displayName: ApiText? = null,
    val location: LatLngLiteral? = null,
    val photos: List<ApiPhoto> = emptyList(),
)

/** [name] is the photo's resource name; it expires and mustn't be stored. */
@Serializable
private data class ApiPhoto(val name: String? = null, val authorAttributions: List<ApiAuthor> = emptyList())

@Serializable
private data class ApiAuthor(val displayName: String? = null, val uri: String? = null)

@Serializable
private data class PhotoMedia(val photoUri: String? = null)
