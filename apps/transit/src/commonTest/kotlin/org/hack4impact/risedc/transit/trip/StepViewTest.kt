package org.hack4impact.risedc.transit.trip

import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.transit.Arrival
import org.hack4impact.risedc.core.data.transit.ArrivalStatus
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.core.data.transit.progress.TripProgressState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StepViewTest {
    private val stops = (0..4).map { BusStop("s$it", "Stop $it") }
    private val stations = (0..2).map { Station("A0$it", "Station $it") }
    private val trip = Trip(
        "t",
        "Test",
        listOf(
            TripStep.Walk(Maneuver.DEPART, 1, street = "14 St NW", minutes = 2, meters = 160),
            TripStep.Walk(Maneuver.UNKNOWN, 0, minutes = 1, meters = 40),
            TripStep.WaitBus(stops[0], "D10", minutes = 3, meters = 0),
            TripStep.RideBus(stops, stops.last(), minutes = 8, meters = 1500),
            TripStep.WaitRail(stations[0], RailLine.OR, stations.last(), minutes = 4, meters = 0),
            TripStep.RideRail(stations, stations.last(), minutes = 4, meters = 1700),
            TripStep.Walk(Maneuver.TURN_LEFT, 2, street = "7 St SE", minutes = 3, meters = 290),
        ),
        TripSource.SAVED,
    )

    private fun at(step: Int, phase: Phase, passed: Int? = null, known: Boolean = true) =
        TripProgressState(step, phase, passed, positionKnown = known)

    @Test
    fun walkWording() {
        assertEquals(
            StepView(
                "Walk to Bus Stop",
                StepIcon.WALK,
                "Start walking on 14 St NW. Walk 1 block.",
                LineTag.Street("14 St NW"),
                StepCircle.Arrow(Maneuver.DEPART),
                ring = 0.8f,
                caption = "2 minutes",
            ),
            stepView(trip, at(0, Phase.WALK)),
        )
        val unknown = stepView(trip, at(1, Phase.WALK))
        assertEquals("Keep going" to null, unknown.line to unknown.tag)
        assertEquals("Walk to Bus Stop", stepView(trip, at(1, Phase.WALK)).heading)
        val last = stepView(trip, at(6, Phase.WALK))
        assertEquals("Walk to Your Destination" to LineIcon.TURN_LEFT, last.heading to last.lineIcon)
    }

    @Test
    fun busAndRailWaitWording() {
        val wait = stepView(trip, at(2, Phase.WAIT))
        assertEquals(
            StepView(
                "Wait for Bus",
                StepIcon.BUS_STOP,
                "Look for Bus D10",
                LineTag.BusRoute("D10"),
                StepCircle.Waiting,
                StepTone.WAIT,
                ring = 0.5f,
                lineIcon = LineIcon.LOOK,
            ),
            wait,
        )
        val board = stepView(trip, at(2, Phase.BOARD))
        assertEquals(
            listOf("Get On Bus", StepIcon.BUS_STOP, StepCircle.Boarding, StepTone.GO),
            board.run {
                listOf(heading, icon, circle, tone)
            },
        )
        val rail = stepView(trip, at(4, Phase.WAIT))
        assertEquals("Wait for Train", rail.heading)
        assertEquals("Look for the Orange Line train to Station 2", rail.line)
        assertEquals(LineTag.Rail(RailLine.OR), rail.tag)
    }

    @Test
    fun arrivalWordingOnlyOnWaits() {
        val soon = Arrival("D10", "East", 3, ArrivalStatus.MINUTES)
        val now = soon.copy(minutes = 0, status = ArrivalStatus.ARRIVING)
        assertEquals("Arriving now", stepView(trip, at(2, Phase.WAIT), now).caption)
        val boarding = now.copy(status = ArrivalStatus.BOARDING)
        assertEquals("Boarding now", stepView(trip, at(4, Phase.BOARD), boarding).caption)
        val waiting = stepView(trip, at(2, Phase.WAIT), soon)
        assertEquals("Comes in 3 minutes", waiting.caption)
        assertTrue(waiting.spoken.endsWith("Comes in 3 minutes."))
        assertNull(stepView(trip, at(2, Phase.BOARD), soon).caption)
        assertEquals("2 minutes", stepView(trip, at(0, Phase.WALK), soon).caption)
    }

    @Test
    fun aRailWaitNamesTheArrivingTrainNotThePlannedOne() {
        val soon = Arrival("OR", "Silver Spring", 3, ArrivalStatus.MINUTES)
        val line = "Look for the Orange Line train to Silver Spring"
        val waiting = stepView(trip, at(4, Phase.WAIT), soon)
        assertEquals(line to LineTag.Rail(RailLine.OR), waiting.line to waiting.tag)
        assertEquals("Wait for Train. $line. Comes in 3 minutes.", waiting.spoken)

        val here = soon.copy(minutes = 0, status = ArrivalStatus.BOARDING)
        val board = stepView(trip, at(4, Phase.BOARD), here)
        assertEquals(line, board.line)
        assertEquals("Get On Train. $line. Boarding now.", board.spoken)
        // With no caption to add, what's read is still what's shown.
        val later = stepView(trip, at(4, Phase.BOARD), soon)
        assertEquals("Get On Train. $line", later.spoken)
    }

    @Test
    fun aRailWaitNamesThePlannedTrainWhenTheArrivingOneHasNoName() {
        val planned = "Look for the Orange Line train to Station 2"
        for (phase in listOf(Phase.WAIT, Phase.BOARD)) {
            for (destination in listOf(null, "", " ")) {
                val next = destination?.let { Arrival("OR", it, 0, ArrivalStatus.ARRIVING) }
                val view = stepView(trip, at(4, phase), next)
                assertEquals(planned, view.line)
                assertTrue(planned in view.spoken)
            }
        }
    }

    @Test
    fun aBusWaitDoesNotNameTheArrivingBusesDestination() {
        val next = Arrival("D10", "East", 0, ArrivalStatus.ARRIVING)
        for (phase in listOf(Phase.WAIT, Phase.BOARD)) {
            assertEquals("Look for Bus D10", stepView(trip, at(2, phase), next).line)
        }
    }

    @Test
    fun countdownWordingAndTone() {
        val far = stepView(trip, at(3, Phase.RIDE, passed = 1))
        assertEquals(StepCircle.Riding to 0.25f, far.circle to far.ring)
        assertEquals("3 stops to go", far.caption)
        assertEquals("Stay on the bus" to StepTone.RIDING, far.heading to far.tone)
        assertEquals("Stay on the bus. 3 stops to go. Get off at Stop 4.", far.spoken)
        val near = stepView(trip, at(3, Phase.RIDE, passed = 3))
        assertEquals("Get ready" to StepTone.GET_READY, near.heading to near.tone)
        val off = stepView(trip, at(3, Phase.RIDE, passed = 4))
        assertEquals("Get off now" to StepTone.GO, off.heading to off.tone)
        assertEquals("Get off now. This is Stop 4.", off.spoken)
        assertEquals("0 stops to go" to 1f, off.caption to off.ring)
        assertEquals("Get off at Station 2", stepView(trip, at(5, Phase.RIDE, passed = 0)).line)
    }

    @Test
    fun unknownPositionShowsNoNumber() {
        val unknown = stepView(trip, at(3, Phase.RIDE, passed = 2, known = false))
        assertNull(unknown.caption)
        assertEquals("Stay on the bus" to LineTag.Stop("Stop 4"), unknown.heading to unknown.tag)
        assertTrue(unknown.findingPosition)
    }

    @Test
    fun waitingNeedsNoPositionSoSaysNothingAboutIt() {
        listOf(Phase.WAIT, Phase.BOARD).forEach { phase ->
            assertFalse(stepView(trip, at(2, phase, known = false)).findingPosition)
        }
    }

    @Test
    fun legsAndProgress() {
        val legs = trip.legs()
        assertEquals(
            listOf(
                Leg(LegKind.WALK, 0..1),
                Leg(LegKind.BUS, 2..3),
                Leg(LegKind.TRAIN, 4..5),
                Leg(
                    LegKind.WALK,
                    6..6,
                ),
            ),
            legs,
        )
        val riding = at(3, Phase.RIDE, passed = 2)
        assertEquals(listOf(1f, 0.75f, 0f, 0f), legs.map { it.filled(trip, riding) })
        assertEquals("Part 2 of 4, on the bus", progressDescription(legs, riding))
        assertEquals(List(4) { 1f }, legs.map { it.filled(trip, at(6, Phase.ARRIVED)) })
        // A ride restarts from its wait, a walk from its first walk.
        assertEquals(listOf(0, 0, 2, 2, 4, 4, 6), trip.steps.indices.map { trip.partStart(it) })
    }

    @Test
    fun timeLeftIsHiddenWhenAStepHasNoTime() {
        assertEquals("25 min (2.2 mi)", timeLeft(trip, 0)) // 3,690 m
        assertEquals("3 min (0.1 mi)", timeLeft(trip, 6))
        val noTime = trip.copy(
            steps = trip.steps.toMutableList().also {
                it[4] =
                    TripStep.WaitRail(stations[0], RailLine.OR, stations.last())
            },
        )
        assertNull(timeLeft(noTime, 0))
        assertEquals("3 min (0.1 mi)", timeLeft(noTime, 6))
    }
}
