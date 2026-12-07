package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Replies in the shapes Places API (New) returned for public places on 2026-12-07. */
class GooglePlaceSearchTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun search(status: HttpStatusCode = HttpStatusCode.OK, reply: (HttpRequestData) -> String) =
        GooglePlaceSearch(
            HttpClient(
                MockEngine { request ->
                    requests += request
                    respond(reply(request), status, headersOf(HttpHeaders.ContentType, "application/json"))
                },
            ) {
                install(ContentNegotiation) { json(RiseJson) }
                expectSuccess = true
            },
            apiKey = "maps-key",
            appIdentity = mapOf("X-Android-Package" to "org.example"),
        )

    private fun prediction(id: String, main: String, rest: String) =
        """{"placePrediction":{"placeId":"$id","text":{"text":"$main, $rest"},
        "structuredFormat":{"mainText":{"text":"$main"},"secondaryText":{"text":"$rest"}}}}"""

    private val sixMatches = """{"suggestions":[${(1..6).joinToString(",") {
        prediction("p$it", "Place $it", "Washington, DC, USA")
    }}]}"""

    @Test
    fun suggestionsAreTheFirstFiveInTheAreaWithTheKeyAndSession() = runTest {
        val found = search { sixMatches }.suggest("Eastern Market", "session-1")
        assertEquals((1..5).map { PlaceSuggestion("p$it", "Place $it", "Washington, DC, USA") }, found)

        val sent = requests.single()
        assertTrue(sent.url.toString().endsWith("places:autocomplete"))
        assertEquals("maps-key", sent.headers["X-Goog-Api-Key"])
        assertEquals("org.example", sent.headers["X-Android-Package"])
        val body = (sent.body as TextContent).text
        assertTrue("\"input\":\"Eastern Market\"" in body, body)
        assertTrue("\"sessionToken\":\"session-1\"" in body, body)
        assertTrue("\"locationRestriction\":{\"rectangle\"" in body, body)
    }

    @Test
    fun noMatchesIsEmptyAndAFailureIsNull() = runTest {
        assertEquals(emptyList(), search { "{}" }.suggest("zzzz", "s"))
        assertNull(
            search(HttpStatusCode.Forbidden) {
                """{"error":{"status":"PERMISSION_DENIED"}}"""
            }.suggest("x", "s"),
        )
        assertNull(search { "{not json" }.suggest("x", "s"))
        assertNull(search { throw IOException("offline") }.suggest("x", "s"))
    }

    @Test
    fun thePickedPlaceHasGooglesNameAndPosition() = runTest {
        val match = PlaceSuggestion("ChIJY8iLSTK4t4kRODLIp7hlw1Q", "Eastern Market", "7th Street Southeast")
        val place = search {
            """{"id":"ChIJY8iLSTK4t4kRODLIp7hlw1Q","location":{"latitude":38.8864481,"longitude":-76.996479},
            "displayName":{"text":"Eastern Market","languageCode":"en"}}"""
        }.place(match, "session-1", newId = "new-place")
        assertEquals(
            Place("new-place", "Eastern Market", 38.8864481, -76.996479, googlePlaceId = "ChIJY8iLSTK4t4kRODLIp7hlw1Q"),
            place,
        )

        val sent = requests.single()
        assertTrue(sent.url.encodedPath.endsWith("/v1/places/ChIJY8iLSTK4t4kRODLIp7hlw1Q"), sent.url.toString())
        assertEquals("session-1", sent.url.parameters["sessionToken"])
        assertEquals("id,location,photos", sent.headers["X-Goog-FieldMask"])
    }

    @Test
    fun aPlaceWithoutAPositionOrOutsideTheAreaIsNull() = runTest {
        val match = PlaceSuggestion("p", "Somewhere", null)
        assertNull(search { """{"displayName":{"text":"Somewhere"}}""" }.place(match, "s", "id"))
        val baltimore = """{"location":{"latitude":39.2904,"longitude":-76.6122}}"""
        assertNull(search { baltimore }.place(match, "s", "id"))
    }

    private val photoName = "places/p1/photos/AUc1"
    private val details = """{"id":"p1","location":{"latitude":38.8864481,"longitude":-76.996479},
        "displayName":{"text":"Eastern Market"},
        "photos":[{"name":"$photoName","authorAttributions":[{"displayName":"A Photographer","uri":"//maps.example/contrib/1"}]}]}"""

    private fun replies(request: HttpRequestData) = when {
        request.url.encodedPath.endsWith("/media") -> """{"name":"$photoName/media","photoUri":"//lh3.example/photo"}"""
        request.url.host == "lh3.example" -> "jpeg-bytes"
        else -> details
    }

    @Test
    fun aPickedPlacesPhotoIsShownWithoutASecondLookupAndCredited() = runTest {
        val search = search(reply = ::replies)
        search.place(PlaceSuggestion("p1", "Eastern Market", null), "s", "id")
        val photo = search.photo("p1")
        assertEquals("jpeg-bytes", photo?.bytes?.decodeToString())
        assertEquals(listOf(PhotoCredit("A Photographer", "https://maps.example/contrib/1")), photo?.credits)

        val (lookup, media, image) = requests
        assertTrue(lookup.url.encodedPath.endsWith("/places/p1"))
        assertEquals("/v1/$photoName/media", media.url.encodedPath)
        assertEquals("800", media.url.parameters["maxWidthPx"])
        assertEquals("true", media.url.parameters["skipHttpRedirect"])
        assertEquals("maps-key", media.headers["X-Goog-Api-Key"])
        // The image server gets no key.
        assertEquals("https://lh3.example/photo", image.url.toString())
        assertNull(image.headers["X-Goog-Api-Key"])
    }

    @Test
    fun aSavedPlacesPhotoIsLookedUpFreshEachTime() = runTest {
        val search = search(reply = ::replies)
        search.photo("p1")
        search.photo("p1")
        val lookups = requests.filter { it.url.encodedPath.endsWith("/places/p1") }
        // Google's photo names expire and mustn't be kept, so each showing asks again, for photos only.
        assertEquals(2, lookups.size)
        assertTrue(lookups.all { it.headers["X-Goog-FieldMask"] == "photos" })
    }

    @Test
    fun noPhotoOrAFailureIsNull() = runTest {
        assertNull(search { """{"id":"p1"}""" }.photo("p1"))
        assertNull(search(HttpStatusCode.Forbidden) { "{}" }.photo("p1"))
    }

    @Test
    fun aPositionIsLookedUpWithTheLocationOnly() = runTest {
        val search = search { """{"location":{"latitude":38.8864481,"longitude":-76.996479}}""" }
        assertEquals(PlacePosition.Found(LatLng(38.8864481, -76.996479)), search.position("p1"))
        assertEquals("location", requests.single().headers["X-Goog-FieldMask"])
        // Outside the area, or an id Google no longer knows: gone. A server error or no network: try later.
        assertEquals(
            PlacePosition.Gone,
            search { """{"location":{"latitude":39.2904,"longitude":-76.6122}}""" }.position("far"),
        )
        assertEquals(PlacePosition.Gone, search(HttpStatusCode.NotFound) { "{}" }.position("old"))
        assertEquals(PlacePosition.Unreachable, search(HttpStatusCode.ServiceUnavailable) { "{}" }.position("p1"))
        assertEquals(PlacePosition.Unreachable, search { throw IOException("offline") }.position("p1"))
    }
}
