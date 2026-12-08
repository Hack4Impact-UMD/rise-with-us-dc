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

    @Test
    fun sevenDecimalsFarWestAreRightAndHugeValuesAreRejected() {
        // -120.2 at seven decimals sets the 32nd bit: it must not wrap into a positive number.
        val encoded = encode(38.5, -120.2, precision = 7)
        val point = decodePolyline(encoded, precision = 7)!!.single()
        assertEquals(38.5, point.lat, 1e-6)
        assertEquals(-120.2, point.lng, 1e-6)
        assertNull(decodePolyline("~~~~~~~~~~~~~~~~?", precision = 7))
    }

    private fun encode(lat: Double, lng: Double, precision: Int): String {
        val scale = listOf(1.0, 1e1, 1e2, 1e3, 1e4, 1e5, 1e6, 1e7)[precision]
        fun one(value: Double): String {
            var v = kotlin.math.round(value * scale).toLong()
            v = if (v < 0) (v shl 1).inv() else v shl 1
            val out = StringBuilder()
            while (v >= 0x20) {
                out.append(((0x20 or (v and 0x1f).toInt()) + 63).toChar())
                v = v ushr 5
            }
            return out.append((v.toInt() + 63).toChar()).toString()
        }
        return one(lat) + one(lng)
    }
}
