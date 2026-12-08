package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.LatLng
import kotlin.math.abs

private const val CHUNK_BITS = 5
private const val CHUNK_MASK = 0x1f
private const val MORE = 0x20
private const val OFFSET = 63
private const val MAX_SHIFT = 30
private const val DEFAULT_PRECISION = 5
private val POWERS_OF_TEN = listOf(1.0, 1e1, 1e2, 1e3, 1e4, 1e5, 1e6, 1e7)
private const val MAX_LAT_DEGREES = 90
private const val MAX_LNG_DEGREES = 180

/**
 * Decodes the encoded polyline format (developers.google.com/maps/documentation/utilities/polylinealgorithm);
 * Transitous uses it with [precision] 6. Null if [encoded] is cut short or isn't one (a character outside it, a
 * value too long, a point off the globe), so a bad line falls back to the stops instead of failing the plan.
 */
internal fun decodePolyline(encoded: String, precision: Int = DEFAULT_PRECISION): List<LatLng>? {
    val scale = POWERS_OF_TEN.getOrNull(precision) ?: return null
    val reader = PolylineReader(encoded)
    val points = mutableListOf<LatLng>()
    var lat = 0
    var lng = 0
    var valid = true
    while (valid && !reader.done) {
        val dLat = reader.next()
        val dLng = reader.next()
        valid = dLat != null && dLng != null && onGlobe(lat + dLat, lng + dLng, scale)
        if (valid) {
            lat += dLat!!
            lng += dLng!!
            points += LatLng(lat / scale, lng / scale)
        }
    }
    return points.takeIf { valid }
}

private fun onGlobe(lat: Int, lng: Int, scale: Double) =
    abs(lat) <= MAX_LAT_DEGREES * scale && abs(lng) <= MAX_LNG_DEGREES * scale

private class PolylineReader(private val text: String) {
    private var index = 0

    val done get() = index >= text.length

    /** The next value, or null if the text ends or breaks the format. */
    fun next(): Int? {
        var result = 0
        var shift = 0
        var value: Int? = null
        while (value == null && shift <= MAX_SHIFT) {
            val char = text.getOrNull(index++)?.takeIf { it in '?'..'~' } ?: break
            val chunk = char.code - OFFSET
            result = result or ((chunk and CHUNK_MASK) shl shift)
            shift += CHUNK_BITS
            if (chunk and MORE == 0) value = if (result and 1 != 0) (result shr 1).inv() else result shr 1
        }
        return value
    }
}
