package org.hack4impact.risedc.core.data.transit

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrainDestinationTest {
    /** Left: what WMATA sent without a destination code on 2026-12-21. Right: the station's name in its line paths. */
    @Test
    fun readsTheNamesWmataSends() {
        val sent = mapOf(
            "Shady Grove" to "Shady Grove",
            "Shady Grv" to "Shady Grove",
            "New Crlton" to "New Carrollton",
            "Greenbelt" to "Greenbelt",
            "Branch Av" to "Branch Ave",
            "Huntington" to "Huntington",
            "Mt Vern Sq" to "Mt Vernon Sq 7th St-Convention Center",
        )
        for ((short, name) in sent) assertTrue(isShortFor(short, name), "$short is $name")
    }

    @Test
    fun otherStationsAndNonDestinationsDontMatch() {
        val stations = listOf("Vienna/Fairfax-GMU", "Glenmont", "Greenbelt", "New Carrollton", "Shady Grove")
        for (sign in listOf("Train", "No Passenger", "ssenger", "", "--")) {
            for (name in stations) assertFalse(isShortFor(sign, name), "$sign isn't $name")
        }
        assertFalse(isShortFor("Glenmont", "Greenbelt"))
        assertFalse(isShortFor("Shady Grove", "Shady"))
    }
}
