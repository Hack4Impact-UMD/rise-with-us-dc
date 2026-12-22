package org.hack4impact.risedc.transit.trip

import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.network.KeyApi
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.Arrival
import org.hack4impact.risedc.core.data.transit.ArrivalStatus
import org.hack4impact.risedc.core.data.transit.ArrivalsResult
import org.hack4impact.risedc.core.data.transit.TransitArrivals
import org.hack4impact.risedc.core.data.transit.TripCheckpoint
import org.hack4impact.risedc.core.data.transit.TripCheckpointStore
import org.hack4impact.risedc.core.data.transit.progress.Phase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private class FakeLocation : LocationProvider {
    val updates = MutableSharedFlow<LocationResult>(extraBufferCapacity = 16)

    override suspend fun currentLocation(): LocationResult =
        LocationResult.Unavailable(LocationResult.Unavailable.Reason.NotSupported)

    override fun locationUpdates() = updates
}

class TripSessionTest {
    private val first = LatLng(38.9, -77.03)
    private val second = LatLng(38.9, -77.02)
    private val trip = Trip(
        "walks",
        "Two walks",
        listOf(TripStep.Walk(Maneuver.DEPART, 1, end = first), TripStep.Walk(Maneuver.TURN_LEFT, 1, end = second)),
        TripSource.SAVED,
    )
    private val location = FakeLocation()
    private val checkpoints = TripCheckpointStore(MapSettings(), RiseJson)

    private fun TestScope.session(arrivals: ArrivalsResult? = null) =
        TripSession(location, checkpoints, { _, _ -> arrivals }, { testScheduler.currentTime }, backgroundScope)

    /** Two agreeing fixes at [at], 2 s apart. */
    private fun TestScope.arriveAt(at: LatLng) = repeat(2) {
        advanceTimeBy(2_000)
        location.updates.tryEmit(LocationResult.Success(at.lat, at.lng, 5.0, 0))
        runCurrent()
    }

    @Test
    fun aRealTripSavesEachStepAndClearsItOnArrival() = runTest {
        val session = session()
        session.start(trip, checkpoint = null)
        runCurrent()
        arriveAt(first)
        assertEquals(TripCheckpoint("walks", 1, Phase.WALK), checkpoints.get())
        arriveAt(second)
        assertEquals(Phase.ARRIVED, session.active.value?.progress?.phase)
        assertNull(checkpoints.get())
    }

    @Test
    fun locationStopsInTheBackgroundAndStartsAgainInTheForeground() = runTest {
        val session = session()
        session.start(trip, checkpoint = null)
        runCurrent()
        assertEquals(1, location.updates.subscriptionCount.value)
        session.setInForeground(false)
        runCurrent()
        assertEquals(0, location.updates.subscriptionCount.value)
        session.setInForeground(true)
        runCurrent()
        assertEquals(1, location.updates.subscriptionCount.value)
        arriveAt(first)
        assertEquals(1, session.active.value?.progress?.stepIndex)
    }

    @Test
    fun aLastingLocationProblemStopsFollowing() = runTest {
        val ending = object : LocationProvider by location {
            override fun locationUpdates() = flowOf(LocationResult.PermissionDenied)
        }
        val session = TripSession(ending, checkpoints, { _, _ -> null }, { testScheduler.currentTime }, backgroundScope)
        session.start(trip, checkpoint = null)
        runCurrent()
        assertEquals(LocationResult.PermissionDenied, session.active.value?.locationProblem)
    }

    @Test
    fun leavingAPracticeRunKeepsARealTripsCheckpoint() = runTest {
        val real = TripCheckpoint("other", 2, Phase.RIDE, 1)
        checkpoints.save(real)
        val session = session()
        session.startPractice(trip, speed = 1)
        session.stop()
        assertEquals(real, checkpoints.get())
    }

    @Test
    fun aCheckpointThatNoLongerFitsTheTripIsIgnored() = runTest {
        val session = session()
        session.start(trip, TripCheckpoint("walks", 1, Phase.RIDE, 3))
        assertEquals(0, session.active.value?.progress?.stepIndex)
    }

    @Test
    fun startThisPartAgainGoesBackToTheStartOfTheLeg() = runTest {
        val session = session()
        session.start(trip, TripCheckpoint("walks", 1, Phase.WALK))
        session.startPartAgain()
        assertEquals(0, session.active.value?.progress?.stepIndex)
        assertEquals(TripCheckpoint("walks", 0, Phase.WALK), checkpoints.get())
    }

