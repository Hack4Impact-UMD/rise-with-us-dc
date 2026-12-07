package org.hack4impact.risedc.core.data.transit.progress

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.TransitStop
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A ride WMATA doesn't run, followed along Google's line. Made-up streets: east 1.2 km, a turn, and back west on a
 * road 30 m north, where the exit stop is 300 m from the start: on the way out the bus passes 30 m from it.
 */
class OtherRideProgressTest {
    private val origin = LatLng(38.9, -77.0)
    private fun at(eastMeters: Double, northMeters: Double) =
        LatLng(origin.lat + northMeters * NORTH, origin.lng + eastMeters * EAST)

    private val out = (0..60).map { at(it * 20.0, 0.0) }
    private val back = (0..45).map { at(1200.0 - it * 20.0, 30.0) }
    private val path = out + back.drop(1).let { listOf(at(1200.0, 30.0)) + it.drop(1) }
    private val exit = path.last()
    private val board = TransitStop("Start", path.first())
    private val trip = Trip(
        "loop",
        "Loop",
        listOf(
            TripStep.Walk(Maneuver.DEPART, 0, end = path.first()),
            TripStep.WaitOther(board, "1", Vehicle.BUS),
            TripStep.RideOther(board, TransitStop("Exit", exit), path, Vehicle.BUS),
            TripStep.Walk(Maneuver.DEPART, 1, end = at(300.0, 130.0)),
        ),
        TripSource.AD_HOC,
    )

    private var time = 0L
    private var state = TripProgress.start(trip)

    private fun fix(point: LatLng, everyMillis: Long = 2_000) {
        time += everyMillis
        state = TripProgress.next(trip, state, TripEvent.Position(Fix(point.lat, point.lng, 5.0, time)))
    }

    @Test
    fun passingNearTheExitOnTheWayOutDoesntEndTheRide() {
        repeat(3) { fix(path.first()) }
        assertEquals(1, state.stepIndex)
        // Out at 10 m/s, passing 30 m from the exit stop at 300 m, then stopping at a light there.
        for (point in out.drop(1)) {
            fix(point)
            if (point == out[15]) repeat(3) { fix(point) }
            // The ride starts once the bus is 75 m from the stop and moving.
            if (out.indexOf(point) < 5) continue
            assertEquals(2, state.stepIndex, "still riding at $point")
            assertTrue((state.metersToGo(trip) ?: 1e9) > 400, "not near the exit yet at $point")
        }
        // Back to the exit stop: "Get off now", then walking away moves on.
        for (point in path.drop(out.size)) fix(point)
        assertEquals(path.lastIndex, state.lastStopPassed)
        fix(at(300.0, 60.0), everyMillis = 20_000)
        fix(at(300.0, 75.0), everyMillis = 10_000)
        assertEquals(3, state.stepIndex)
    }

    private companion object {
        // Degrees per meter at 38.9 N.
        const val NORTH = 1 / 111_320.0
        const val EAST = 1 / 86_650.0
    }
}
