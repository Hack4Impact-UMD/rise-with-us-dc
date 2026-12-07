package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.LatLng
import kotlin.math.abs

private const val CHUNK_BITS = 5
private const val CHUNK_MASK = 0x1f
private const val MORE = 0x20
private const val OFFSET = 63
private const val SCALE = 1e5
private const val MAX_SHIFT = 30
private const val MAX_LAT = 9_000_000
private const val MAX_LNG = 18_000_000

/**
 * Decodes Google's encoded polyline format (developers.google.com/maps/documentation/utilities/polylinealgorithm).
 * Null if [encoded] is cut short or isn't one (a character outside it, a value too long, a point off the globe),
 * so a bad line falls back to the two stops instead of failing the plan.
 */
internal fun decodePolyline(encoded: String): List<LatLng>? {
    val points = mutableListOf<LatLng>()
    var index = 0
    var lat = 0
    var lng = 0

    // The next value, or null if the text ends or breaks the format.
    fun next(): Int? {
        var result = 0
        var shift = 0
        var value: Int? = null
        while (value == null && shift <= MAX_SHIFT) {
            val char = encoded.getOrNull(index++)?.takeIf { it in '?'..'~' } ?: break
            val chunk = char.code - OFFSET
            result = result or ((chunk and CHUNK_MASK) shl shift)
            shift += CHUNK_BITS
            if (chunk and MORE == 0) value = if (result and 1 != 0) (result shr 1).inv() else result shr 1
        }
        return value
    }

    var valid = true
    while (valid && index < encoded.length) {
        val dLat = next()
        val dLng = next()
        valid = dLat != null && dLng != null && abs(lat + dLat) <= MAX_LAT && abs(lng + dLng) <= MAX_LNG
        if (valid) {
            lat += dLat!!
            lng += dLng!!
            points += LatLng(lat / SCALE, lng / SCALE)
        }
    }
    return points.takeIf { valid }
}
