package org.hack4impact.risedc.transit.dev

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.transit.TripPlanResult
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.TripPlanner
import org.hack4impact.risedc.transit.trip.loadPracticeTrip

/** Debug builds: [inner], unless the Dev page's route switch ([mode]) forces an answer. */
class DevTripPlanner(private val inner: TripPlanner, private val mode: StateFlow<DevRouteMode>) : TripPlanner {
    override suspend fun plan(origin: LatLng, place: Place): TripPlanResult = when (mode.value) {
        DevRouteMode.Normal -> inner.plan(origin, place)
        DevRouteMode.Slow -> {
            delay(SLOW_MILLIS)
            inner.plan(origin, place)
        }
        DevRouteMode.NoRoute, DevRouteMode.OutsideArea -> TripPlanResult.Unavailable(Reason.NoRoute)
        DevRouteMode.Offline -> TripPlanResult.Unavailable(Reason.NoNetwork)
        DevRouteMode.CantFollow -> TripPlanResult.Unavailable(Reason.CantFollow)
    }

    private companion object {
        const val SLOW_MILLIS = 8_000L
    }
}

/**
 * Debug builds without a Routes key: every place gets the practice trip (Freedom Plaza to Eastern Market) under
 * the place's name and a new id, wherever the person is. Not a real plan; never bound in a release build.
 */
class PracticeTripPlanner(private val newId: () -> String, private val delayMillis: Long = 600) : TripPlanner {
    override suspend fun plan(origin: LatLng, place: Place): TripPlanResult {
        delay(delayMillis)
        val trip = loadPracticeTrip().copy(id = newId(), name = place.name, source = TripSource.AD_HOC)
        return TripPlanResult.Planned(trip)
    }
}
