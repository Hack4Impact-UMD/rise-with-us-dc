package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.LatLng
import kotlin.test.Test
import kotlin.test.assertEquals

class BearingTest {
    private val freedomPlaza = LatLng(38.8957, -77.0306)

    private fun bearingTo(dLat: Double, dLng: Double) =
        bearingDegrees(freedomPlaza, LatLng(freedomPlaza.lat + dLat, freedomPlaza.lng + dLng))

    @Test
    fun compassPointsAreClockwiseFromNorth() {
        assertEquals(0.0, bearingTo(0.001, 0.0), 0.5)
        assertEquals(90.0, bearingTo(0.0, 0.001), 0.5)
        assertEquals(180.0, bearingTo(-0.001, 0.0), 0.5)
        assertEquals(270.0, bearingTo(0.0, -0.001), 0.5)
    }

    @Test
    fun northeastIsBetweenNorthAndEast() {
        // A degree of longitude is shorter than one of latitude here, so equal steps point north of 45.
        val bearing = bearingTo(0.001, 0.001)
        assertEquals(true, bearing > 30 && bearing < 45, "bearing $bearing")
    }
}
