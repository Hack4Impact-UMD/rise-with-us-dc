package org.hack4impact.risedc.core.data.transit

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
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
