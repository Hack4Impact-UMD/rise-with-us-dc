package org.hack4impact.risedc.transit.trip

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.TripStore
import org.hack4impact.risedc.core.data.transit.progress.TrackBuilder
import org.hack4impact.risedc.core.data.transit.progress.TripEvent
import org.hack4impact.risedc.transit.resources.Res

private const val WALK_MPS = 1.4
private const val BUS_MPS = 10.0
private const val RAIL_MPS = 15.0
private const val WAIT_BEFORE_ARRIVAL_MILLIS = 20_000L
private const val WAIT_AFTER_ARRIVAL_MILLIS = 8_000L
private const val DWELL_AT_EXIT_MILLIS = 10_000L
private const val SIGNAL_LOST_AFTER_MILLIS = 15_000L
private const val START_WEST_OF_FIRST_WALK_END = 0.002
private const val LOST_FROM_STOP = 1
private const val LOST_UNTIL_STOP = 4

/** Pretend seconds per real second for the practice track. At 10x the whole trip plays in about a minute. */
val PRACTICE_SPEEDS = listOf(1, 10, 30)

/** The bundled practice trip's id, from its JSON. */
const val PRACTICE_TRIP_ID = "practice"

/** An event and when it happens, counted from the start of the track. */
data class TimedEvent(val atMillis: Long, val event: TripEvent)

/** The bundled practice trip: Freedom Plaza to Eastern Market by the D10 bus and the Orange line. */
suspend fun loadPracticeTrip(): Trip = parseTrip(Res.readBytes("files/trips/practice.json").decodeToString())

fun parseTrip(json: String): Trip = RiseJson.decodeFromString(json)

/** Finds the practice trip or a saved trip by id. */
suspend fun TripStore.load(id: String): Trip? = if (id == PRACTICE_TRIP_ID) loadPracticeTrip() else get(id)

/**
 * A pretend journey along [trip], for the dev page and tests. The signal drops on the first ride after its
 * first stop, so the stop count has to catch up. [trip] must have every position (see `TripProgress.missingPositions`).
 */
fun practiceTrack(trip: Trip): List<TimedEvent> {
    val firstEnd = trip.steps.firstNotNullOf { (it as? TripStep.Walk)?.end }
    val track = TrackBuilder(LatLng(firstEnd.lat, firstEnd.lng - START_WEST_OF_FIRST_WALK_END))
    val arrivals = mutableListOf<TimedEvent>()
    var signalLost: LongRange? = null
    trip.steps.forEachIndexed { index, step ->
        when (step) {
            is TripStep.Walk -> track.moveTo(step.end!!, WALK_MPS)
            is TripStep.WaitBus -> track.waitFor(index, step.stop.position!!, arrivals)
            is TripStep.WaitRail -> track.waitFor(index, step.station.position!!, arrivals)
            is TripStep.RideBus -> {
                val stops = step.stops.map { it.position!! }
                val reached = track.ride(stops, BUS_MPS)
                if (signalLost == null && stops.size > LOST_UNTIL_STOP) {
                    signalLost = reached[LOST_FROM_STOP] + SIGNAL_LOST_AFTER_MILLIS until reached[LOST_UNTIL_STOP]
                }
            }
            is TripStep.RideRail -> track.ride(step.stops.map { it.position!! }, RAIL_MPS)
            // No arrivals for these: the ride starts when the vehicle pulls away.
            is TripStep.WaitOther -> track.moveTo(step.stop.position, WALK_MPS).stay(WAIT_BEFORE_ARRIVAL_MILLIS)
            is TripStep.RideOther -> track.ride(step.path, BUS_MPS)
        }
    }
    val fixes = track.build().filterNot { signalLost?.contains(it.timeMillis) == true }
    return (fixes.map { TimedEvent(it.timeMillis, TripEvent.Position(it)) } + arrivals).sortedBy { it.atMillis }
}

private fun TrackBuilder.waitFor(stepIndex: Int, stop: LatLng, arrivals: MutableList<TimedEvent>) {
    moveTo(stop, WALK_MPS).stay(WAIT_BEFORE_ARRIVAL_MILLIS)
    arrivals += TimedEvent(timeMillis, TripEvent.Arrivals(stepIndex, arriving = true))
    stay(WAIT_AFTER_ARRIVAL_MILLIS)
}

/** Rides from the first stop to the last and waits there; returns when each stop was reached. */
private fun TrackBuilder.ride(stops: List<LatLng>, metersPerSecond: Double): List<Long> {
    val reached = listOf(timeMillis) + stops.drop(1).map { moveTo(it, metersPerSecond).timeMillis }
    stay(DWELL_AT_EXIT_MILLIS)
    return reached
}
