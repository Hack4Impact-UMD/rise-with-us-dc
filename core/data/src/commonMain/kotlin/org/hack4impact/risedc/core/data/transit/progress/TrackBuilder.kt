package org.hack4impact.risedc.core.data.transit.progress

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween

private const val MILLIS_PER_SECOND = 1000
private const val INTERVAL_MILLIS = 2_000L
private const val ACCURACY_METERS = 8.0

/** Builds a pretend track of fixes, for tests and the dev page's practice trip. */
class TrackBuilder(start: LatLng, startMillis: Long = 0) {
    private var at = start
    var timeMillis = startMillis
        private set
    private val fixes = mutableListOf(Fix(start.lat, start.lng, ACCURACY_METERS, startMillis))

    /** Moves in a straight line at [metersPerSecond], one fix per interval, ending exactly at [to]. */
    fun moveTo(to: LatLng, metersPerSecond: Double): TrackBuilder {
        val seconds = distanceMetersBetween(at, to) / metersPerSecond
        val count = maxOf(1, (seconds * MILLIS_PER_SECOND / INTERVAL_MILLIS).toInt())
        val from = at
        for (i in 1..count) {
            val f = i.toDouble() / count
            timeMillis += (seconds * MILLIS_PER_SECOND / count).toLong()
            val lat = from.lat + (to.lat - from.lat) * f
            fixes += Fix(lat, from.lng + (to.lng - from.lng) * f, ACCURACY_METERS, timeMillis)
        }
        at = to
        return this
    }

    /** Stays put for [millis], one fix per interval. */
    fun stay(millis: Long): TrackBuilder {
        repeat((millis / INTERVAL_MILLIS).toInt()) {
            timeMillis += INTERVAL_MILLIS
            fixes += Fix(at.lat, at.lng, ACCURACY_METERS, timeMillis)
        }
        return this
    }

    fun build(): List<Fix> = fixes.toList()
}
