package org.hack4impact.risedc.core.data.transit.progress

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import org.hack4impact.risedc.core.data.transit.segmentDistanceMeters

private const val MILLIS_PER_SECOND = 1000.0

/**
 * One position. [timeMillis] is when the app received it (from the app's clock), so a stale cached fix
 * can't count as fresh. Never log or save one.
 */
data class Fix(val lat: Double, val lng: Double, val accuracyMeters: Double, val timeMillis: Long) {
    override fun toString() = "Fix(accuracy=$accuracyMeters, time=$timeMillis)"
}

sealed interface TripEvent {
    data class Position(val fix: Fix) : TripEvent

    /** The caller decides "arriving": rail ARR or BRD, bus 1 minute or less. */
    data class Arrivals(val stepIndex: Int, val arriving: Boolean) : TripEvent

    data class Tick(val timeMillis: Long) : TripEvent
}

/** WALK for walk steps, WAIT then BOARD for wait steps, RIDE for ride steps, ARRIVED after the last step. */
enum class Phase { WALK, WAIT, BOARD, RIDE, ARRIVED }

data class Thresholds(
    val walkEndMeters: Double = 25.0,
    val arriveMeters: Double = 30.0,
    val nearStopMeters: Double = 50.0,
    val leftStopMeters: Double = 75.0,
    val vehicleSpeedMps: Double = 4.0,
    val walkingSpeedMps: Double = 2.5,
    val staleMillis: Long = 30_000,
    /** Fixes closer together than this give no speed. */
    val minSpeedMillis: Long = 1_000,
    /** On a ride followed along a line (not stop by stop), how far ahead a fix may match at least. */
    val pathAheadMeters: Double = 500.0,
    /** ...and further after a gap: as far as a train could have gone since the last fix. */
    val fastestVehicleMps: Double = 35.0,
    /** On such a ride, this close to the exit stop along the line is the stop ("Get off now"). */
    val getOffMeters: Double = 60.0,
)

data class TripProgressState(
    val stepIndex: Int,
    val phase: Phase,
    /** Index of the last stop passed on a ride; null when unknown or not riding. */
    val lastStopPassed: Int? = null,
    /** False until a usable fix arrives, and again after [Thresholds.staleMillis] without one. */
    val positionKnown: Boolean = false,
    internal val lastFix: Fix? = null,
    internal val candidate: Target? = null,
) {
    /** The last usable position, for the map behind the step. Never log or save it. */
    val here: LatLng? get() = lastFix?.point()

    /** Null unless riding with a known, fresh position. 0 means get off. */
    fun stopsToGo(trip: Trip): Int? = lastStopPassed
        ?.takeIf { phase == Phase.RIDE && positionKnown && trip.steps[stepIndex] !is TripStep.RideOther }
        ?.let { trip.steps[stepIndex].stopPoints().lastIndex - it }

    /**
     * Meters along a [TripStep.RideOther]'s path to its exit stop, from the last point passed; null on any other
     * step, or without a fresh position. Those rides have no stop count, so this says when to get ready.
     */
    fun metersToGo(trip: Trip): Double? {
        val ride = trip.steps[stepIndex] as? TripStep.RideOther
        val passed = lastStopPassed?.takeIf { phase == Phase.RIDE && positionKnown }
        return if (ride != null && passed != null) pathMeters(ride.path, from = passed) else null
    }

    /** How much of the ride is done, 0 to 1: by stops passed, or by distance on a ride with a path. 0 off a ride. */
    fun ridden(trip: Trip): Float {
        val step = trip.steps[stepIndex]
        if (step is TripStep.RideOther) return riddenAlong(step.path)
        val lastStop = step.stopPoints().lastIndex
        return lastStopPassed?.takeIf { lastStop > 0 }?.let { it.toFloat() / lastStop } ?: 0f
    }

    private fun riddenAlong(path: List<LatLng>): Float {
        val total = pathMeters(path, from = 0)
        val passed = lastStopPassed
        return if (passed != null && total > 0) (1 - pathMeters(path, from = passed) / total).toFloat() else 0f
    }

    // Keeps positions out of anything that prints the state.
    override fun toString() = "TripProgressState(step=$stepIndex, phase=$phase, passed=$lastStopPassed, " +
        "positionKnown=$positionKnown)"
}

