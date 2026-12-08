package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import kotlin.test.Test
import kotlin.test.assertEquals

/** Made-up streets near 38.9 N: east, then a turn, every point 10 m apart. */
class WalkTurnsTest {
    private val origin = LatLng(38.9, -77.0)
    private fun at(east: Double, north: Double) = LatLng(origin.lat + north / 111_320.0, origin.lng + east / 86_650.0)
    private fun line(from: Pair<Double, Double>, to: Pair<Double, Double>): List<LatLng> {
        val steps = (
            maxOf(
                kotlin.math.abs(to.first - from.first),
                kotlin.math.abs(to.second - from.second),
            ) / 10
            ).toInt()
        return (0..steps).map { i ->
            at(
                from.first + (to.first - from.first) * i / steps,
                from.second + (to.second - from.second) * i / steps,
            )
        }
    }

    @Test
    fun aRightAngleTurnSplitsTheWalk() {
        // East 200 m, then south 150 m: a right turn.
        val path = line(0.0 to 0.0, 200.0 to 0.0) + line(200.0 to 0.0, 200.0 to -150.0).drop(1)
        val parts = walkParts(path)
        assertEquals(listOf(Maneuver.DEPART, Maneuver.TURN_RIGHT), parts.map { it.maneuver })
        assertEquals(200.0, parts[0].meters, 2.0)
        assertEquals(path.last(), parts.last().end)
    }

    @Test
    fun aLeftAndASlightBendAreNamed() {
        // East 150 m, north 150 m (left), then north-west 150 m (a slight left).
        val path = line(0.0 to 0.0, 150.0 to 0.0) + line(150.0 to 0.0, 150.0 to 150.0).drop(1) +
            line(150.0 to 150.0, 50.0 to 260.0).drop(1)
        assertEquals(
            listOf(Maneuver.DEPART, Maneuver.TURN_LEFT, Maneuver.TURN_SLIGHT_LEFT),
            walkParts(path).map { it.maneuver },
        )
    }

    @Test
    fun aShortJogJoinsThePartBeforeItAndAStraightWalkIsOnePart() {
        // East 200 m, a 15 m jog north, east again 200 m: the jog isn't its own step.
        val jog = line(0.0 to 0.0, 200.0 to 0.0) + line(200.0 to 0.0, 200.0 to 15.0).drop(1) +
            line(200.0 to 15.0, 400.0 to 15.0).drop(1)
        // No turn at all: a jog left and back right is going straight on.
        assertEquals(listOf(Maneuver.DEPART), walkParts(jog).map { it.maneuver })
        assertEquals(listOf(Maneuver.DEPART), walkParts(line(0.0 to 0.0, 300.0 to 0.0)).map { it.maneuver })
    }

    @Test
    fun aPartTakesTheStreetItRunsAlong() {
        val path = line(0.0 to 0.0, 200.0 to 0.0) + line(200.0 to 0.0, 200.0 to -150.0).drop(1)
        val parts = walkParts(path, listOf(StreetSpan(5, 20, "H Street NW"), StreetSpan(21, 35, "3rd Street NW")))
        assertEquals(listOf("H Street NW", "3rd Street NW"), parts.map { it.street })
    }

    @Test
    fun repeatedPointsAreNoTurn() {
        // Transitous repeats each step's first point: no direction there, so no false turn.
        val south = line(0.0 to 0.0, 0.0 to -200.0)
        val repeated = listOf(south[0]) + south + listOf(south.last())
        assertEquals(listOf(Maneuver.DEPART), walkParts(repeated).map { it.maneuver })
    }

    @Test
    fun aStreetIsTheOneCoveringMostOfAPart() {
        val path = line(0.0 to 0.0, 200.0 to 0.0)
        val parts = walkParts(path, listOf(StreetSpan(0, 3, "Short St"), StreetSpan(3, 20, "Long Ave")))
        assertEquals(listOf("Long Ave"), parts.map { it.street })
    }
}
