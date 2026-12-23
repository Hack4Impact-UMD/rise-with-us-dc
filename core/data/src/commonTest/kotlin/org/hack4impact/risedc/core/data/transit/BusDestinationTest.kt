package org.hack4impact.risedc.core.data.transit

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Headsigns are Transitous's (checked live, 2026-12-21); the "North to ..." form is WMATA's documented one. */
class BusDestinationTest {
    @Test
    fun theSamePlaceWrittenDifferently() {
        listOf(
            "Friendship Hts" to "North to Friendship Heights Station",
            "Wash Hospital Ctr" to "North to Washington Hospital Center",
            "N Bethesda" to "West to North Bethesda Station",
            "College Park" to "NORTH TO COLLEGE PARK",
            "McPherson Sq" to "McPherson Sq",
            // Transitous before WMATA's December 2026 timetable change.
            "North to College Park" to "North to College Park",
        ).forEach { (headsign, text) -> assertTrue(sameDestination(headsign, text), "$headsign / $text") }
    }

    @Test
    fun anotherPlaceOrDirection() {
        listOf(
            "College Park" to "South to Rhode Island Av",
            "Takoma" to "West to Takoma Langley",
            "North to College Park" to "South to College Park",
            // The documentation's words alone: no destination to compare.
            "College Park" to "North",
            "College Park" to "",
            "" to "",
        ).forEach { (headsign, text) -> assertFalse(sameDestination(headsign, text), "$headsign / $text") }
    }
}