/** A place in the trip; compares in trip order. */
data class Target(val stepIndex: Int, val phase: Phase, val lastStopPassed: Int?) : Comparable<Target> {
    override fun compareTo(other: Target) = compareValuesBy(this, other, { it.stepIndex }, { it.phase }, {
        it.lastStopPassed ?: -1
    })
}

/** Pure trip-following rules: no UI, platform code or I/O. */
object TripProgress {
    fun start(trip: Trip) = startAt(trip, 0)

    /** The state at the start of step [index], for starting a part of the trip again. */
    fun startAt(trip: Trip, index: Int) = trip.entry(index).toState()

    /** The state to pick up a saved trip from, or null if what was saved doesn't fit [trip] (it has changed). */
    fun resume(trip: Trip, stepIndex: Int, phase: Phase, lastStopPassed: Int?): TripProgressState? {
        val step = trip.steps.getOrNull(stepIndex) ?: return null
        val fits = when (step) {
            is TripStep.Walk -> phase == Phase.WALK && lastStopPassed == null
            is TripStep.WaitBus, is TripStep.WaitRail, is TripStep.WaitOther ->
                (phase == Phase.WAIT || phase == Phase.BOARD) && lastStopPassed == null
            is TripStep.RideBus, is TripStep.RideRail, is TripStep.RideOther ->
                phase == Phase.RIDE &&
                    (lastStopPassed == null || lastStopPassed in step.stopPoints().indices)
        }
        return TripProgressState(stepIndex, phase, lastStopPassed).takeIf { fits }
    }

    /**
     * Indexes of the steps that lack a position the engine needs, including a ride with no stop after the
     * boarding one; empty if the trip can be followed.
     */
    fun missingPositions(trip: Trip): List<Int> = trip.steps.indices.filter { i ->
        when (val step = trip.steps[i]) {
            is TripStep.Walk -> step.end == null
            is TripStep.RideBus, is TripStep.RideRail, is TripStep.RideOther ->
                step.stopPoints().let { it.size < 2 || null in it }
            else -> step.stopPoints().any { it == null }
        }
    }

    fun next(trip: Trip, state: TripProgressState, event: TripEvent, thresholds: Thresholds = Thresholds()) =
        when (event) {
            is TripEvent.Tick -> {
                val lastTime = state.lastFix?.timeMillis
                val fresh = lastTime != null && event.timeMillis - lastTime <= thresholds.staleMillis
                if (fresh) state else state.copy(positionKnown = false, candidate = null)
            }
            is TripEvent.Arrivals ->
                if (event.arriving && event.stepIndex == state.stepIndex && state.phase == Phase.WAIT) {
                    state.copy(phase = Phase.BOARD, candidate = null)
                } else {
                    state
                }
            is TripEvent.Position -> onFix(trip, state, event.fix, thresholds)
        }

    private fun onFix(trip: Trip, state: TripProgressState, fix: Fix, t: Thresholds): TripProgressState {
        val last = state.lastFix
        if (fix.accuracyMeters > t.nearStopMeters || (last != null && fix.timeMillis <= last.timeMillis)) {
            return state
        }
        val rules = Rules(trip, state, fix, last?.let { speed(it, fix, t) }, t)
        // After a gap on a ride, the old count isn't shown again until a fix confirms it or two fixes move it on.
        val known = state.positionKnown || state.phase != Phase.RIDE || rules.confirmsCount()
        val moved = state.copy(positionKnown = known, lastFix = fix)
        val proposal = rules.furthest()
        val candidate = state.candidate
        return when {
            proposal == null -> moved.copy(candidate = null)
            // Two fixes in a row must agree; on a ride, trust the smaller count.
            candidate != null && candidate.stepIndex == proposal.stepIndex && candidate.phase == proposal.phase ->
                minOf(candidate, proposal).toState().copy(positionKnown = true, lastFix = fix)
            else -> moved.copy(candidate = proposal)
        }
    }
}

/**
 * Meters per second between two fixes, or null if they came too close together to tell. Movement within the
 * fixes' accuracy is GPS wander, not movement, so it counts as standing still.
 */