    private val stop = BusStop("1001", "Stop A", 38.9, -77.03)
    private val busTrip = Trip(
        "bus",
        "A bus",
        listOf(
            TripStep.WaitBus(stop, "D10"),
            TripStep.RideBus(listOf(stop, BusStop("1002", "Stop B", 38.9, -77.02)), BusStop("1002", "Stop B")),
        ),
        TripSource.SAVED,
    )

    private fun bus(minutes: Int, stale: Boolean = false) = ArrivalsResult.Arrivals(
        listOf(Arrival("D10", "East", minutes, ArrivalStatus.MINUTES)),
        Instant.fromEpochSeconds(0),
        stale,
    )

    @Test
    fun aBusAMinuteAwayTurnsWaitIntoGetOn() = runTest {
        val session = session(bus(minutes = 1))
        session.start(busTrip, checkpoint = null)
        runCurrent()
        assertEquals(Phase.BOARD, session.active.value?.progress?.phase)
        assertEquals(1, session.active.value?.nextArrival?.minutes)
    }

    /** The real arrivals, over a WMATA answer with a bus the wrong way now and the right one in [rightIn] minutes. */
    private fun TestScope.liveSession(rightIn: Int): TripSession {
        val body = """{"Predictions":[
            {"RouteID":"D10","DirectionText":"East to Congress Heights","DirectionNum":"0","Minutes":0},
            {"RouteID":"D10","DirectionText":"West to Foggy Bottom","DirectionNum":"1","Minutes":$rightIn}]}"""
        val engine = MockEngine.create {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { respond(body) }
        }
        val arrivals = TransitArrivals(KeyApi(HttpClient(engine), "https://api.test") { "token" })
        return TripSession(location, checkpoints, arrivals::forStep, { testScheduler.currentTime }, backgroundScope)
    }

    @Test
    fun aTrainThatEndsBeforeTheExitDoesNotTurnWaitIntoGetOn() = runTest {
        val body = """{"Trains":[
            {"Line":"RD","DestinationCode":"B08","DestinationName":"Silver Spring","Min":"BRD"},
            {"Line":"RD","DestinationCode":"B09","DestinationName":"Forest Glen","Min":"6"}]}"""
        val engine = MockEngine.create {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { respond(body) }
        }
        val arrivals = TransitArrivals(KeyApi(HttpClient(engine), "https://api.test") { "token" })
        val session =
            TripSession(location, checkpoints, arrivals::forStep, { testScheduler.currentTime }, backgroundScope)
        val forestGlen = Station("B09", "Forest Glen", 39.015413, -77.042953)
        // The planned train goes on to Glenmont, but any that reaches Forest Glen will do.
        val wait = TripStep.WaitRail(metroCenter, RailLine.RD, toward = Station("B11", "Glenmont"))
        val ride = TripStep.RideRail(listOf(metroCenter, forestGlen), forestGlen)

        session.start(busTrip.copy(steps = listOf(wait, ride)), checkpoint = null)
        advanceTimeBy(1_000)

        assertEquals(Phase.WAIT, session.active.value?.progress?.phase)
        assertEquals("Forest Glen", session.active.value?.nextArrival?.destination)
    }

    private val metroCenter = Station("A01", "Metro Center", 38.898303, -77.028099)
    private val unionStation = Station("B03", "Union Station", 38.897723, -77.006745)
    private val railTrip = busTrip.copy(
        steps = listOf(
            TripStep.WaitRail(metroCenter, RailLine.RD, toward = Station("B11", "Glenmont")),
            TripStep.RideRail(listOf(metroCenter, unionStation), unionStation),
        ),
    )

    private fun ActiveTrip.view() = stepView(trip, progress, nextArrival)

