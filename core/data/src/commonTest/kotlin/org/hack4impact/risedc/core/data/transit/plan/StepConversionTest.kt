package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.Maneuver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StepConversionTest {
    @Test
    fun googleManeuversMapToOursAndEverythingElseIsUnknown() {
        val ours = Maneuver.entries - Maneuver.UNKNOWN
        ours.forEach { assertEquals(it, maneuverOf(it.name)) }
        listOf(null, "", "MANEUVER_UNSPECIFIED", "NAME_CHANGE", "ROUNDABOUT_LEFT", "FORK_RIGHT", "RAMP_LEFT", "UNKNOWN")
            .forEach { assertEquals(Maneuver.UNKNOWN, maneuverOf(it), "$it") }
    }

    @Test
    fun theStreetIsCopiedExactlyWhenTheInstructionNamesOne() {
        val cases = mapOf(
            "Turn right onto 3rd St SW" to "3rd St SW",
            "Turn right onto 3rd St SW\nDestination will be on the left" to "3rd St SW",
            "Head east on Pennsylvania Ave NW toward 13th St NW" to "Pennsylvania Ave NW",
            "Head north on 7th St SE" to "7th St SE",
            "Turn left to stay on Independence Ave SW" to "Independence Ave SW",
            "Continue onto Constitution Ave NW." to "Constitution Ave NW",
            "Slight left onto E Capitol St NE, then turn right" to "E Capitol St NE",
            "Turn left onto Washington Cir NW for 200 m" to "Washington Cir NW",
        )
        cases.forEach { (instruction, street) -> assertEquals(street, streetFrom(instruction), instruction) }
    }

    @Test
    fun noStreetWhenTheInstructionDoesNotNameExactlyOne() {
        listOf(
            null,
            "",
            "Walk to Eastern Market",
            "Take the stairs",
            "Turn right",
            "Turn right at 14th St NW",
            "Head south on 13th St NW and turn left on F St NW",
            "Turn right onto ",
        ).forEach { assertNull(streetFrom(it), "$it") }
    }

    @Test
    fun blocksComeFromMeters() {
        assertEquals(0, blocksFor(0))
        assertEquals(0, blocksFor(60))
        assertEquals(1, blocksFor(173))
        assertEquals(2, blocksFor(278))
        assertEquals(0, blocksFor(-5))
    }

    @Test
    fun minutesRoundUpAndAreNeverNegative() {
        assertEquals(0, minutesFor(0.0))
        assertEquals(1, minutesFor(1.0))
        assertEquals(2, minutesFor(61.0))
        assertEquals(0, minutesFor(-30.0))
    }

    @Test
    fun routesDurationsAreSecondsAndMissingMeansZero() {
        assertEquals(1563.0, secondsOf("1563s"))
        assertEquals(12.5, secondsOf("12.5s"))
        assertEquals(0.0, secondsOf(null))
        assertNull(secondsOf("soon"))
    }
}
