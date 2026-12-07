package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.BundledStations
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RideMatchingTest {
    private val d10 = RiseJson.decodeFromString(WmataRouteDetails.serializer(), D10_DETAILS)

    private fun stopAt(id: String, vararg routes: String) = WmataStop(id, "Stop $id", 38.9, -77.0, routes.toList())

    @Test
    fun googlesRouteNameIsUsedInWmatasSpellingWhenBothEndsServeIt() {
        val board = listOf(stopAt("1", "D10", "D10v1", "32"))
        val exit = listOf(stopAt("2", "D10", "V4"))
        assertEquals("D10", busRouteId("d10", board, exit))
    }

    @Test
    fun aRenamedRouteIsWmatasNameWhenOnlyOneRouteServesBothEnds() {
        // Google still says the old name; WMATA lists only the new one at both ends.
        val board = listOf(stopAt("1", "C61", "32"))
        val exit = listOf(stopAt("2", "C61v1", "V4"))
        assertEquals("C61", busRouteId("D6", board, exit))
    }

    @Test
    fun noRouteWhenItCantTell() {
        val board = listOf(stopAt("1", "C61", "D10"))
        val exit = listOf(stopAt("2", "C61", "D10"))
        assertNull(busRouteId("X9", board, exit))
        assertNull(busRouteId("D10", board, emptyList()))
    }

    @Test
    fun theRideIsSlicedFromTheBoardingStopToTheExitStop() {
        val stops = sliceRide(d10, listOf("1000976", "1000977"), listOf("1000729", "1000730"), googleStopCount = 5)
        assertEquals(
            listOf("1000976", "1000944", "1003033", "1000889", "1000833", "1000729"),
            stops?.map { it.id },
        )
        assertEquals(38.88745, stops?.last()?.lat)
    }

    @Test
    fun theOtherDirectionIsUsedWhenTheStopsComeInThatOrder() {
        val stops = sliceRide(d10, listOf("1000730"), listOf("1000977"), googleStopCount = 2)
        assertEquals(listOf("1000730", "1000834", "1000977"), stops?.map { it.id })
    }

    @Test
    fun aStopCountMismatchKeepsWmatasStops() {
        // Google counts 3 stops; WMATA lists 5 after boarding. WMATA's list wins, and none are invented or dropped.
        val stops = sliceRide(d10, listOf("1000976"), listOf("1000729"), googleStopCount = 3)
        assertEquals(6, stops?.size)
    }

    @Test
    fun noSliceWhenTheStopsArentOnTheRouteInOrder() {
        assertNull(sliceRide(d10, listOf("1000729"), listOf("1000976"), googleStopCount = 5))
        assertNull(sliceRide(d10, listOf("9999999"), listOf("1000729"), googleStopCount = 5))
    }

    @Test
    fun stopsNearAPointAreClosestFirst() {
        val near = listOf(
            WmataStop("far", "", 38.8960, -77.0300),
            WmataStop("0", "no id", 38.8951, -77.0289),
            WmataStop("close", "", 38.89507, -77.02888),
        )
        assertEquals(listOf("close", "far"), idsByDistance(near, LatLng(38.895071, -77.028878)))
    }

    @Test
    fun railLinesComeFromTheColorOrCode() {
        assertEquals(RailLine.OR, railLineOf("Orange Line", null))
        assertEquals(RailLine.RD, railLineOf("Red", null))
        assertEquals(RailLine.SV, railLineOf(null, "SV"))
        assertNull(railLineOf("Metrorail", null))
        assertNull(railLineOf("Blue/Orange", null))
    }

    @Test
    fun aTransferStationGivesThePlatformOfTheLine() {
        val lEnfant = LatLng(38.8848, -77.0220)
        assertEquals("D03", BundledStations.all.platformNear(lEnfant, RailLine.OR, 300.0)?.code)
        assertEquals("F03", BundledStations.all.platformNear(lEnfant, RailLine.GR, 300.0)?.code)
        assertNull(BundledStations.all.platformNear(lEnfant, RailLine.RD, 300.0))
    }

    @Test
    fun aRailRideRunsEitherWayWithTheTerminalAhead() {
        val path = listOf("K08", "C05", "D01", "D04", "D05", "D06", "D13")
        val east = railRide(path, "D04", "D06", BundledStations.all)
        assertEquals(listOf("D04", "D05", "D06"), east?.stops?.map { it.code })
        assertEquals("D13", east?.toward?.code)
        val west = railRide(path, "D06", "D04", BundledStations.all)
        assertEquals(listOf("D06", "D05", "D04"), west?.stops?.map { it.code })
        assertEquals("K08", west?.toward?.code)
        assertNull(railRide(path, "D04", "A01", BundledStations.all))
    }
}
