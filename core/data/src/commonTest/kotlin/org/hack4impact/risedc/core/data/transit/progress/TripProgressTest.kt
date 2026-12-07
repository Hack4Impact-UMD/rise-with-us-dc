package org.hack4impact.risedc.core.data.transit.progress

import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val WALK = 1.4
private const val BUS = 10.0

/** A point [north] and [east] meters from a fixed spot in DC. */
private fun p(north: Double, east: Double): LatLng {
    val metersPerDegree = 111_195.0
    return LatLng(38.9 + north / metersPerDegree, -77.03 + east / (metersPerDegree * cos(38.9 * PI / 180)))
}

class TripProgressTest {
    // Walk 200 m east to the bus stop, ride 4 stops 400 m apart, walk 200 m north.
    private val start = p(0.0, 0.0)
    private val walkEnd = p(0.0, 200.0)
    private val busStops = (0..4).map { i ->
        val at = p(0.0, 210.0 + 400 * i)
        BusStop("s$i", "Stop $i", at.lat, at.lng)
    }
    private fun stop(i: Int) = busStops[i].position!!
    private val destination = p(200.0, 1810.0)

    private val trip = Trip(
        "test",
        "Test trip",
        listOf(
            TripStep.Walk(Maneuver.DEPART, 2, end = walkEnd),
            TripStep.WaitBus(busStops[0], "practice"),
            TripStep.RideBus(busStops, busStops.last()),
            TripStep.Walk(Maneuver.TURN_LEFT, 2, end = destination),
        ),
        TripSource.SAVED,
    )

    private fun run(state: TripProgressState, events: List<TripEvent>) =
        events.fold(state) { s, e -> TripProgress.next(trip, s, e) }

    private fun runFixes(state: TripProgressState, fixes: List<Fix>) = run(state, fixes.map { TripEvent.Position(it) })

    /** Plays [track] from the start and returns the state after it. */
    private fun play(track: TrackBuilder) = runFixes(TripProgress.start(trip), track.build())

    private fun atStop() = TrackBuilder(start).moveTo(walkEnd, WALK).moveTo(stop(0), WALK).stay(10_000)

    @Test
    fun walkEndMovesToTheNextStep() {
        val state = play(TrackBuilder(start).moveTo(walkEnd, WALK))
        assertEquals(1 to Phase.WAIT, state.stepIndex to state.phase)
    }

    @Test
    fun arrivalsMoveWaitToBoardAndNeverBack() {
        val waiting = play(atStop())
        assertEquals(Phase.WAIT, run(waiting, listOf(TripEvent.Arrivals(2, true))).phase)
        val boarding = run(waiting, listOf(TripEvent.Arrivals(1, true)))
        assertEquals(Phase.BOARD, boarding.phase)
        assertEquals(Phase.BOARD, run(boarding, listOf(TripEvent.Arrivals(1, false))).phase)
    }

    @Test
    fun leavingTheStopAtVehicleSpeedStartsTheRideWithoutArrivals() {
        val state = play(atStop().moveTo(p(0.0, 400.0), BUS))
        assertEquals(Target(2, Phase.RIDE, 0), state.place())
        assertEquals(4, state.stopsToGo(trip))
    }

    @Test
    fun walkingAwayFromTheStopIsStillTheWait() {
        val state = play(atStop().moveTo(p(0.0, 400.0), WALK))
        assertEquals(1 to Phase.WAIT, state.stepIndex to state.phase)
    }

    @Test
    fun walkingPastLaterBusStopsDoesNotJumpOntoTheRide() {
        val state = play(TrackBuilder(p(-30.0, 610.0)).moveTo(stop(1), WALK).stay(10_000))
        assertEquals(Target(0, Phase.WALK, null), state.place())
    }

    @Test
    fun ridingCountsStopsDownToZeroThenExits() {
        val atTwo = play(atStop().moveTo(stop(2), BUS))
        assertEquals(2, atTwo.stopsToGo(trip))
        val atExit = play(atStop().moveTo(stop(4), BUS))
        assertEquals(0, atExit.stopsToGo(trip))
        val off = play(atStop().moveTo(stop(4), BUS).stay(10_000))
        assertEquals(Target(3, Phase.WALK, null), off.place())
    }

