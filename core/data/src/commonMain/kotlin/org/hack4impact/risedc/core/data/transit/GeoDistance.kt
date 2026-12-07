package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.LatLng
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_RADIUS_METERS = 6_371_000.0
private const val HALF_TURN_DEGREES = 180.0

private fun Double.toRadians() = this * PI / HALF_TURN_DEGREES

/**
 * Straight-line (great-circle, Haversine) distance in meters between two points given in degrees.
 * This is "as the crow flies", not a walking distance.
 */
internal fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val deltaLat = (lat2 - lat1).toRadians()
    val deltaLng = (lng2 - lng1).toRadians()
    val a = sin(deltaLat / 2).let { it * it } +
        cos(lat1.toRadians()) * cos(lat2.toRadians()) * sin(deltaLng / 2).let { it * it }
    return 2 * EARTH_RADIUS_METERS * asin(sqrt(min(1.0, a)))
}

/** Straight-line distance in meters between two points; see [distanceMeters]. */
fun distanceMetersBetween(a: LatLng, b: LatLng): Double = distanceMeters(a.lat, a.lng, b.lat, b.lng)

/** The compass bearing from [from] to [to], in degrees clockwise from true north (0 to 360). */
fun bearingDegrees(from: LatLng, to: LatLng): Double {
    val lat1 = from.lat.toRadians()
    val lat2 = to.lat.toRadians()
    val deltaLng = (to.lng - from.lng).toRadians()
    val y = sin(deltaLng) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(deltaLng)
    val degrees = atan2(y, x) * HALF_TURN_DEGREES / PI
    return (degrees + 2 * HALF_TURN_DEGREES) % (2 * HALF_TURN_DEGREES)
}

/** Distance from [p] to the segment [a]–[b], on a flat projection around [p]: fine at city scale. */
internal fun segmentDistanceMeters(p: LatLng, a: LatLng, b: LatLng): Double {
    val metersPerDegree = EARTH_RADIUS_METERS * PI / HALF_TURN_DEGREES
    val cosLat = cos(p.lat.toRadians())
    fun x(q: LatLng) = (q.lng - p.lng) * cosLat * metersPerDegree
    fun y(q: LatLng) = (q.lat - p.lat) * metersPerDegree
    val ax = x(a)
    val ay = y(a)
    val dx = x(b) - ax
    val dy = y(b) - ay
    val lengthSquared = dx * dx + dy * dy
    val along = if (lengthSquared == 0.0) 0.0 else ((-ax * dx - ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
    return hypot(ax + along * dx, ay + along * dy)
}
