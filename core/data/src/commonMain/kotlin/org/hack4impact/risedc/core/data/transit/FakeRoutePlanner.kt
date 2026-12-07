package org.hack4impact.risedc.core.data.transit

import kotlinx.coroutines.delay
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import kotlin.math.roundToInt

/**
 * Sample answers for debug builds without a Routes key: about 1.4x the straight-line distance, at a bus-and-train
 * pace plus a wait. Not a real estimate; never bound in a release build.
 */
class FakeRoutePlanner(private val delayMillis: Long = 600) : RoutePlanner {
    override suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult {
        delay(delayMillis)
        if (!WmataServiceArea.contains(origin.lat, origin.lng) ||
            !WmataServiceArea.contains(destination.lat, destination.lng)
        ) {
            return RouteSummaryResult.OutsideServiceArea
        }
        val meters = distanceMeters(origin.lat, origin.lng, destination.lat, destination.lng) * ROUTE_FACTOR
        val minutes = (meters / METERS_PER_MINUTE).roundToInt() + WAIT_MINUTES
        return RouteSummaryResult.Ready(minutes = minutes, distanceMeters = meters.roundToInt())
    }

    private companion object {
        const val ROUTE_FACTOR = 1.4
        const val METERS_PER_MINUTE = 300.0
        const val WAIT_MINUTES = 8
    }
}
