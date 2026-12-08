package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.LatLng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PolylineTest {
    @Test
    fun googlesExampleDecodes() {
        // The worked example in Google's polyline algorithm docs.
        assertEquals(
            listOf(LatLng(38.5, -120.2), LatLng(40.7, -120.95), LatLng(43.252, -126.453)),
            decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@"),
        )
        assertEquals(emptyList(), decodePolyline(""))
        // Transitous uses six decimals: a short walk near Union Station, from its live answer.
        assertEquals(2, decodePolyline("uaceiAp|a{qCJs@", precision = 6)?.size)
        assertEquals(38.9, decodePolyline("uaceiAp|a{qCJs@", precision = 6)!!.first().lat, 0.01)
    }

    @Test
    fun aCutOffOrBrokenLineIsNull() {
        assertNull(decodePolyline("_p~iF~ps|U_ulL"))
        // A character outside the format, a value that never ends, a point off the globe.
        assertNull(decodePolyline("_p~iF~ps|U\n"))
        assertNull(decodePolyline("~".repeat(20)))
        assertNull(decodePolyline("_gjaR?")) // 100 degrees north
    }
}
