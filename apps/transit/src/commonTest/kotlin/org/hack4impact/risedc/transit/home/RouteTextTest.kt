package org.hack4impact.risedc.transit.home

import kotlin.test.Test
import kotlin.test.assertEquals

class RouteTextTest {
    @Test
    fun theMockupsExample() {
        assertEquals(RouteText("26 min (4.2 mi)", "26 minutes, 4.2 miles"), routeText(26, 6759))
    }

    @Test
    fun shortDistancesSayLessThanATenth() {
        assertEquals(RouteText("1 min (less than 0.1 mi)", "1 minute, less than 0.1 miles"), routeText(1, 80))
    }

    @Test
    fun wholeMilesKeepTheirDecimalAndOneMileIsSingular() {
        assertEquals("12 min (1.0 mi)", routeText(12, 1609).shown)
        assertEquals("12 minutes, 1 mile", routeText(12, 1609).spoken)
        assertEquals("30 min (2.0 mi)", routeText(30, 3219).shown)
    }

    @Test
    fun longTripsShowHours() {
        assertEquals(RouteText("1 hr 5 min (12.4 mi)", "1 hour 5 minutes, 12.4 miles"), routeText(65, 20000))
        assertEquals(RouteText("2 hr (20.0 mi)", "2 hours, 20.0 miles"), routeText(120, 32187))
    }
}