    @Test
    fun wholeTripReachesArrivedWithNoTaps() {
        val state = play(atStop().moveTo(stop(4), BUS).stay(10_000).moveTo(destination, WALK))
        assertEquals(Phase.ARRIVED, state.phase)
    }

    @Test
    fun oneWildFixDoesNotAdvance() {
        val waiting = play(atStop())
        val time = waiting.lastFix!!.timeMillis
        val wild = Fix(destination.lat, destination.lng, 5.0, time + 2_000)
        val back = Fix(stop(0).lat, stop(0).lng, 5.0, time + 4_000)
        assertEquals(1 to Phase.WAIT, runFixes(waiting, listOf(wild, back)).let { it.stepIndex to it.phase })
    }

    @Test
    fun lowAccuracyFixesAreIgnored() {
        val fuzzy = (1..5).map { Fix(walkEnd.lat, walkEnd.lng, 100.0, it * 2_000L) }
        val state = runFixes(TripProgress.start(trip), fuzzy)
        assertEquals(Target(0, Phase.WALK, null), state.place())
        assertFalse(state.positionKnown)
    }

    @Test
    fun aThreeStopGapCatchesUpToTheRightCount() {
        val riding = play(atStop().moveTo(p(0.0, 400.0), BUS))
        val gap = TrackBuilder(p(0.0, 400.0), riding.lastFix!!.timeMillis)
            .moveTo(p(0.0, 1610.0), BUS)
            .moveTo(p(0.0, 1700.0), BUS)
            .build()
        val afterGap = gap.filter { it.lng >= p(0.0, 1610.0).lng }
        assertEquals(1, runFixes(riding, afterGap).stopsToGo(trip))
    }

    @Test
    fun stepsNeverGoBackward() {
        val nearEnd = play(atStop().moveTo(p(0.0, 1610.0), BUS))
        val time = nearEnd.lastFix!!.timeMillis
        val behind = TrackBuilder(stop(1), time + 2_000).stay(6_000).build()
        assertEquals(nearEnd.place(), runFixes(nearEnd, behind).place())
    }

    @Test
    fun noFixFor30SecondsHidesTheCountUntilOneArrives() {
        val riding = play(atStop().moveTo(stop(2), BUS))
        val time = riding.lastFix!!.timeMillis
        val stale = run(riding, listOf(TripEvent.Tick(time + 10_000), TripEvent.Tick(time + 31_000)))
        assertFalse(stale.positionKnown)
        assertNull(stale.stopsToGo(trip))
        val back = runFixes(stale, listOf(Fix(stop(2).lat, stop(2).lng, 5.0, time + 32_000)))
        assertTrue(back.positionKnown)
        assertEquals(2, back.stopsToGo(trip))
    }

    @Test
    fun aFixFurtherAlongCatchesUpFromTheStart() {
        val onBus = TrackBuilder(p(0.0, 1050.0)).moveTo(p(0.0, 1250.0), BUS).build()
        assertEquals(Target(2, Phase.RIDE, 2), runFixes(TripProgress.start(trip), onBus).place())
    }

    @Test
    fun missingPositionsNamesEachGap() {
        assertEquals(emptyList(), TripProgress.missingPositions(trip))
        val station = Station("A01", "Metro Center")
        val gaps = Trip(
            "gaps",
            "Gaps",
            listOf(
                TripStep.Walk(Maneuver.DEPART, 1),
                TripStep.WaitRail(station, RailLine.RD, station),
                TripStep.RideRail(listOf(station.copy(lat = 38.9, lng = -77.0), station), station),
                TripStep.WaitBus(busStops[0], "practice"),
            ),
            TripSource.SAVED,
        )
        assertEquals(listOf(0, 1, 2), TripProgress.missingPositions(gaps))
    }