private fun speed(from: Fix, to: Fix, t: Thresholds): Double? {
    val millis = to.timeMillis - from.timeMillis
    if (millis < t.minSpeedMillis) return null
    val meters = distanceMetersBetween(from.point(), to.point())
    return if (meters <= maxOf(from.accuracyMeters, to.accuracyMeters)) 0.0 else meters / (millis / MILLIS_PER_SECOND)
}

private class Rules(val trip: Trip, val state: TripProgressState, val fix: Fix, val speed: Double?, val t: Thresholds) {
    private val here = fix.point()
    private val current = Target(state.stepIndex, state.phase, state.lastStopPassed)

    /** The furthest place this fix supports, if it's ahead of the current one (forward only). */
    fun furthest(): Target? = (state.stepIndex until trip.steps.size)
        .mapNotNull { j ->
            when (trip.steps[j]) {
                is TripStep.Walk -> walkDone(j)
                is TripStep.RideBus, is TripStep.RideRail, is TripStep.RideOther -> exited(j) ?: onRide(j)
                // Only arrivals move a wait on (or the ride, once the vehicle pulls away).
                is TripStep.WaitBus, is TripStep.WaitRail, is TripStep.WaitOther -> null
            }
        }
        .maxOrNull()
        ?.takeIf { it > current }

    /** This fix puts the person at the current stop count on the current ride. */
    fun confirmsCount() = onRide(state.stepIndex) == current

    private fun walkDone(j: Int): Target? {
        val end = (trip.steps[j] as TripStep.Walk).end ?: return null
        val radius = if (j == trip.steps.lastIndex) t.arriveMeters else t.walkEndMeters
        return trip.entry(j + 1).takeIf { fix.accuracyMeters <= radius && distanceMetersBetween(here, end) <= radius }
    }

    private fun onRide(j: Int): Target? {
        val stops = trip.steps[j].stopPoints().takeIf { it.size > 1 && null !in it }?.requireNoNulls() ?: return null
        val window = window(j, stops)
        val nearStop = (maxOf(1, window.first)..window.last)
            .lastOrNull { distanceMetersBetween(here, stops[it]) <= t.nearStopMeters }
        // Straight lines between stops.
        val segments = window.first until window.last
        val closest = segments.minByOrNull { segmentDistanceMeters(here, stops[it], stops[it + 1]) }
        val onSegment = closest?.takeIf { segmentDistanceMeters(here, stops[it], stops[it + 1]) <= t.nearStopMeters }
        val passed = listOfNotNull(nearStop, onSegment).maxOrNull() ?: caughtUp(j, stops, window)
        val moving = (speed ?: 0.0) > t.vehicleSpeedMps
        return when {
            passed == null -> null
            stillAtStartOfLine(j, stops[0]) -> null
            // Still at the boarding stop: that's the wait until the vehicle pulls away.
            passed == 0 && !(moving && distanceMetersBetween(here, stops[0]) > t.leftStopMeters) -> null
            // Only a moving vehicle counts as boarding, since a walk can pass the route's stops.
            state.stepIndex < j && !moving -> null
            else -> Target(j, Phase.RIDE, passed)
        }
    }

    /**
     * A line's points are close together, so the boarding-stop check can't see the platform: before the ride has
     * started, still within 75 m of where it starts is still waiting.
     */
    private fun stillAtStartOfLine(j: Int, start: LatLng): Boolean {
        val boarding = state.stepIndex < j || state.phase != Phase.RIDE
        return trip.steps[j] is TripStep.RideOther && boarding && distanceMetersBetween(here, start) <= t.leftStopMeters
    }

    /**
     * The points of ride [j] this fix may match. A WMATA ride has a few stops, all of them. A [TripStep.RideOther]
     * is a dense line that can loop or come back near itself, so only a stretch ahead counts: on the current ride,
     * [Thresholds.pathAheadMeters] past the last point passed; on a later ride, its first stretch only.
     */
    private fun window(j: Int, points: List<LatLng>): IntRange {
        if (trip.steps[j] !is TripStep.RideOther) return points.indices
        val from = if (j == state.stepIndex && state.phase == Phase.RIDE) state.lastStopPassed ?: 0 else 0
        // After a gap (a tunnel, no signal) the vehicle may be well along: as far as it could have gone since.
        val elapsedSeconds = state.lastFix?.let { (fix.timeMillis - it.timeMillis) / MILLIS_PER_SECOND } ?: 0.0
        val ahead = if (state.positionKnown) {
            maxOf(
                t.pathAheadMeters,
                elapsedSeconds * t.fastestVehicleMps,
            )
        } else {
            Double.MAX_VALUE
        }
        // A position proposed by the last fix (waiting for a second to agree) is in reach too, with room past it.
        val pending = state.candidate?.takeIf { it.stepIndex == j }?.lastStopPassed ?: from
        return from..maxOf(reach(points, from, ahead), reach(points, pending, t.pathAheadMeters))
    }

