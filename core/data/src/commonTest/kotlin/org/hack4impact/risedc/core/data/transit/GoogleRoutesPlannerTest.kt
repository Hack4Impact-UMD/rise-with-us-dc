package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GoogleRoutesPlannerTest {
    private val metroCenter = LatLng(38.8983, -77.0281)
    private val unionStation = BundledPlaces.all.first()
    private val baltimore = Place("baltimore", "Baltimore", 39.2904, -76.6122)

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    // Configured like riseHttpClient (expectSuccess = true), so a status check that relies on the shared
    // client's settings fails here too.
    private fun planner(
        identity: Map<String, String> = emptyMap(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ) = GoogleRoutesPlanner(
        HttpClient(MockEngine(handler)) {
            install(ContentNegotiation) { json(RiseJson) }
            expectSuccess = true
        },
        "test-key",
        identity,
    )

    @Test
    fun readsDurationAndDistanceAndSendsAKeyAndFieldMask() = runTest {
        var request: HttpRequestData? = null
        val result = planner {
            request = it
            respond("""{"routes":[{"distanceMeters":6759,"duration":"1563s"}]}""", HttpStatusCode.OK, jsonHeaders)
        }.summary(metroCenter, unionStation)

        // 1563 s is 26.05 minutes; a summary never promises less time than the route takes.
        assertEquals(RouteSummaryResult.Ready(minutes = 27, distanceMeters = 6759), result)
        val sent = request!!
        assertEquals("test-key", sent.headers["X-Goog-Api-Key"])
        assertEquals("routes.duration,routes.distanceMeters", sent.headers["X-Goog-FieldMask"])
        val body = (sent.body as TextContent).text
        assertTrue("\"travelMode\":\"TRANSIT\"" in body, body)
        // The same kind of route the trip planner will plan: Metrobus and Metrorail only.
        assertTrue("\"allowedTravelModes\":[\"BUS\",\"SUBWAY\"]" in body, body)
    }

    @Test
    fun anEmptyReplyMeansNoRoute() = runTest {
        assertEquals(
            RouteSummaryResult.NoRoute,
            planner { respond("{}", HttpStatusCode.OK, jsonHeaders) }.summary(metroCenter, unionStation),
        )
    }

    @Test
    fun outsideTheServiceAreaDoesNotCallGoogle() = runTest {
        var calls = 0
        val result = planner {
            calls++
            respond("{}", HttpStatusCode.OK, jsonHeaders)
        }.summary(metroCenter, baltimore)
        assertEquals(RouteSummaryResult.OutsideServiceArea, result)
        assertEquals(0, calls)
    }

    @Test
    fun failuresAreUnavailableWithAReason() = runTest {
        val cases = listOf(
            HttpStatusCode.TooManyRequests to Reason.QuotaExceeded,
            HttpStatusCode.Forbidden to Reason.Error,
            HttpStatusCode.InternalServerError to Reason.Error,
        )
        for ((status, reason) in cases) {
            assertEquals(
                RouteSummaryResult.Unavailable(reason),
                planner { respond("{}", status, jsonHeaders) }.summary(metroCenter, unionStation),
                "$status",
            )
        }
        assertEquals(
            RouteSummaryResult.Unavailable(Reason.Offline),
            planner { throw IOException("no network") }.summary(metroCenter, unionStation),
        )
    }

    @Test
    fun repliesThatAreNotTheExpectedJsonAreUnavailableNotACrash() = runTest {
        val replies = listOf(
            // A Wi-Fi sign-in page answering instead of Google.
            respondWith("<html>Sign in to Wi-Fi</html>", headersOf(HttpHeaders.ContentType, "text/html")),
            respondWith("{not json", jsonHeaders),
            respondWith("""{"routes":[{"duration":"soon"}]}""", jsonHeaders),
        )
        for (reply in replies) {
            assertEquals(
                RouteSummaryResult.Unavailable(Reason.Error),
                planner(handler = reply).summary(metroCenter, unionStation),
            )
        }
    }

    @Test
    fun aMissingDurationIsAZeroSecondTrip() = runTest {
        assertEquals(
            RouteSummaryResult.Ready(minutes = 1, distanceMeters = 10),
            planner { respond("""{"routes":[{"distanceMeters":10}]}""", HttpStatusCode.OK, jsonHeaders) }
                .summary(metroCenter, unionStation),
        )
    }

    @Test
    fun sendsTheAppIdentitySoARestrictedKeyIsAccepted() = runTest {
        var request: HttpRequestData? = null
        planner(identity = mapOf("X-Android-Package" to "org.example.app", "X-Android-Cert" to "AB12")) {
            request = it
            respond("{}", HttpStatusCode.OK, jsonHeaders)
        }.summary(metroCenter, unionStation)
        val sent = request!!
        assertEquals("org.example.app", sent.headers["X-Android-Package"])
        assertEquals("AB12", sent.headers["X-Android-Cert"])
    }

    private fun respondWith(
        text: String,
        headers: Headers,
    ): suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = {
        respond(text, HttpStatusCode.OK, headers)
    }

    @Test
    fun cancellationIsNotSwallowed() = runTest {
        assertFailsWith<CancellationException> {
            planner { throw CancellationException("left the sheet") }.summary(metroCenter, unionStation)
        }
    }
}