    @Test
    fun afterAGapTheOldCountStaysHiddenUntilFixesConfirmTheNewOne() {
        val riding = play(atStop().moveTo(stop(2), BUS))
        val time = riding.lastFix!!.timeMillis
        val stale = run(riding, listOf(TripEvent.Tick(time + 31_000)))
        // Back at stop 4: one fix isn't enough to say 0, and the old "2" must not come back.
        val oneFix = runFixes(stale, listOf(Fix(stop(4).lat, stop(4).lng, 5.0, time + 32_000)))
        assertNull(oneFix.stopsToGo(trip))
        val twoFixes = runFixes(oneFix, listOf(Fix(stop(4).lat, stop(4).lng, 5.0, time + 34_000)))
        assertEquals(0, twoFixes.stopsToGo(trip))
        // Far from every stop (out of the station already): still no number.
        val away = runFixes(stale, listOf(Fix(destination.lat, destination.lng - 0.01, 5.0, time + 32_000)))
        assertNull(away.stopsToGo(trip))
    }

    @Test
    fun gpsWanderAtTheExitStillCountsAsStandingStill() {
        val atExit = play(atStop().moveTo(stop(4), BUS))
        val time = atExit.lastFix!!.timeMillis
        val wander = (1..6).map { i ->
            val jitter = if (i % 2 == 0) 3.0 else -3.0 // 8.5 m between fixes: 4 m/s if taken at face value
            val at = p(jitter, 1810.0 + jitter)
            Fix(at.lat, at.lng, 10.0, time + i * 2_000L)
        }
        assertEquals(Target(3, Phase.WALK, null), runFixes(atExit, wander).place())
    }

    @Test
    fun walkingAwayFromTheExitGetsOff() {
        val atExit = play(atStop().moveTo(stop(4), BUS))
        val time = atExit.lastFix!!.timeMillis
        val away = TrackBuilder(stop(4), time).moveTo(p(100.0, 1810.0), WALK).build().drop(1)
        assertEquals(3, runFixes(atExit, away).stepIndex)
    }

    @Test
    fun aTripEndingInARideArrivesAtTheLastStop() {
        val rideOnly = trip.copy(steps = trip.steps.dropLast(1))
        val fixes = atStop().moveTo(stop(4), BUS).stay(10_000).build()
        val state = fixes.fold(TripProgress.start(rideOnly)) { s, f ->
            TripProgress.next(rideOnly, s, TripEvent.Position(f))
        }
        assertEquals(Phase.ARRIVED, state.phase)
    }

    @Test
    fun railRidesCountStationsLikeBusStops() {
        val stations = (0..2).map { i -> p(0.0, 400.0 * i).let { Station("A0$i", "Station $i", it.lat, it.lng) } }
        val rail = Trip(
            "rail",
            "Rail",
            listOf(
                TripStep.RideRail(stations, stations.last()),
                TripStep.Walk(Maneuver.DEPART, 1, end = p(300.0, 800.0)),
            ),
            TripSource.SAVED,
        )
        val fixes = TrackBuilder(p(0.0, 0.0)).stay(4_000).moveTo(p(0.0, 400.0), 15.0).stay(2_000).build()
        val state = fixes.fold(TripProgress.start(rail)) { s, f -> TripProgress.next(rail, s, TripEvent.Position(f)) }
        assertEquals(1, state.stopsToGo(rail))
    }

    @Test
    fun aRideWithOnlyItsBoardingStopCantBeFollowed() {
        val oneStop = trip.copy(steps = listOf(TripStep.RideBus(busStops.take(1), busStops[0])))
        assertEquals(listOf(0), TripProgress.missingPositions(oneStop))
    }

    @Test
    fun resumeRejectsSavedPlacesThatDoNotFitTheTrip() {
        assertEquals(Target(2, Phase.RIDE, 3), TripProgress.resume(trip, 2, Phase.RIDE, 3)?.place())
        assertEquals(Target(1, Phase.BOARD, null), TripProgress.resume(trip, 1, Phase.BOARD, null)?.place())
        assertNull(TripProgress.resume(trip, 9, Phase.WALK, null))
        assertNull(TripProgress.resume(trip, 0, Phase.RIDE, null))
        assertNull(TripProgress.resume(trip, 2, Phase.RIDE, 5))
        assertNull(TripProgress.resume(trip, 1, Phase.WAIT, 0))
    }

    @Test
    fun stateTextHasNoCoordinates() {
        val state = play(atStop())
        assertFalse("38.9" in state.toString() || "77.0" in state.toString())
        assertFalse("38.9" in state.lastFix.toString())
    }

    private fun TripProgressState.place() = Target(stepIndex, phase, lastStopPassed)
}
