package org.hack4impact.risedc.core.data.transit.plan

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.model.Vehicle
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.BundledStations
import org.hack4impact.risedc.core.data.transit.TripPlanResult
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.core.data.transit.progress.TrackBuilder
import org.hack4impact.risedc.core.data.transit.progress.TripEvent
import org.hack4impact.risedc.core.data.transit.progress.TripProgress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Instant

class GoogleTripPlannerTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    /** A fake Google and WMATA, answering by path. Records every request. */
    private class Fake(var google: String) {
        var stopsNearBoard = STOPS_NEAR_BOARD
        var stopsNearExit = STOPS_NEAR_EXIT
        var routeDetails = D10_DETAILS
        val routeDetailsById = mutableMapOf<String, String>()
        val requests = mutableListOf<HttpRequestData>()
        var failWith: Throwable? = null
    }

    private fun planner(
        fake: Fake,
        routesKey: String = "routes-key",
        wmataKey: String = "wmata-key",
    ): GoogleTripPlanner {
        val engine = MockEngine { request -> handle(fake, request) }
        // Configured like riseHttpClient (expectSuccess = true), so a status check that relies on the shared
        // client's settings fails here too.
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(RiseJson) }
            expectSuccess = true
        }
        return GoogleTripPlanner(client, routesKey, wmataKey, emptyMap(), { BundledStations.all }, ::orangeOnly) {
            "new-id"
        }
    }

    private fun MockRequestHandleScope.handle(fake: Fake, request: HttpRequestData): HttpResponseData {
        fake.requests += request
        fake.failWith?.let { throw it }
        val path = request.url.encodedPath
        val body = when {
            path.endsWith("computeRoutes") -> fake.google
            path.endsWith("jStops") ->
                if (request.url.parameters["Lat"] == "38.895071") fake.stopsNearBoard else fake.stopsNearExit
            path.endsWith("jRouteDetails") -> fake.routeDetailsById[request.url.parameters["RouteID"]]
                ?: fake.routeDetails
            else -> return respond("not found", HttpStatusCode.NotFound)
        }
        return respond(body, HttpStatusCode.OK, jsonHeaders)
    }

    private val busAndRail = routes(
        "1680s",
        WALK_TO_BUS,
        busRide(),
        WALK_TO_RAIL,
        railRideStep(),
        WALK_TO_PLACE,
    )

    private suspend fun planned(fake: Fake): Trip {
        val result = planner(fake).plan(FREEDOM_PLAZA, EASTERN_MARKET)
        return assertIs<TripPlanResult.Planned>(result, "$result").trip
    }

    @Test
    fun aWalkOnlyTripKeepsEachWalkStep() = runTest {
        val fake = Fake(routes("370s", WALK_ONLY_FIRST, WALK_ONLY_SECOND))
        val trip = planned(fake)

        assertEquals(
            listOf(
                TripStep.Walk(
                    maneuver = Maneuver.DEPART,
                    blocks = 3,
                    street = "Pennsylvania Ave NW",
                    end = LatLng(38.895071, -77.028878),
                    minutes = 6,
                    meters = 420,
                ),
                TripStep.Walk(
                    maneuver = Maneuver.UNKNOWN,
                    blocks = 0,
                    street = null,
                    end = LatLng(38.88497, -77.01590),
                    minutes = 1,
                    meters = 50,
                ),
            ),
            trip.steps,
        )
        assertEquals("new-id", trip.id)
        assertEquals("Eastern Market", trip.name)
        assertEquals(TripSource.AD_HOC, trip.source)
        // A walk needs nothing from WMATA.
        assertEquals(1, fake.requests.size)
    }

    @Test
    fun theRequestAsksGoogleForBusAndSubwayStepsWithTheKey() = runTest {
        val fake = Fake(busAndRail)
        planned(fake)
        val google = fake.requests.first()
        assertEquals("routes-key", google.headers["X-Goog-Api-Key"])
        val mask = google.headers["X-Goog-FieldMask"].orEmpty().split(",")
        assertTrue("routes.legs.steps.transitDetails" in mask, "$mask")
        assertTrue("routes.legs.steps.navigationInstruction" in mask, "$mask")
        val body = (google.body as TextContent).text
        assertTrue(""""travelMode":"TRANSIT"""" in body, body)
        assertTrue(""""allowedTravelModes":["BUS","SUBWAY"]""" in body, body)
        // WMATA gets its key, and never the origin.
        val wmata = fake.requests.drop(1)
        assertTrue(wmata.all { it.headers["api_key"] == "wmata-key" })
        assertTrue(wmata.none { "38.89618" in it.url.toString() || "-77.03081" in it.url.toString() })
    }

    @Test
    fun aBusRideHasEveryStopFromWmata() = runTest {
        val trip = planned(Fake(routes("960s", WALK_TO_BUS, busRide(), WALK_TO_RAIL)))
        val wait = assertIs<TripStep.WaitBus>(trip.steps[1])
        val ride = assertIs<TripStep.RideBus>(trip.steps[2])
        assertEquals("D10", wait.route)
        assertEquals("1000976", wait.stop.id)
        assertEquals("Pennsylvania Av NW+13 St NW", wait.stop.name)
        assertEquals(
            listOf("1000976", "1000944", "1003033", "1000889", "1000833", "1000729"),
            ride.stops.map { it.id },
        )
        assertEquals(ride.stops.last(), ride.exitAt)
        assertEquals(7, ride.minutes)
        assertEquals(1499, ride.meters)
        // 960 s in all, less 720 s of steps.
        assertEquals(4, wait.minutes)
        assertEquals(0, wait.meters)
    }

    @Test
    fun aRailRideHasEveryStationAndTheTerminalAhead() = runTest {
        val trip = planned(Fake(routes("900s", WALK_TO_RAIL, railRideStep(), WALK_TO_PLACE)))
        val wait = assertIs<TripStep.WaitRail>(trip.steps[1])
        val ride = assertIs<TripStep.RideRail>(trip.steps[2])
        assertEquals(RailLine.OR, wait.line)
        assertEquals("D04", wait.station.code)
        assertEquals("D13", wait.toward.code)
        assertEquals(listOf("D04", "D05", "D06"), ride.stops.map { it.code })
        assertEquals("D06", ride.exitAt.code)
        assertTrue(ride.stops.all { it.position != null })
    }

    @Test
    fun aBusAndRailTripConvertsEveryStepWithWaits() = runTest {
        val trip = planned(Fake(busAndRail))
        assertEquals(
            listOf("Walk", "WaitBus", "RideBus", "Walk", "WaitRail", "RideRail", "Walk"),
            trip.steps.map { it::class.simpleName },
        )
        val transferWalk = assertIs<TripStep.Walk>(trip.steps[3])
        assertEquals(Maneuver.TURN_RIGHT, transferWalk.maneuver)
        assertEquals("3rd St SW", transferWalk.street)
        assertEquals(2, transferWalk.blocks)
        // Transfer: the train leaves 7 min after the bus arrives, less the 3 min walk.
        assertEquals(4, trip.steps[4].minutes)
        // First wait: 1680 s in all, less 1200 s of steps and the 240 s transfer wait.
        assertEquals(4, trip.steps[1].minutes)
    }

    @Test
    fun thePlannedTripCanBeFollowedToTheEnd() = runTest {
        val trip = planned(Fake(busAndRail))
        assertEquals(emptyList(), TripProgress.missingPositions(trip))

        var state = TripProgress.start(trip)
        for (event in journeyAlong(trip)) state = TripProgress.next(trip, state, event)
        assertEquals(Phase.ARRIVED, state.phase)
    }

    @Test
    fun aStopCountOffByOneStillPlansWithWmatasStops() = runTest {
        val trip = planned(Fake(routes("960s", WALK_TO_BUS, busRide(stopCount = 6), WALK_TO_RAIL)))
        assertEquals(6, assertIs<TripStep.RideBus>(trip.steps[2]).stops.size)
    }

    @Test
    fun aStopCountFarFromWmatasCantBeFollowed() = runTest {
        // A wrong "stops to go" all ride is worse than asking staff.
        assertEquals(
            TripPlanResult.Unavailable(Reason.CantFollow),
            planner(Fake(routes("960s", WALK_TO_BUS, busRide(stopCount = 9), WALK_TO_RAIL)))
                .plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
    }

    @Test
    fun aVariantThatFitsGooglesCountIsUsed() = runTest {
        // D10 runs 5 stops here, but Google counts 2: the D10v1 pattern (fewer stops) is the bus Google means.
        val fake = Fake(routes("960s", WALK_TO_BUS, busRide(stopCount = 2), WALK_TO_RAIL)).apply {
            stopsNearBoard = STOPS_NEAR_BOARD_WITH_VARIANT
            stopsNearExit = STOPS_NEAR_EXIT_WITH_VARIANT
            routeDetailsById["D10v1"] = D10V1_DETAILS
        }
        val ride = assertIs<TripStep.RideBus>(planned(fake).steps[2])
        assertEquals(listOf("1000976", "1000889", "1000729"), ride.stops.map { it.id })
        assertEquals("D10", assertIs<TripStep.WaitBus>(planned(fake).steps[1]).route)
    }

    @Test
    fun anotherAgencysBusIsFollowedWithGooglesDataAlone() = runTest {
        val dash = busRide(
            line = """"nameShort": "AT8", "agencies": [{"name": "DASH", "uri": "https://www.dashbus.com"}]""",
        )
        val fake = Fake(routes("960s", WALK_TO_BUS, dash, WALK_TO_RAIL))
        val trip = assertIs<TripPlanResult.Planned>(planner(fake).plan(FREEDOM_PLAZA, EASTERN_MARKET)).trip
        val wait = assertIs<TripStep.WaitOther>(trip.steps[1])
        val ride = assertIs<TripStep.RideOther>(trip.steps[2])
        assertEquals("AT8", wait.line)
        assertEquals(Vehicle.BUS, wait.vehicle)
        assertEquals("DASH", wait.agency)
        assertEquals("Minnesota Ave Station", wait.headsign)
        assertEquals("Pennsylvania Av NW & 13 St NW", wait.stop.name)
        assertEquals(Instant.parse("2026-12-07T15:05:00Z").toEpochMilliseconds(), wait.departsAtMillis)
        assertEquals("Independence Av SW & 3 St SW", ride.exitAt.name)
        assertEquals(5, ride.stopCount)
        // Google's line, from the boarding stop to the exit stop, with a point at least every 25 m.
        assertEquals(wait.stop.position, ride.path.first())
        assertEquals(ride.exitAt.position, ride.path.last())
        assertTrue(ride.path.zipWithNext().all { (a, b) -> distanceMetersBetween(a, b) <= 25.5 })
        assertTrue(ride.path.size > 6)
        // WMATA isn't asked about it.
        assertTrue(fake.requests.none { it.url.host == "api.wmata.com" })
        assertEquals(emptyList(), TripProgress.missingPositions(trip))

        var state = TripProgress.start(trip)
        for (event in journeyAlong(trip)) state = TripProgress.next(trip, state, event)
        assertEquals(Phase.ARRIVED, state.phase)

        // Metrobus is still matched stop by stop.
        val metrobus = busRide(
            line = """"nameShort": "D10", "agencies": [{"name": "Metrobus", "uri": "https://www.wmata.com"}]""",
        )
        val wmata = planner(
            Fake(routes("960s", WALK_TO_BUS, metrobus, WALK_TO_RAIL)),
        ).plan(FREEDOM_PLAZA, EASTERN_MARKET)
        assertIs<TripStep.RideBus>(assertIs<TripPlanResult.Planned>(wmata).trip.steps[2])
    }

    @Test
    fun anotherAgencysRideNeedsNoWmataKeyAndNamedStops() = runTest {
        val rideOn = busRide(line = """"nameShort": "70", "agencies": [{"name": "Ride On"}]""")
        assertIs<TripPlanResult.Planned>(
            planner(Fake(routes("960s", WALK_TO_BUS, rideOn, WALK_TO_RAIL)), wmataKey = "")
                .plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
        val noNames = rideOn.replace(""""name": "Pennsylvania Av NW & 13 St NW", """, "")
        assertEquals(
            TripPlanResult.Unavailable(Reason.CantFollow),
            planner(Fake(routes("960s", WALK_TO_BUS, noNames, WALK_TO_RAIL))).plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
    }

    @Test
    fun aRouteFoundOnlyByServingBothEndsNeedsTheExactCount() = runTest {
        val renamed = """"nameShort": "OLD1""""
        assertIs<TripPlanResult.Planned>(
            planner(Fake(routes("960s", WALK_TO_BUS, busRide(line = renamed), WALK_TO_RAIL)))
                .plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
        assertEquals(
            TripPlanResult.Unavailable(Reason.CantFollow),
            planner(Fake(routes("960s", WALK_TO_BUS, busRide(stopCount = 6, line = renamed), WALK_TO_RAIL)))
                .plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
    }

    @Test
    fun aRailRideMustMatchGooglesStationCount() = runTest {
        assertEquals(
            TripPlanResult.Unavailable(Reason.CantFollow),
            planner(Fake(routes("900s", WALK_TO_RAIL, railRideStep(stopCount = 3), WALK_TO_PLACE)))
                .plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
    }

    @Test
    fun aTrainEndingEarlyIsNamedByItsHeadsign() = runTest {
        val trip = planned(Fake(routes("900s", WALK_TO_RAIL, railRideStep(headsign = "Minnesota Ave"), WALK_TO_PLACE)))
        assertEquals("D09", assertIs<TripStep.WaitRail>(trip.steps[1]).toward.code)
    }

    @Test
    fun aSlowNetworkGivesUpAfterTheOverallLimit() = runTest {
        val engine = MockEngine { awaitCancellation() }
        val client = HttpClient(engine) { install(ContentNegotiation) { json(RiseJson) } }
        val stuck = GoogleTripPlanner(
            client,
            "key",
            "key",
            emptyMap(),
            { BundledStations.all },
            ::orangeOnly,
            overallTimeoutMillis = 200,
        ) { "id" }
        assertEquals(TripPlanResult.Unavailable(Reason.NoNetwork), stuck.plan(FREEDOM_PLAZA, EASTERN_MARKET))
    }

    @Test
    fun aRideWmataCantMatchCantBeFollowed() = runTest {
        val noStops = Fake(busAndRail).apply { stopsNearBoard = """{"Stops":[]}""" }
        assertEquals(
            TripPlanResult.Unavailable(Reason.CantFollow),
            planner(noStops).plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )

        val emptyRoute = Fake(busAndRail).apply { routeDetails = """{"RouteID":"D10"}""" }
        assertEquals(
            TripPlanResult.Unavailable(Reason.CantFollow),
            planner(emptyRoute).plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
    }

    @Test
    fun aVehicleMetroDoesntRunIsFollowedWithGooglesDataButAnUnknownMetroLineIsnt() = runTest {
        val streetcar = Fake(routes("900s", WALK_TO_RAIL, railRideStep(vehicle = "TRAM"), WALK_TO_PLACE))
        val trip = assertIs<TripPlanResult.Planned>(planner(streetcar).plan(FREEDOM_PLAZA, EASTERN_MARKET)).trip
        assertEquals(Vehicle.TRAIN, assertIs<TripStep.WaitOther>(trip.steps[1]).vehicle)
        // No line from Google: a straight line between the two stops.
        val path = assertIs<TripStep.RideOther>(trip.steps[2]).path
        assertEquals(listOf(path.first(), path.last()), path.filterIndexed { i, _ -> i == 0 || i == path.lastIndex })

        val unknownLine = Fake(routes("900s", WALK_TO_RAIL, railRideStep(lineName = "Metrorail"), WALK_TO_PLACE))
        assertEquals(
            TripPlanResult.Unavailable(Reason.CantFollow),
            planner(unknownLine).plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
    }

    @Test
    fun aWalkWithNoEndCantBeFollowed() = runTest {
        val noEnd = """{"travelMode":"WALK","distanceMeters":100,"staticDuration":"80s"}"""
        assertEquals(
            TripPlanResult.Unavailable(Reason.CantFollow),
            planner(Fake(routes("80s", noEnd))).plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
    }

    @Test
    fun noKeyMeansNoRequest() = runTest {
        val fake = Fake(busAndRail)
        assertEquals(
            TripPlanResult.Unavailable(Reason.NoKey),
            planner(fake, routesKey = "").plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
        assertEquals(0, fake.requests.size)

        // Rides need WMATA; a walk doesn't.
        assertEquals(
            TripPlanResult.Unavailable(Reason.NoKey),
            planner(Fake(busAndRail), wmataKey = "").plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
        assertIs<TripPlanResult.Planned>(
            planner(Fake(routes("370s", WALK_ONLY_FIRST)), wmataKey = "").plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
    }

    @Test
    fun anEmptyReplyOrAFarPlaceIsNoRoute() = runTest {
        assertEquals(
            TripPlanResult.Unavailable(Reason.NoRoute),
            planner(Fake("{}")).plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )
        val fake = Fake(busAndRail)
        val baltimore = EASTERN_MARKET.copy(lat = 39.2904, lng = -76.6122)
        assertEquals(TripPlanResult.Unavailable(Reason.NoRoute), planner(fake).plan(FREEDOM_PLAZA, baltimore))
        assertEquals(0, fake.requests.size)
    }

    @Test
    fun aNetworkFailureIsNoNetwork() = runTest {
        val fake = Fake(busAndRail).apply { failWith = IOException("no network") }
        assertEquals(TripPlanResult.Unavailable(Reason.NoNetwork), planner(fake).plan(FREEDOM_PLAZA, EASTERN_MARKET))
    }

    @Test
    fun badJsonOrAnErrorStatusIsABadResponse() = runTest {
        for (google in listOf(
            "{not json",
            """{"routes":[{"legs":[{"steps":[{"travelMode":"WALK","staticDuration":"soon"}]}]}]}""",
        )) {
            assertEquals(
                TripPlanResult.Unavailable(Reason.BadResponse),
                planner(Fake(google)).plan(FREEDOM_PLAZA, EASTERN_MARKET),
                google,
            )
        }
        val badWmata = Fake(busAndRail).apply { routeDetails = "<html>Sign in to Wi-Fi</html>" }
        assertEquals(
            TripPlanResult.Unavailable(Reason.BadResponse),
            planner(badWmata).plan(FREEDOM_PLAZA, EASTERN_MARKET),
        )

        val engine = MockEngine { respond("{}", HttpStatusCode.TooManyRequests, jsonHeaders) }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(RiseJson) }
            expectSuccess = true
        }
        val limited =
            GoogleTripPlanner(client, "key", "key", emptyMap(), { BundledStations.all }, ::orangeOnly) { "id" }
        assertEquals(TripPlanResult.Unavailable(Reason.BadResponse), limited.plan(FREEDOM_PLAZA, EASTERN_MARKET))
    }
}

/**
 * A made-up journey along [trip]: walk to each walk's end, wait at each stop until arrivals say the vehicle is
 * here, then ride from stop to stop and stand at the exit. Like the practice trip's track.
 */
private fun journeyAlong(trip: Trip): List<TripEvent> {
    val track = TrackBuilder(FREEDOM_PLAZA)
    val arrivals = mutableListOf<Pair<Long, TripEvent>>()
    trip.steps.forEachIndexed { index, step ->
        when (step) {
            is TripStep.Walk -> track.moveTo(step.end ?: fail("walk without an end"), WALK_MPS)
            is TripStep.WaitBus, is TripStep.WaitRail -> {
                track.stay(WAIT_MILLIS)
                arrivals += track.timeMillis to TripEvent.Arrivals(index, arriving = true)
                track.stay(WAIT_MILLIS)
            }
            // No arrivals: the ride starts when the vehicle pulls away.
            is TripStep.WaitOther -> track.stay(2 * WAIT_MILLIS)
            else -> {
                ridePoints(step).drop(1).forEach { track.moveTo(it, RIDE_MPS) }
                track.stay(WAIT_MILLIS)
            }
        }
    }
    val fixes = track.build().map { it.timeMillis to TripEvent.Position(it) }
    return (fixes + arrivals).sortedBy { it.first }.map { it.second }
}

private fun ridePoints(step: TripStep): List<LatLng> = when (step) {
    is TripStep.RideBus -> step.stops.map { it.position ?: fail() }
    is TripStep.RideRail -> step.stops.map { it.position ?: fail() }
    is TripStep.RideOther -> step.path
    else -> fail("not a ride")
}

private const val WALK_MPS = 1.4
private const val RIDE_MPS = 10.0
private const val WAIT_MILLIS = 10_000L