    @Test
    fun theArrivingTrainIsNamedFromWaitThroughGetOn() = runTest {
        val soon = Arrival("RD", "Silver Spring", 2, ArrivalStatus.MINUTES)
        var next = soon
        val session = TripSession(location, checkpoints, { _, _ ->
            ArrivalsResult.Arrivals(listOf(next), Instant.fromEpochSeconds(0), stale = false)
        }, { testScheduler.currentTime }, backgroundScope)
        val seen = mutableListOf<Pair<String, String>>()
        // Every state the screen could draw, so a name that flickers as the phase changes is caught.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.active.collect { active -> active?.view()?.let { seen += it.heading to it.line } }
        }
        session.start(railTrip, checkpoint = null)
        runCurrent()
        next = soon.copy(minutes = 0, status = ArrivalStatus.BOARDING)
        advanceTimeBy(31_000)
        runCurrent()
        assertEquals(
            listOf(
                "Wait for Train" to "Look for the Red Line train to Glenmont",
                "Wait for Train" to "Look for the Red Line train to Silver Spring",
                "Get On Train" to "Look for the Red Line train to Silver Spring",
            ),
            seen.distinct(),
        )
    }

    @Test
    fun getOnKeepsTheTrainsNameUntilAnotherIsArriving() = runTest {
        val boarding = Arrival("RD", "Silver Spring", 0, ArrivalStatus.BOARDING)
        var next: Arrival? = boarding
        val session = TripSession(location, checkpoints, { _, _ ->
            next?.let { ArrivalsResult.Arrivals(listOf(it), Instant.fromEpochSeconds(0), stale = false) }
        }, { testScheduler.currentTime }, backgroundScope)
        fun shown() = session.active.value!!.view().let { Triple(it.heading, it.line, it.caption) }
        fun refresh(to: Arrival?) {
            next = to
            advanceTimeBy(31_000)
            runCurrent()
        }
        val silverSpring = "Look for the Red Line train to Silver Spring"
        session.start(railTrip, checkpoint = null)
        runCurrent()
        assertEquals(Triple("Get On Train", silverSpring, "Boarding now"), shown())

        // A later train, no answer, and the app leaving the screen and coming back.
        refresh(Arrival("RD", "Glenmont", 8, ArrivalStatus.MINUTES))
        assertEquals(Triple("Get On Train", silverSpring, null), shown())
        refresh(null)
        assertEquals(Triple("Get On Train", silverSpring, null), shown())
        session.setInForeground(false)
        runCurrent()
        session.setInForeground(true)
        runCurrent()
        assertEquals(Triple("Get On Train", silverSpring, null), shown())

        refresh(Arrival("RD", "Glenmont", 0, ArrivalStatus.ARRIVING))
        val glenmont = "Look for the Red Line train to Glenmont"
        assertEquals(Triple("Get On Train", glenmont, "Arriving now"), shown())
    }

    @Test
    fun aPracticeRunNamesThePlannedTrain() = runTest {
        val session = session()
        val seen = mutableSetOf<Pair<String, String>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.active.collect { active ->
                active?.takeIf { it.nextArrival != null && it.progress.phase in listOf(Phase.WAIT, Phase.BOARD) }
                    ?.view()?.let { seen += it.heading to it.line }
            }
        }
        // The practice track starts from a walk.
        val walk = TripStep.Walk(Maneuver.DEPART, 1, end = metroCenter.position)
        session.startPractice(railTrip.copy(steps = listOf(walk) + railTrip.steps), speed = 1)
        advanceTimeBy(300_000)
        val line = "Look for the Red Line train to Glenmont"
        assertEquals(setOf("Wait for Train" to line, "Get On Train" to line), seen)
    }

    private fun busTripTo(headsign: String?) =
        busTrip.copy(steps = listOf(TripStep.WaitBus(stop, "D10", headsign), busTrip.steps.last()))

    @Test
    fun aBusGoingTheOtherWayDoesNotTurnWaitIntoGetOn() = runTest {
        val session = liveSession(rightIn = 8)
        session.start(busTripTo("Foggy Bottom"), checkpoint = null)
        advanceTimeBy(1_000)
        assertEquals(Phase.WAIT, session.active.value?.progress?.phase)
        // The time shown is the right bus's.
        assertEquals("West to Foggy Bottom", session.active.value?.nextArrival?.destination)
        assertEquals(8, session.active.value?.nextArrival?.minutes)
        session.stop()

        val here = liveSession(rightIn = 1)
        here.start(busTripTo("Foggy Bottom"), checkpoint = null)
        advanceTimeBy(1_000)
        assertEquals(Phase.BOARD, here.active.value?.progress?.phase)
    }

    @Test
    fun withNoKnownDirectionNoBusIsAnnouncedButTheRideStillStarts() = runTest {
        // An older saved trip, and a headsign WMATA words in a way the app can't match.
        for (headsign in listOf(null, "Somewhere Else")) {
            val session = liveSession(rightIn = 1)
            session.start(busTripTo(headsign), checkpoint = null)
            advanceTimeBy(1_000)
            assertEquals(Phase.WAIT, session.active.value?.progress?.phase)
            assertNull(session.active.value?.nextArrival)
            // The bus pulls away with the person on it: about 17 m/s east.
            for (step in 0..6) {
                location.updates.tryEmit(LocationResult.Success(38.9, -77.03 + step * 0.0004, 5.0, 0))
                advanceTimeBy(2_000)
            }
            assertEquals(Phase.RIDE, session.active.value?.progress?.phase, "$headsign")
            session.stop()
        }
    }

    @Test
    fun arrivalsAreNotAskedForInTheBackground() = runTest {
        var calls = 0
        val session = TripSession(location, checkpoints, { _, _ ->
            calls++
            bus(minutes = 5)
        }, { 0L }, backgroundScope)
        session.setInForeground(false)
        session.start(busTrip, checkpoint = null)
        runCurrent()
        assertEquals(0, calls)
        session.setInForeground(true)
        runCurrent()
        assertEquals(1, calls)
        assertTrue(session.active.value?.nextArrival != null)
        assertFalse(session.active.value?.progress?.phase == Phase.BOARD)
    }

    @Test
    fun aLaterOrStaleArrivalShowsItsTimeButKeepsWaiting() = runTest {
        listOf(bus(minutes = 5), bus(minutes = 0, stale = true)).forEach { arrivals ->
            val session = session(arrivals)
            session.start(busTrip, checkpoint = null)
            runCurrent()
            assertEquals(Phase.WAIT, session.active.value?.progress?.phase)
            assertEquals(arrivals.list.first(), session.active.value?.nextArrival)
            session.stop()
        }
    }

    @Test
    fun aPlannedTripIsForgottenWhenItEndsButASavedOneIsnt() = runTest {
        val forgotten = mutableListOf<String>()
        fun TestScope.forgetting() = TripSession(
            location,
            checkpoints,
            { _, _ -> null },
            { testScheduler.currentTime },
            backgroundScope,
            forget = { forgotten += it.id },
        )
        val planned = trip.copy(id = "planned", source = TripSource.AD_HOC)

        // Arrived.
        forgetting().run {
            start(planned, checkpoint = null)
            runCurrent()
            arriveAt(first)
            arriveAt(second)
            runCurrent()
        }
        assertEquals(listOf("planned"), forgotten)

        // Left part way, and a staff trip left part way.
        forgetting().run {
            start(planned, checkpoint = null)
            stop()
            start(trip, checkpoint = null)
            stop()
            runCurrent()
        }
        assertEquals(listOf("planned", "planned"), forgotten)
    }

    @Test
    fun leaveTripStaysOpenAsTheStepChanges() = runTest {
        val session = session()
        session.start(trip, checkpoint = null)
        runCurrent()
        session.askToLeave(true)
        arriveAt(first)
        assertEquals(1, session.active.value?.progress?.stepIndex)
        assertTrue(session.active.value?.confirmingLeave == true)
        session.askToLeave(false)
        assertFalse(session.active.value?.confirmingLeave == true)
    }

    @Test
    fun anotherAgencysWaitAsksNoOneForArrivals() = runTest {
        var asked = 0
        val stop = org.hack4impact.risedc.core.data.model.TransitStop("Stop", first)
        val trip = Trip(
            "other",
            "Other",
            listOf(
                TripStep.WaitOther(stop, "70", org.hack4impact.risedc.core.data.model.Vehicle.BUS),
                TripStep.RideOther(
                    stop,
                    org.hack4impact.risedc.core.data.model.TransitStop("End", second),
                    listOf(first, second),
                    org.hack4impact.risedc.core.data.model.Vehicle.BUS,
                ),
            ),
            TripSource.AD_HOC,
        )
        val session = TripSession(location, checkpoints, { _, _ ->
            asked++
            null
        }, { testScheduler.currentTime }, backgroundScope)
        session.start(trip, checkpoint = null)
        advanceTimeBy(90_000)
        assertEquals(0, asked)
    }
}
