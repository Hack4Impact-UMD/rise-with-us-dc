package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.network.testApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class TransitArrivalsTest {

    private class FakeClock(var now: Instant = Instant.fromEpochSeconds(1_800_000_000)) : Clock {
        override fun now() = now
        fun advance(by: Duration) {
            now += by
        }
    }

    /** A fake key API: answers by URL path and counts prediction requests. */
    private class FakeWmata(scope: TestScope) {
        var railBody = RAIL
        var busBody = BUS
        var fail = false
        var delayBy = Duration.ZERO
        val predictionUrls = mutableListOf<String>()

        val client = HttpClient(
            MockEngine.create {
                dispatcher = StandardTestDispatcher(scope.testScheduler)
                addHandler { request -> handle(request) }
            },
        ) { expectSuccess = true }
        val api = testApi(client)

        /** How old the server says its copy is, whatever this device's clock says. */
        var serverAge: Duration? = null

        private suspend fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
            val path = request.url.encodedPath
            val prediction = "/arrivals/" in path
            if (prediction) predictionUrls += request.url.toString()
            if (delayBy > Duration.ZERO) delay(delayBy)
            return when {
                prediction && fail -> respond("oops", HttpStatusCode.InternalServerError)
                path.endsWith("/arrivals/rail") -> json(railBody)
                else -> json(busBody)
            }
        }

        private fun MockRequestHandleScope.json(body: String) = respond(
            body,
            HttpStatusCode.OK,
            headers {
                append(HttpHeaders.ContentType, "application/json")
                serverAge?.let {
                    append("Date", "Mon, 21 Dec 2026 12:00:00 GMT")
                    append("X-Fetched-At", (Instant.parse("2026-12-21T12:00:00Z") - it).toString())
                }
            },
        )
    }

    private val metroCenter = Station("A01", "Metro Center")
    private val glenmont = Station("B11", "Glenmont")
    private val shadyGrove = Station("A15", "Shady Grove")
    private val stop = BusStop("1001195", "Some stop")

    @Test
    fun railMapsStatusesFiltersLineAndDirectionAndSorts() = runTest {
        val wmata = FakeWmata(this)
        val arrivals = TransitArrivals(wmata.api, FakeClock())

        val result = assertIs<ArrivalsResult.Arrivals>(arrivals.railArrivals(metroCenter, RailLine.RD, glenmont))

        assertEquals(
            listOf(
                Arrival("RD", "Glenmont", 0, ArrivalStatus.BOARDING),
                Arrival("RD", "Glenmont", 3, ArrivalStatus.MINUTES),
                // Ends early, but still our way.
                Arrival("RD", "Silver Spring", 7, ArrivalStatus.MINUTES),
            ),
            result.list,
        )
        assertEquals("A01,C01", Url(wmata.predictionUrls.single()).parameters["station"])
    }

    @Test
    fun railOtherDirection() = runTest {
        val arrivals = TransitArrivals(FakeWmata(this).api, FakeClock())

        val result = assertIs<ArrivalsResult.Arrivals>(arrivals.railArrivals(metroCenter, RailLine.RD, shadyGrove))

        assertEquals(listOf(Arrival("RD", "Shady Grove", 0, ArrivalStatus.ARRIVING)), result.list)
    }

    @Test
    fun aTrainWithoutADestinationCodeIsReadByItsName() = runTest {
        // As WMATA answered for Metro Center on 2026-12-21.
        val wmata = FakeWmata(this).apply {
            railBody = """{"Trains":[
                {"Line":"RD","DestinationCode":null,"DestinationName":"Shady Grv","Group":"2","Min":"2"},
                {"Line":"RD","DestinationCode":"B11","DestinationName":"Glenmont","Group":"1","Min":"5"}]}"""
        }
        val arrivals = TransitArrivals(wmata.api, FakeClock())

        val west = assertIs<ArrivalsResult.Arrivals>(arrivals.railArrivals(metroCenter, RailLine.RD, shadyGrove))
        val east = assertIs<ArrivalsResult.Arrivals>(arrivals.railArrivals(metroCenter, RailLine.RD, glenmont))

        assertEquals(listOf(2), west.list.map { it.minutes })
        assertEquals(listOf(5), east.list.map { it.minutes })
    }

    @Test
    fun trainsBothWaysOnOneTrackAreNotGuessedFromTheGroup() = runTest {
        val wmata = FakeWmata(this).apply {
            railBody = """{"Trains":[
                {"Line":"RD","DestinationCode":null,"DestinationName":"Shady Grove","Group":"2","Min":"1"},
                {"Line":"RD","DestinationCode":null,"DestinationName":"Pocket track","Group":"2","Min":"3"},
                {"Line":"RD","DestinationCode":"B11","DestinationName":"Glenmont","Group":"2","Min":"6"}]}"""
        }
        val arrivals = TransitArrivals(wmata.api, FakeClock())

        val east = assertIs<ArrivalsResult.Arrivals>(arrivals.railArrivals(metroCenter, RailLine.RD, glenmont))

        // The pocket track isn't a station, and its platform is used both ways.
        assertEquals(listOf("Glenmont"), east.list.map { it.destination })
    }

    @Test
    fun aTrainToAnUnknownPlaceFollowsItsTrack() = runTest {
        val wmata = FakeWmata(this).apply {
            railBody = """{"Trains":[
                {"Line":"RD","DestinationCode":null,"DestinationName":"Shady Grove","Group":"2","Min":"1"},
                {"Line":"RD","DestinationCode":null,"DestinationName":"Pocket track","Group":"1","Min":"3"},
                {"Line":"RD","DestinationCode":"B11","DestinationName":"Glenmont","Group":"1","Min":"6"}]}"""
        }

        val east = TransitArrivals(wmata.api, FakeClock()).railArrivals(metroCenter, RailLine.RD, glenmont)

        assertEquals(listOf(3, 6), assertIs<ArrivalsResult.Arrivals>(east).list.map { it.minutes })
    }

    @Test
    fun railSameOriginAndDestination() = runTest {
        val arrivals = TransitArrivals(FakeWmata(this).api, FakeClock())

        assertEquals(
            ArrivalsResult.Unavailable("Pick a different destination"),
            arrivals.railArrivals(metroCenter, RailLine.RD, metroCenter),
        )
    }

    @Test
    fun busFiltersRouteAndDestination() = runTest {
        val arrivals = TransitArrivals(FakeWmata(this).api, FakeClock())

        val both = assertIs<ArrivalsResult.Arrivals>(arrivals.busArrivals(stop, "c51"))
        val one = assertIs<ArrivalsResult.Arrivals>(arrivals.busArrivals(stop, "C51", headsign = "Ivy City"))

        assertEquals(listOf(0, 4, 12), both.list.map { it.minutes })
        assertEquals(ArrivalStatus.ARRIVING, both.list.first().status)
        assertEquals(listOf("East to Ivy City", "East to Ivy City"), one.list.map { it.destination })
    }

    @Test
    fun busesBothWaysToTheSamePlaceCantBeToldApart() = runTest {
        val wmata = FakeWmata(this).apply { busBody = BUS.replace("West to Tenleytown", "East to Ivy City") }

        val result = TransitArrivals(wmata.api, FakeClock()).busArrivals(stop, "C51", headsign = "Ivy City")

        assertEquals(emptyList(), assertIs<ArrivalsResult.Arrivals>(result).list)
    }

    @Test
    fun cacheServesFor20Seconds() = runTest {
        val wmata = FakeWmata(this)
        val clock = FakeClock()
        val arrivals = TransitArrivals(wmata.api, clock)

        arrivals.busArrivals(stop, "C51")
        clock.advance(19.seconds)
        arrivals.busArrivals(stop, "C51")
        assertEquals(1, wmata.predictionUrls.size)

        clock.advance(2.seconds)
        arrivals.busArrivals(stop, "C51")
        assertEquals(2, wmata.predictionUrls.size)
    }

    @Test
    fun noAppCheckTokenMeansNoRequest() = runTest {
        val wmata = FakeWmata(this)
        val arrivals = TransitArrivals(testApi(wmata.client, token = null), FakeClock())

        assertIs<ArrivalsResult.Unavailable>(arrivals.busArrivals(stop, "C51"))
        assertIs<ArrivalsResult.Unavailable>(arrivals.railArrivals(metroCenter, RailLine.RD, glenmont))
        assertTrue(wmata.predictionUrls.isEmpty())
    }

    @Test
    fun aFetchThatFailsWithAnErrorIsUnavailable() = runTest {
        @Suppress("TooGenericExceptionThrown") // What Ktor's web engine throws when a fetch fails.
        val client = HttpClient(MockEngine { throw Error("Fail to fetch") })
        val arrivals = TransitArrivals(testApi(client), FakeClock())

        assertIs<ArrivalsResult.Unavailable>(arrivals.busArrivals(stop, "C51"))
    }

    @Test
    fun concurrentCallsShareOneRequest() = runTest {
        val wmata = FakeWmata(this).apply { delayBy = 1.seconds }
        val arrivals = TransitArrivals(wmata.api, FakeClock())

        List(3) { async { arrivals.busArrivals(stop, "C51") } }.awaitAll()

        assertEquals(1, wmata.predictionUrls.size)
    }

    @Test
    fun staleForUpToTwoMinutesAgedThenUnavailable() = runTest {
        val wmata = FakeWmata(this)
        val clock = FakeClock()
        val arrivals = TransitArrivals(wmata.api, clock)
        arrivals.busArrivals(stop, "C51")
        wmata.fail = true

        clock.advance(90.seconds)
        val stale = assertIs<ArrivalsResult.Arrivals>(arrivals.busArrivals(stop, "C51"))
        assertTrue(stale.stale)
        // One whole minute has passed: the bus that was 0 min away is gone, the others are a minute closer.
        assertEquals(listOf(3, 11), stale.list.map { it.minutes })

        clock.advance(31.seconds)
        assertEquals(ArrivalsResult.Unavailable("Couldn't reach WMATA"), arrivals.busArrivals(stop, "C51"))
    }

    @Test
    fun aCopyTheServerAlreadyHeldIsAgedFromWhenItWasFetched() = runTest {
        val clock = FakeClock()
        val wmata = FakeWmata(this).apply { serverAge = 70.seconds }

        val result = assertIs<ArrivalsResult.Arrivals>(TransitArrivals(wmata.api, clock).busArrivals(stop, "C51"))

        assertEquals(listOf(3, 11), result.list.map { it.minutes })
        assertTrue(result.stale)
    }

    @Test
    fun aNewCopyIsNewWhateverThisDevicesClockSays() = runTest {
        // FakeClock is weeks away from the server's times, and the server's Date drops the milliseconds.
        for (age in listOf(Duration.ZERO, (-0.6).seconds, 3.days)) {
            val clock = FakeClock()
            val wmata = FakeWmata(this).apply { serverAge = age }
            val result = assertIs<ArrivalsResult.Arrivals>(TransitArrivals(wmata.api, clock).busArrivals(stop, "C51"))
            assertEquals(listOf(0, 4, 12), result.list.map { it.minutes }, "$age")
            assertEquals(clock.now, result.fetchedAt)
            assertFalse(result.stale)
        }
    }

    @Test
    fun badBodyIsNotCached() = runTest {
        val wmata = FakeWmata(this).apply { busBody = "<html>" }
        val arrivals = TransitArrivals(wmata.api, FakeClock())

        assertEquals(ArrivalsResult.Unavailable("Bad response from WMATA"), arrivals.busArrivals(stop, "C51"))
        wmata.busBody = BUS
        assertIs<ArrivalsResult.Arrivals>(arrivals.busArrivals(stop, "C51"))
        assertEquals(2, wmata.predictionUrls.size)
    }

    @Test
    fun slowWmataTimesOut() = runTest {
        val wmata = FakeWmata(this).apply { delayBy = 1.minutes }
        val arrivals = TransitArrivals(wmata.api, FakeClock())

        assertEquals(ArrivalsResult.Unavailable("Couldn't reach WMATA"), arrivals.busArrivals(stop, "C51"))
    }

    private companion object {
        const val RAIL = """{"Trains":[
            {"Line":"RD","DestinationCode":"B11","DestinationName":"Glenmont","Min":"3","Group":"1"},
            {"Line":"RD","DestinationCode":"B08","DestinationName":"Silver Spring","Min":"7","Group":"1"},
            {"Line":"RD","DestinationCode":"B11","DestinationName":"Glenmont","Min":"BRD","Group":"1"},
            {"Line":"RD","DestinationCode":"B11","DestinationName":"Glenmont","Min":"---","Group":"1"},
            {"Line":"RD","DestinationCode":"A15","DestinationName":"Shady Grove","Min":"ARR","Group":"2"},
            {"Line":"No","DestinationCode":null,"DestinationName":"No Passenger","Min":"5","Group":"1"},
            {"Line":"BL","DestinationCode":"G05","DestinationName":"Downtown Largo","Min":"1","Group":"1"}]}"""
        const val BUS = """{"Predictions":[
            {"RouteID":"C51","DirectionText":"East to Ivy City","DirectionNum":"0","Minutes":12},
            {"RouteID":"C51","DirectionText":"West to Tenleytown","DirectionNum":"1","Minutes":0},
            {"RouteID":"C51","DirectionText":"East to Ivy City","DirectionNum":"0","Minutes":4},
            {"RouteID":"D20","DirectionText":"North","DirectionNum":"0","Minutes":2},
            {"RouteID":"C51","DirectionText":"East to Ivy City","DirectionNum":"0"}]}"""
    }
}