    /**
     * On a ride followed along a line, already riding, with nothing in the window: after a long gap (a tunnel) the
     * vehicle may be further on. The first point ahead near the fix, not the furthest, so a route that comes back
     * near itself can't jump to its far side; a second fix still has to agree.
     */
    private fun caughtUp(j: Int, points: List<LatLng>, window: IntRange): Int? {
        val riding = trip.steps[j] is TripStep.RideOther && j == state.stepIndex && state.phase == Phase.RIDE
        if (!riding) return null
        return (window.last until points.lastIndex).firstOrNull {
            segmentDistanceMeters(here, points[it], points[it + 1]) <= t.nearStopMeters
        }
    }

    /** The last point within [meters] along [points] from [from]. */
    private fun reach(points: List<LatLng>, from: Int, meters: Double): Int {
        var along = 0.0
        var to = from
        while (to < points.lastIndex && along <= meters) {
            along += distanceMetersBetween(points[to], points[to + 1])
            to++
        }
        return to
    }

    /** At the exit stop with 0 to go, then slowed to walking speed there, or walking away from it. */
    private fun exited(j: Int): Target? {
        val exit = trip.steps[j].stopPoints().last() ?: return null
        val step = trip.steps[j]
        val atZero = current == Target(j, Phase.RIDE, step.stopPoints().lastIndex) ||
            // Along a line, "Get off now" shows within getOffMeters, so that's the stop too.
            (
                step is TripStep.RideOther &&
                    current.stepIndex == j &&
                    current.phase == Phase.RIDE &&
                    pathMeters(step.path, from = current.lastStopPassed ?: 0) <= t.getOffMeters
                )
        val walking = speed != null && speed < t.walkingSpeedMps
        val d = distanceMetersBetween(here, exit)
        // A long platform's far end can be 75 m from the stop's point.
        val nearExit = d <= (if (step is TripStep.RideOther) t.leftStopMeters else t.nearStopMeters)
        return trip.entry(j + 1).takeIf { atZero && walking && (nearExit || d > t.leftStopMeters) }
    }
}

private fun Trip.entry(index: Int): Target = when (val step = steps.getOrNull(index)) {
    null -> Target(steps.lastIndex, Phase.ARRIVED, null)
    is TripStep.Walk -> Target(index, Phase.WALK, null)
    is TripStep.WaitBus, is TripStep.WaitRail, is TripStep.WaitOther -> Target(index, Phase.WAIT, null)
    is TripStep.RideBus, is TripStep.RideRail, is TripStep.RideOther -> Target(index, Phase.RIDE, null)
}

private fun Target.toState() = TripProgressState(stepIndex, phase, lastStopPassed)

/**
 * A wait step's stop, a ride's stops in order; empty for a walk. A [TripStep.RideOther] has its path's points
 * instead, so "stops passed" there are points along the line.
 */
private fun TripStep.stopPoints(): List<LatLng?> = when (this) {
    is TripStep.Walk -> emptyList()
    is TripStep.WaitBus -> listOf(stop.position)
    is TripStep.WaitRail -> listOf(station.position)
    is TripStep.WaitOther -> listOf(stop.position)
    is TripStep.RideBus -> stops.map { it.position }
    is TripStep.RideRail -> stops.map { it.position }
    is TripStep.RideOther -> path
}

/** Meters along [path] from point [from] to its end. */
private fun pathMeters(path: List<LatLng>, from: Int): Double =
    (from.coerceAtLeast(0) until path.lastIndex).sumOf { distanceMetersBetween(path[it], path[it + 1]) }

private fun Fix.point() = LatLng(lat, lng)
