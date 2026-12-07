package org.hack4impact.risedc.transit.dev

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason

/**
 * What the Dev page makes the trip summary and the trip planner do, so every row of task 19's state table and
 * every planning message can be seen.
 */
enum class DevRouteMode(val label: String) {
    Normal("Normal"),
    Slow("Slow (8 s)"),
    NoRoute("No route"),
    OutsideArea("Outside WMATA"),
    Offline("Offline"),

    /** Planning only: the trip summary answers as Normal. */
    CantFollow("Can't follow"),
}

/** Debug builds: [inner], unless the Dev page forces an answer. Forced answers skip [inner] and its cache. */
class DevRoutePlanner(private val inner: RoutePlanner) : RoutePlanner {
    val mode = MutableStateFlow(DevRouteMode.Normal)

    override suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult = when (mode.value) {
        DevRouteMode.Normal, DevRouteMode.CantFollow -> inner.summary(origin, destination)
        DevRouteMode.Slow -> {
            delay(SLOW_MILLIS)
            inner.summary(origin, destination)
        }
        DevRouteMode.NoRoute -> RouteSummaryResult.NoRoute
        DevRouteMode.OutsideArea -> RouteSummaryResult.OutsideServiceArea
        DevRouteMode.Offline -> RouteSummaryResult.Unavailable(Reason.Offline)
    }

    private companion object {
        const val SLOW_MILLIS = 8_000L
    }
}
