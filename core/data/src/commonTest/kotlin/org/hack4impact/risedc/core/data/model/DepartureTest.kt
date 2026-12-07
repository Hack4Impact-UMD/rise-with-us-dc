package org.hack4impact.risedc.core.data.model

import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class DepartureTest {
    private val stop = TransitStop("Stamp Student Union", LatLng(38.98806, -76.94477))

    private fun at(time: String?) = TripStep.WaitOther(
        stop,
        "104",
        Vehicle.BUS,
        departsAtMillis = time?.let { Instant.parse(it).toEpochMilliseconds() },
    )

    @Test
    fun googlesTimeIsShownOnTheLocalClock() {
        // A fixed offset: the web build has no time-zone database. (DC in winter.)
        val dc = UtcOffset(hours = -5).asTimeZone()
        assertEquals("3:05 PM", at("2026-12-07T20:05:00Z").departureClock(dc))
        assertEquals("12:00 AM", at("2026-12-08T05:00:00Z").departureClock(dc))
        assertEquals("12:30 PM", at("2026-12-07T17:30:00Z").departureClock(dc))
        assertNull(at(null).departureClock(dc))
    }
}
