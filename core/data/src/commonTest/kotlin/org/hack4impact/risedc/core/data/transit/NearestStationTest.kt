package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.RailLine.BL
import org.hack4impact.risedc.core.data.model.RailLine.GR
import org.hack4impact.risedc.core.data.model.RailLine.OR
import org.hack4impact.risedc.core.data.model.RailLine.RD
import org.hack4impact.risedc.core.data.model.RailLine.SV
import org.hack4impact.risedc.core.data.model.RailLine.YL
import org.hack4impact.risedc.core.data.model.Station
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NearestStationTest {
    private val metroCenter = Station("A01", "Metro Center", 38.898303, -77.028099, listOf(RD), "C01")
    private val metroCenterC = Station("C01", "Metro Center", 38.898303, -77.028099, listOf(BL, OR, SV), "A01")
    private val unionStation = Station("B03", "Union Station", 38.897723, -77.006745, listOf(RD))

    @Test
    fun distanceMetersMatchesKnownDistances() {
        val metroToUnion = distanceMeters(38.898303, -77.028099, 38.897723, -77.006745)
        // About 1.85 km as the crow flies.
        assertTrue(metroToUnion in 1_830.0..1_870.0, "Metro Center to Union Station was $metroToUnion m")
        assertEquals(0.0, distanceMeters(38.898303, -77.028099, 38.898303, -77.028099))
    }

    @Test
    fun picksTheClosestStationWithCoordinates() {
        val noCoordinates = Station("X01", "Unknown")
        val nearest = listOf(noCoordinates, metroCenter, unionStation).nearestTo(38.8977, -77.0070)
        assertEquals(unionStation, nearest?.station)
        assertTrue(requireNotNull(nearest).distanceMeters < 50.0)
    }

    @Test
    fun returnsNullWithoutStationsWithCoordinates() {
        assertNull(emptyList<Station>().nearestTo(38.9, -77.0))
        assertNull(listOf(Station("X01", "Unknown")).nearestTo(38.9, -77.0))
    }

    @Test
    fun transferStationListsTheLinesOfBothPlatforms() {
        val nearest = listOf(metroCenter, metroCenterC, unionStation).nearestTo(38.8983, -77.0281)
        assertEquals(metroCenter.copy(lines = listOf(RD, BL, OR, SV)), nearest?.station)

        // Same order whichever code wins, and a line both platforms list appears once.
        val sharedLine = metroCenterC.copy(lines = listOf(BL, RD))
        assertEquals(listOf(BL, RD), listOf(sharedLine, metroCenter).nearestTo(38.8983, -77.0281)?.station?.lines)
    }

    @Test
    fun transferPartnerMissingFromTheListKeepsTheStationsOwnLines() {
        assertEquals(listOf(RD), listOf(metroCenter).nearestTo(38.8983, -77.0281)?.station?.lines)
    }

    @Test
    fun bundledTransferStationsListEveryLine() {
        val galleryPlace = BundledStations.all.nearestTo(38.89834, -77.021851)?.station
        assertEquals(setOf(RD, GR, YL), galleryPlace?.lines?.toSet())
    }
}
