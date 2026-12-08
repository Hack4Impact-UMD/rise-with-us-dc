package org.hack4impact.risedc.transit.trip

import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.model.Vehicle
import org.hack4impact.risedc.core.data.model.departureClock
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.core.data.transit.progress.TripProgressState

/** On a ride with no stop count (not WMATA's), "Get ready" this far from the exit stop: a stop or two. */
private const val GET_READY_METERS = 400.0

/** Within this of the exit stop, it's time to get off. */
private const val GET_OFF_METERS = 60.0

/**
 * A wait for a bus or train WMATA doesn't run: the timetable's time in place of live arrivals, and it moves on
 * only when the ride starts (the vehicle pulls away), never to "Get on" by itself.
 */
internal fun otherWaitView(phase: Phase, step: TripStep.WaitOther): StepView {
    val bus = step.vehicle == Vehicle.BUS
    val toward = step.headsign?.takeIf { it.isNotBlank() }?.let { " to $it" }.orEmpty()
    val line = if (bus) "Look for Bus ${step.line}$toward" else "Look for the ${step.line} train$toward"
    val view = waitView(
        phase,
        if (bus) "Bus" else "Train",
        if (bus) StepIcon.BUS_STOP else StepIcon.TRAIN,
        line,
        LineTag.BusRoute(step.line),
        next = null,
    )
    val scheduled = step.departureClock()?.let { "Scheduled for $it" } ?: return view
    return view.copy(caption = scheduled, spoken = "${view.spoken}. $scheduled.")
}

/** A ride WMATA doesn't run: no stop count, so "Get ready" and "Get off now" go by distance to the exit stop. */
internal fun otherRideView(progress: TripProgressState, trip: Trip, step: TripStep.RideOther): StepView {
    val bus = step.vehicle == Vehicle.BUS
    val ride = rideView(
        null,
        progress.ridden(trip),
        if (bus) "bus" else "train",
        if (bus) StepIcon.BUS else StepIcon.TRAIN,
        step.exitAt.name,
    )
    val toGo = progress.metersToGo(trip) ?: return ride
    val atExit = progress.lastStopPassed == step.path.lastIndex || toGo <= GET_OFF_METERS
    return when {
        atExit -> ride.copy(
            heading = "Get off now",
            tone = StepTone.GO,
            spoken = "Get off now. This is ${step.exitAt.name}.",
        )
        toGo <= GET_READY_METERS -> ride.copy(
            heading = "Get ready",
            tone = StepTone.GET_READY,
            caption = "Almost there",
            spoken = "Get ready. Almost there. ${ride.line}.",
        )
        else -> ride
    }
}
