package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.LatLng

private const val CHUNK_BITS = 5
private const val CHUNK_MASK = 0x1f
private const val MORE = 0x20
private const val OFFSET = 63
private const val SCALE = 1e5

/**
 * Decodes Google's encoded polyline format (developers.google.com/maps/documentation/utilities/polylinealgorithm).
 * Null if [encoded] is cut short.
 */
internal fun decodePolyline(encoded: String): List<LatLng>? {
    val points = mutableListOf<LatLng>()
    var index = 0
    var lat = 0
    var lng = 0
    fun next(): Int? {
        var result = 0
        var shift = 0
        while (true) {
            val chunk = (encoded.getOrNull(index++) ?: return null).code - OFFSET
            result = result or ((chunk and CHUNK_MASK) shl shift)
            shift += CHUNK_BITS
            if (chunk and MORE == 0) break
        }
        return if (result and 1 != 0) (result shr 1).inv() else result shr 1
    }
    while (index < encoded.length) {
        val dLat = next()
        val dLng = next()
        if (dLat == null || dLng == null) return null
        lat += dLat
        lng += dLng
        points += LatLng(lat / SCALE, lng / SCALE)
    }
    return points
}
