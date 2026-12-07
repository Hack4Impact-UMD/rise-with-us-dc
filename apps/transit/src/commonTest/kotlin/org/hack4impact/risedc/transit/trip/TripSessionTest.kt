package org.hack4impact.risedc.transit.trip

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.Arrival
import org.hack4impact.risedc.core.data.transit.ArrivalStatus
import org.hack4impact.risedc.core.data.transit.ArrivalsResult
import org.hack4impact.risedc.core.data.transit.PhotoCredit
import org.hack4impact.risedc.core.data.transit.PlacePhoto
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
        TripSession(location, checkpoints, { arrivals }, { testScheduler.currentTime }, backgroundScope)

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
        val session = TripSession(ending, checkpoints, { null }, { testScheduler.currentTime }, backgroundScope)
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

    @Test
    fun arrivalsAreNotAskedForInTheBackground() = runTest {
        var calls = 0
        val session = TripSession(location, checkpoints, {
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
            { null },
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
    fun aGooglePlacesPhotoIsFetchedOncePerTripUnlessItHasItsOwn() = runTest {
        val asked = mutableListOf<String>()
        val session = TripSession(
            location,
            checkpoints,
            { null },
            { testScheduler.currentTime },
            backgroundScope,
            googlePhoto = { id ->
                asked += id
                PlacePhoto(byteArrayOf(1), listOf(PhotoCredit("A Photographer", null)))
            },
        )
        session.start(trip.copy(googlePlaceId = "gid"), checkpoint = null)
        runCurrent()
        assertEquals("A Photographer", session.active.value?.destinationPhoto?.credits?.single()?.name)
        // Starting the same trip again (Try again) keeps it: one fetch per trip.
        session.start(trip.copy(googlePlaceId = "gid"), checkpoint = null)
        runCurrent()
        assertEquals(listOf("gid"), asked)
        session.start(
            trip.copy(googlePlaceId = "gid", coverPhoto = PhotoRef("place-photos/own.jpg")),
            checkpoint = null,
        )
        runCurrent()
        assertNull(session.active.value?.destinationPhoto)
        assertEquals(listOf("gid"), asked)
    }
}
