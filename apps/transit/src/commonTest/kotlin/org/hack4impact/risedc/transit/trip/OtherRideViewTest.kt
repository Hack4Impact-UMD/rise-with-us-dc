package org.hack4impact.risedc.transit.trip

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.TransitStop
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.model.Vehicle
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.core.data.transit.progress.TripProgressState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A bus WMATA doesn't run: its stops and line from the timetable. Public places on the UMD campus. */
class OtherRideViewTest {
    private val board = TransitStop("Stamp Student Union", LatLng(38.98806, -76.94477))
    private val exit = TransitStop("College Park Metro", LatLng(38.97848, -76.92838))

    // About 1.8 km in three legs.
    private val path = listOf(board.position, LatLng(38.98522, -76.93630), LatLng(38.98100, -76.93100), exit.position)
    private val trip = Trip(
        "t",
        "College Park",
        listOf(
            TripStep.Walk(Maneuver.DEPART, 1, end = board.position),
            TripStep.WaitOther(board, "104", Vehicle.BUS, headsign = "College Park Metro", agency = "Shuttle-UM"),
            TripStep.RideOther(board, exit, path, Vehicle.BUS, stopCount = 4),
        ),
        TripSource.AD_HOC,
    )

    private fun riding(passed: Int) = stepView(trip, TripProgressState(2, Phase.RIDE, passed, positionKnown = true))

    @Test
    fun theWaitNamesTheLineAndNeverSaysGetOnByItself() {
        val view = stepView(trip, TripProgressState(1, Phase.WAIT, positionKnown = true))
        assertEquals("Wait for Bus", view.heading)
        assertEquals("Look for Bus 104 to College Park Metro", view.line)
        assertEquals(LineTag.BusRoute("104"), view.tag)
        // No timetable time, so no caption; never a live "Comes in".
        assertNull(view.caption)
        assertEquals("Walk to Bus Stop", stepView(trip, TripProgressState(0, Phase.WALK, positionKnown = true)).heading)
    }

    @Test
    fun theRideGoesByDistanceNotStops() {
        val start = riding(0)
        assertEquals("Stay on the bus", start.heading)
        assertEquals("Get off at College Park Metro", start.line)
        assertNull(start.caption)

        val near = riding(2)
        assertEquals("Get ready", near.heading)
        assertEquals(StepTone.GET_READY, near.tone)

        val there = riding(3)
        assertEquals("Get off now", there.heading)
        assertEquals(StepTone.GO, there.tone)
    }

    @Test
    fun itIsABusLegForTheProgressBar() {
        assertEquals(listOf(LegKind.WALK, LegKind.BUS), trip.legs().map { it.kind })
    }
}
