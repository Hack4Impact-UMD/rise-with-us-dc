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
        assertEquals(true, walkParts(jog).none { it.meters < 25 })
        assertEquals(listOf(Maneuver.DEPART), walkParts(line(0.0 to 0.0, 300.0 to 0.0)).map { it.maneuver })
    }

    @Test
    fun aPartTakesTheStreetItRunsAlong() {
        val path = line(0.0 to 0.0, 200.0 to 0.0) + line(200.0 to 0.0, 200.0 to -150.0).drop(1)
        val parts = walkParts(path, listOf(0 to "", 5 to "H Street NW", 22 to "3rd Street NW"))
        assertEquals(listOf("H Street NW", "3rd Street NW"), parts.map { it.street })
    }
}
