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
    }

    @Test
    fun aCutOffLineIsNull() {
        assertNull(decodePolyline("_p~iF~ps|U_ulL"))
    }
}
