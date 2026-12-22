package org.hack4impact.risedc.core.data.transit.plan

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.model.Vehicle
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.BundledStations
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult
import org.hack4impact.risedc.core.data.transit.TripPlanResult
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.core.data.transit.progress.TrackBuilder
import org.hack4impact.risedc.core.data.transit.progress.TripEvent
import org.hack4impact.risedc.core.data.transit.progress.TripProgress
import org.hack4impact.risedc.core.data.transit.sendsUserAgent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class TransitousTripPlannerTest {
    private val requests = mutableListOf<HttpRequestData>()
    private var clockNow = Instant.parse(PLANNED_AT)
    private val clock = object : Clock {
        override fun now() = clockNow
    }

    private fun planner(
        status: HttpStatusCode = HttpStatusCode.OK,
        timeoutMillis: Long = 30_000,
        reply: (HttpRequestData) -> String = { ORANGE_LINE_TRIP },
    ): TransitousTripPlanner {
        val engine = MockEngine { request ->
            requests += request
            respond(reply(request), status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(RiseJson) }
            expectSuccess = true
        }
        var n = 0
        return TransitousTripPlanner(client, "RiseDC-Test/1", {
            BundledStations.all
        }, { "trip-${++n}" }, clock, timeoutMillis)
    }

    private suspend fun TransitousTripPlanner.planned(from: LatLng = FREEDOM_PLAZA) =
        plan(from, EASTERN_MARKET).let { assertIs<TripPlanResult.Planned>(it, "$it").trip }

    @Test
    fun theRequestSendsOnlyTheTwoEndsTheTimeAndWhoIsAsking() = runTest {
        planner().planned()
        val sent = requests.single()
        assertEquals("https://api.transitous.org/api/v6/plan", sent.url.toString().substringBefore('?'))
        assertEquals("38.89618,-77.03081", sent.url.parameters["fromPlace"])
        assertEquals("38.8865549,-76.9965077", sent.url.parameters["toPlace"])
        assertEquals(PLANNED_AT, sent.url.parameters["time"])
        // Not from a browser: there the page names the app (see sendsUserAgent).
        assertEquals(if (sendsUserAgent) "RiseDC-Test/1" else null, sent.headers[HttpHeaders.UserAgent])
    }

    @Test
    fun anOrangeLineTripHasWmatasStationsLineAndTheTrainsEnd() = runTest {
        val trip = planner().planned()
        val waitAt = trip.steps.indexOfFirst { it is TripStep.WaitRail }
        val wait = assertIs<TripStep.WaitRail>(trip.steps[waitAt])
        val ride = assertIs<TripStep.RideRail>(trip.steps[waitAt + 1])
        assertEquals(RailLine.OR, wait.line)
        assertEquals("C01", wait.station.code) // Metro Center's Orange line platform
        assertEquals("D13", wait.toward.code) // New Carrollton, where the train ends
        assertEquals(listOf("C01", "D01", "D02", "D03", "D04", "D05", "D06"), ride.stops.map { it.code })
        assertTrue(trip.steps.take(waitAt).all { it is TripStep.Walk })
        // The walk ends at the station; the last walk ends at the place.
        val toStation = (trip.steps[waitAt - 1] as TripStep.Walk).end!!
        assertTrue(distanceMetersBetween(toStation, wait.station.position!!) < 50)
        val toPlace = (trip.steps.last() as TripStep.Walk).end!!
        assertTrue(distanceMetersBetween(toPlace, LatLng(EASTERN_MARKET.lat, EASTERN_MARKET.lng)) < 50)
    }

    @Test
    fun aWmataBusHasEveryStopWithWmatasStopNumbers() = runTest {
        val trip = assertIs<TripPlanResult.Planned>(planner { RED_YELLOW_BUS_TRIP }.plan(UNION_STATION, STAMP)).trip
        val wait = trip.steps.filterIsInstance<TripStep.WaitBus>().single()
        val ride = trip.steps.filterIsInstance<TripStep.RideBus>().single()
        assertEquals("P10", wait.route)
        assertEquals("North to College Park", wait.headsign)
        assertEquals("3003209", wait.stop.id) // Hyattsville Crossing Bay D, as WMATA's arrivals know it
        assertEquals(13, ride.stops.size)
        assertEquals(ride.stops.last(), ride.exitAt)
        assertEquals(listOf(RailLine.RD, RailLine.YL), trip.steps.filterIsInstance<TripStep.WaitRail>().map { it.line })
    }

    @Test
    fun anotherAgencysBusIsFollowedStopByStopWithItsTimetableTime() = runTest {
        val rideOn = RED_YELLOW_BUS_TRIP.replace("\"agencyName\": \"WMATA\"", "\"agencyName\": \"Ride On\"")
            .replace("us-dc-WMATA-bus_", "us-md-rideon_")
        val trip = assertIs<TripPlanResult.Planned>(planner { rideOn }.plan(UNION_STATION, STAMP)).trip
        val wait = trip.steps.filterIsInstance<TripStep.WaitOther>().single()
        assertEquals(Vehicle.BUS, wait.vehicle)
        assertEquals("P10", wait.line)
        assertEquals("Ride On", wait.agency)
        assertTrue(wait.departsAtMillis != null)
        assertEquals(13, trip.steps.filterIsInstance<TripStep.RideBus>().single().stops.size)
    }

    @Test
    fun walksAreSplitAtTheirTurnsAndEachHasAnEnd() = runTest {
        val trip = assertIs<TripPlanResult.Planned>(planner { RED_YELLOW_BUS_TRIP }.plan(UNION_STATION, STAMP)).trip
        val lastWalk = trip.steps.takeLastWhile { it is TripStep.Walk }.map { it as TripStep.Walk }
        // 841 m from Baltimore Av to Stamp, with turns: more than one step, each with an end, and about 841 m in all.
        assertTrue(lastWalk.size > 1, "${lastWalk.size}")
        assertTrue(lastWalk.all { it.end != null })
        assertTrue(lastWalk.sumOf { it.meters ?: 0 } in 700..1000, "${lastWalk.sumOf { it.meters ?: 0 }}")
    }

    @Test
    fun thePlannedTripsCanBeFollowedToTheEnd() = runTest {
        for (trip in listOf(
            planner().planned(),
            assertIs<TripPlanResult.Planned>(
                planner {
                    RED_YELLOW_BUS_TRIP
                }.plan(UNION_STATION, STAMP),
            ).trip,
        )) {
            assertEquals(emptyList(), TripProgress.missingPositions(trip))
            var state = TripProgress.start(trip)
            for (event in journeyAlong(trip)) state = TripProgress.next(trip, state, event)
            assertEquals(Phase.ARRIVED, state.phase, trip.name)
        }
    }

    @Test
    fun homesSummaryIsTheSamePlanAndStartReusesIt() = runTest {
        val planner = planner()
        val summary = assertIs<RouteSummaryResult.Ready>(planner.summary(FREEDOM_PLAZA, EASTERN_MARKET))
        assertTrue(summary.minutes in 15..30, "${summary.minutes}")
        clockNow += 3.minutes
        planner.planned()
        assertEquals(1, requests.size)

        // Moved over 200 m, or over 5 minutes later: planned again.
        planner.planned(from = LatLng(38.8995, -77.0308))
        assertEquals(2, requests.size)
        clockNow += 6.minutes
        planner.planned(from = LatLng(38.8995, -77.0308))
        assertEquals(3, requests.size)
    }

    @Test
    fun failuresHaveTheirReasons() = runTest {
        assertEquals(
            TripPlanResult.Unavailable(Reason.BadResponse),
            planner(HttpStatusCode.InternalServerError).plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
        assertEquals(
            TripPlanResult.Unavailable(Reason.BadResponse),
            planner {
                "{not json"
            }.plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
        assertEquals(
            TripPlanResult.Unavailable(Reason.NoNetwork),
            planner {
                throw IOException("offline")
            }.plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
        assertEquals(TripPlanResult.Unavailable(Reason.NoRoute), planner { "{}" }.plan(FREEDOM_PLAZA, EASTERN_MARKET))
        // An on-demand ride can't be followed.
        val odm = ORANGE_LINE_TRIP.replace("\"mode\": \"SUBWAY\"", "\"mode\": \"ODM\"")
        assertEquals(TripPlanResult.Unavailable(Reason.CantFollow), planner { odm }.plan(FREEDOM_PLAZA, EASTERN_MARKET))
        // A station that isn't WMATA's.
        val unknown = ORANGE_LINE_TRIP.replace("PF_D06_C", "PF_Z99_C")
        assertEquals(
            TripPlanResult.Unavailable(Reason.CantFollow),
            planner {
                unknown
            }.plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
    }

    @Test
    fun outsideTheAreaIsNoRouteWithoutARequestAndASlowServiceGivesUp() = runTest {
        val baltimore = EASTERN_MARKET.copy(lat = 39.2904, lng = -76.6122)
        assertEquals(TripPlanResult.Unavailable(Reason.NoRoute), planner().plan(FREEDOM_PLAZA, baltimore))
        assertEquals(RouteSummaryResult.OutsideServiceArea, planner().summary(FREEDOM_PLAZA, baltimore))
        assertEquals(0, requests.size)
        val engine = MockEngine { awaitCancellation() }
        val stuck =
            TransitousTripPlanner(
                HttpClient(engine) {
                    install(ContentNegotiation) { json(RiseJson) }
                },
                "ua",
                { BundledStations.all },
                { "id" },
                clock,
                200,
            )
        assertEquals(TripPlanResult.Unavailable(Reason.NoNetwork), stuck.plan(FREEDOM_PLAZA, EASTERN_MARKET))
    }

    @Test
    fun aWalksStreetComesFromTheStepItRunsAlong() = runTest {
        val trip = assertIs<TripPlanResult.Planned>(planner { RED_YELLOW_BUS_TRIP }.plan(UNION_STATION, STAMP)).trip
        val lastWalk = trip.steps.takeLastWhile { it is TripStep.Walk }.map { it as TripStep.Walk }
        // The live answer names Baltimore Avenue for the walk's first stretch, off the bus.
        assertEquals("Baltimore Avenue", lastWalk.first().street)
    }

    @Test
    fun aWalkOnlyAnswerIsAWalkOnlyTrip() = runTest {
        // Transitous's "direct" answer: the first walk, all the way to the place.
        val plan = RiseJson.decodeFromString(MotisPlan.serializer(), ORANGE_LINE_TRIP).itineraries.single()
        val direct = plan.copy(legs = listOf(plan.legs.first().copy(to = plan.legs.last().to)))
        val walk = RiseJson.encodeToString(MotisPlan.serializer(), MotisPlan(direct = listOf(direct)))
        val trip = planner { walk }.planned()
        assertTrue(trip.steps.all { it is TripStep.Walk })
    }

    @Test
    fun aStreetcarIsFollowedAlongItsLine() = runTest {
        val tram = ORANGE_LINE_TRIP.replace("\"mode\": \"SUBWAY\"", "\"mode\": \"TRAM\"")
            .replace("\"agencyName\": \"WMATA\"", "\"agencyName\": \"DC Streetcar\"")
            .replace("us-dc-WMATA-rail_PF_", "us-dc-streetcar_")
        val trip = planner { tram }.planned()
        assertEquals(Vehicle.TRAIN, trip.steps.filterIsInstance<TripStep.WaitOther>().single().vehicle)
        val ride = trip.steps.filterIsInstance<TripStep.RideOther>().single()
        assertTrue(ride.path.zipWithNext().all { (a, b) -> distanceMetersBetween(a, b) <= 25.5 })
        assertEquals(emptyList(), TripProgress.missingPositions(trip))
    }

    @Test
    fun aReusedPlanGetsANewTripIdAndSeveralPlacesAreKept() = runTest {
        val planner = planner()
        val first = planner.planned()
        val again = planner.planned()
        assertEquals(1, requests.size)
        assertTrue(first.id != again.id, "a reused trip has a new id")
        val other = EASTERN_MARKET.copy(id = "other", name = "Other")
        planner.plan(FREEDOM_PLAZA, other)
        planner.planned()
        // Back to the first place: still reused.
        assertEquals(2, requests.size)
        // A place that moved is planned again.
        planner.plan(FREEDOM_PLAZA, EASTERN_MARKET.copy(lat = EASTERN_MARKET.lat + 0.01))
        assertEquals(3, requests.size)
    }

    @Test
    fun homesTimeIsTheItinerarysArrival() = runTest {
        val summary = assertIs<RouteSummaryResult.Ready>(planner { RED_YELLOW_BUS_TRIP }.summary(UNION_STATION, STAMP))
        // Planned at 14:00 for 14:54, not each step's minutes rounded up and added.
        assertEquals(54, summary.minutes)
    }
}

/** A made-up journey along [trip]: walk to each end, wait, ride stop to stop (or along the line), stand at the exit. */
private fun journeyAlong(trip: Trip): List<TripEvent> {
    val start = when (val first = trip.steps.first()) {
        is TripStep.Walk -> first.end!!.let { LatLng(it.lat + 0.0003, it.lng) }
        else -> fail("starts with a walk")
    }
    val track = TrackBuilder(start)
    val arrivals = mutableListOf<Pair<Long, TripEvent>>()
    trip.steps.forEachIndexed { index, step ->
        when (step) {
            is TripStep.Walk -> track.moveTo(step.end!!, 1.4)
            is TripStep.WaitBus, is TripStep.WaitRail -> {
                track.stay(WAIT)
                arrivals += track.timeMillis to TripEvent.Arrivals(index, arriving = true)
                track.stay(WAIT)
            }
            is TripStep.WaitOther -> track.stay(2 * WAIT)
            else -> {
                ridePoints(step).drop(1).forEach { track.moveTo(it, 10.0) }
                track.stay(WAIT)
            }
        }
    }
    val fixes = track.build().map { it.timeMillis to TripEvent.Position(it) }
    return (fixes + arrivals).sortedBy { it.first }.map { it.second }
}

private fun ridePoints(step: TripStep): List<LatLng> = when (step) {
    is TripStep.RideBus -> step.stops.map { it.position!! }
    is TripStep.RideRail -> step.stops.map { it.position!! }
    is TripStep.RideOther -> step.path
    else -> fail("not a ride")
}

private const val WAIT = 10_000L
