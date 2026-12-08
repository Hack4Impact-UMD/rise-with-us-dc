package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Photon's reply shape, from a live search for "Stamp Student Union" on 2026-12-07 (cut down). */
class PhotonPlaceSearchTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun search(status: HttpStatusCode = HttpStatusCode.OK, reply: () -> String) = PhotonPlaceSearch(
        HttpClient(
            MockEngine { request ->
                requests += request
                respond(reply(), status, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ) {
            install(ContentNegotiation) { json(RiseJson) }
            expectSuccess = true
        },
        "RiseDC-Test/1",
    )

    private val stamp = """{"type":"FeatureCollection","features":[
      {"geometry":{"coordinates":[-76.9447202,38.9881645],"type":"Point"},"type":"Feature",
       "properties":{"osm_type":"W","osm_id":24379946,"name":"Adele H. Stamp Student Union","housenumber":"3972",
       "street":"Campus Drive","city":"College Park","state":"MD"}},
      {"geometry":{"coordinates":[-76.94,38.98],"type":"Point"},"type":"Feature",
       "properties":{"osm_type":"N","osm_id":1,"housenumber":"4000","street":"Campus Drive","city":"College Park"}},
      {"geometry":{"coordinates":[-76.6122,39.2904],"type":"Point"},"type":"Feature",
       "properties":{"osm_type":"N","osm_id":2,"name":"Somewhere in Baltimore"}}
    ]}"""

    @Test
    fun matchesHaveANameAnAddressAndAPositionInTheArea() = runTest {
        val found = search { stamp }.suggest("Stamp Student Union")
        assertEquals(
            listOf(
                PlaceSuggestion(
                    "W24379946",
                    "Adele H. Stamp Student Union",
                    "3972 Campus Drive, College Park",
                    38.9881645,
                    -76.9447202,
                ),
                // No name: the street address is the name.
                PlaceSuggestion("N1", "4000 Campus Drive", "College Park", 38.98, -76.94),
            ),
            found,
        )
        val sent = requests.single()
        assertEquals("Stamp Student Union", sent.url.parameters["q"])
        assertEquals("5", sent.url.parameters["limit"])
        assertEquals("-77.55,38.70,-76.75,39.20", sent.url.parameters["bbox"])
        // Not from a browser: there the page names the app (see sendsUserAgent).
        assertEquals(if (sendsUserAgent) "RiseDC-Test/1" else null, sent.headers[HttpHeaders.UserAgent])
    }

    @Test
    fun noMatchesIsEmptyAndAFailureIsNull() = runTest {
        assertEquals(emptyList(), search { """{"features":[]}""" }.suggest("zzzz"))
        assertNull(search(HttpStatusCode.TooManyRequests) { "{}" }.suggest("x"))
        assertNull(search { "{not json" }.suggest("x"))
        assertNull(search { throw IOException("offline") }.suggest("x"))
    }

    @Test
    fun repeatsBlanksAndAnEmptySearchAreHandled() = runTest {
        val messy = """{"features":[
          {"geometry":{"coordinates":[-77.0,38.9]},"properties":{"osm_type":"W","osm_id":1,"name":"A Place","city":""}},
          {"geometry":{"coordinates":[-77.0,38.9]},"properties":{"osm_type":"W","osm_id":1,"name":"A Place"}},
          {"geometry":{"coordinates":[-77.01,38.91]},"properties":{"name":" ","street":"K Street","housenumber":"10"}}
        ]}"""
        val found = search { messy }.suggest("place")!!
        // One row per place (the list is keyed by id), no trailing comma, a blank name falls back to the street.
        assertEquals(listOf("A Place", "10 K Street"), found.map { it.name })
        assertEquals(listOf(null, null), found.map { it.address })
        assertEquals(found.map { it.id }.toSet().size, found.size)
        assertEquals(emptyList(), search { messy }.suggest("   "))
        assertEquals(1, requests.size)
    }
}
