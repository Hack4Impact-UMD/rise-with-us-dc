package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.RailLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrainDestinationTest {
    /** Left: what WMATA sends without a destination code. Right: the station's name in our list. */
    private val sent = mapOf(
        "Shady Grove" to "Shady Grove",
        "Shady Grv" to "Shady Grove",
        "New Crlton" to "New Carrollton",
        "NewCrlton" to "New Carrollton",
        "Greenbelt" to "Greenbelt",
        "Branch Av" to "Branch Ave",
        "Huntington" to "Huntington",
        "Mt Vern Sq" to "Mt Vernon Sq 7th St-Convention Center",
        "MtVern Sq" to "Mt Vernon Sq 7th St-Convention Center",
        "SilvrSpg" to "Silver Spring",
        "Largo" to "Downtown Largo",
        "Largo Town Center" to "Downtown Largo",
        "Dwntwn Largo" to "Downtown Largo",
        "Vienna" to "Vienna/Fairfax-GMU",
        "Franconia" to "Franconia-Springfield",
        "Ashburn" to "Ashburn",
        "Glenmont" to "Glenmont",
    )

    @Test
    fun readsTheNamesWmataSendsOnEveryLine() {
        for ((sign, name) in sent) {
            assertTrue(isShortFor(sign, name), "$sign is $name")
            val lines = RailLine.entries.map { pathsOf(it).flatten() }
            assertTrue(lines.any { line -> line.any { it.name == name } }, name)
            for (line in lines) {
                val expected = name.takeIf { line.any { it.name == name } }
                assertEquals(expected, stationNamed(sign, line)?.name, sign)
            }
        }
    }

    @Test
    fun everyWayToShortenAStationsNameLeadsOnlyToIt() {
        for (line in RailLine.entries) {
            val stations = pathsOf(line).flatten().distinct()
            for (station in stations) {
                val words = station.name.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }
                val shortened = listOf(
                    words,
                    words.map { it.take(3) },
                    words.map { it.take(4) },
                    words.map { it.take(1) + it.drop(1).filterNot { letter -> letter in "aeiou" } },
                )
                for (sign in shortened.flatMap { listOf(it.joinToString(" "), it.joinToString("")) }) {
                    val found = stationNamed(sign, stations)
                    // Nothing is a safe answer; another station never is.
                    assertTrue(found == null || found.code == station.code, "$line: $sign gave ${found?.name}")
                }
                assertEquals(station.code, stationNamed(station.name, stations)?.code)
            }
        }
    }

    @Test
    fun signsThatNameNoStationMatchNothingOnAnyLine() {
        val signs = listOf(
            "Train", "No Passenger", "NoPassenger", "No Psngr", "No", "ssenger", "", "--", " ", "Special", "Express",
            "Not in Service", "Out of Service", "Test Train", "Unknown", "Pocket track", "N", "S",
            "North", "South", "East", "West",
        )
        for (line in RailLine.entries) {
            for (sign in signs) assertNull(stationNamed(sign, pathsOf(line).flatten()), "$line: '$sign'")
        }
    }

    @Test
    fun aNameTwoStationsShareIsNeither() {
        val silver = pathsOf(RailLine.SV).flatten()
        assertNull(stationNamed("Capitol", silver)) // Capitol South or Capitol Heights
        assertEquals("D05", stationNamed("Capitol South", silver)?.code) // On both paths, but one station.
    }

    @Test
    fun aNameInFullWinsOverOnesItCouldBeShortFor() {
        assertEquals("C07", stationNamed("Pentagon", pathsOf(RailLine.BL).flatten())?.code)
    }

    @Test
    fun otherStationsDontMatch() {
        assertFalse(isShortFor("Glenmont", "Greenbelt"))
        assertFalse(isShortFor("Shady Grove", "Shady"))
        assertFalse(isShortFor("SilvrSpg", "Silver"))
    }
}
