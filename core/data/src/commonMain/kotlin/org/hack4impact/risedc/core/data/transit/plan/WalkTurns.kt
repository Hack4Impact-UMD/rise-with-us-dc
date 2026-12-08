package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.transit.bearingDegrees
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import kotlin.math.abs

/** One stretch of a walk, from a turn (or the start) to the next turn (or the end). [turn] is signed (left < 0). */
internal data class WalkPart(
    val maneuver: Maneuver,
    val meters: Double,
    val end: LatLng,
    val street: String?,
    val turn: Double = 0.0,
)

/** A named street along path points [from] to [to] (inclusive), from one of Transitous's steps. */
internal data class StreetSpan(val from: Int, val to: Int, val name: String)

private const val FULL_TURN = 360.0
private const val HALF_TURN = 180.0

/** How far ahead and behind a point its direction is measured, so a kerb's wiggle isn't a turn. */
private const val LOOK_METERS = 15.0

/** Points closer than this are the same point (Transitous repeats each step's first point). */
private const val SAME_POINT_METERS = 0.5

/** A change of heading smaller than this is going straight on. */
private const val TURN_DEGREES = 40.0

/** Parts shorter than this are joined to the next one: a jog across a street isn't worth its own step. */
private const val MIN_PART_METERS = 25.0
private const val SLIGHT_DEGREES = 60.0
private const val SHARP_DEGREES = 135.0
private const val UTURN_DEGREES = 160.0

/**
 * Splits a walk along [path] into parts at its turns: Transitous gives no turn instructions, so they come from the
 * path's shape. The first part starts with DEPART. A part takes the name of the street it runs along most, from
 * [streets].
 */
internal fun walkParts(path: List<LatLng>, streets: List<StreetSpan> = emptyList()): List<WalkPart> {
    if (path.size < 2) return listOfNotNull(path.lastOrNull()?.let { WalkPart(Maneuver.DEPART, 0.0, it, null) })
    val along = path.runningFoldIndexed(0.0) { i, acc, _ ->
        if (i == 0) acc else acc + distanceMetersBetween(path[i - 1], path[i])
    }.drop(1)
    val turns = mutableListOf<Pair<Int, Double>>()
    var i = 1
    while (i < path.lastIndex) {
        if (abs(turnAt(path, along, i)) >= TURN_DEGREES) {
            // The corner is the sharpest point near where the turn starts to show.
            val corner = (i until path.lastIndex).takeWhile { along[it] - along[i] <= LOOK_METERS }
                .maxBy { abs(turnAt(path, along, it)) }
            turns += corner to turnAt(path, along, corner)
            // Past the turn before looking for the next one.
            i = corner
            while (i < path.lastIndex && along[i] - along[corner] < LOOK_METERS) i++
        } else {
            i++
        }
    }
    val cuts = listOf(0) + turns.map { it.first } + path.lastIndex
    val parts = cuts.zipWithNext().mapIndexed { k, (a, b) ->
        val turn = if (k == 0) 0.0 else turns[k - 1].second
        val maneuver = if (k == 0) Maneuver.DEPART else maneuverFor(turn)
        WalkPart(maneuver, along[b] - along[a], path[b], streetAlong(streets, a, b), turn)
    }
    return joinShort(parts)
}

/** The change of heading at point [i], measured over [LOOK_METERS] either side; 0 where there's no direction. */
private fun turnAt(path: List<LatLng>, along: List<Double>, i: Int): Double {
    val back = pointBack(path, along, i)
    val ahead = pointAhead(path, along, i)
    val noDirection = distanceMetersBetween(back, path[i]) < SAME_POINT_METERS ||
        distanceMetersBetween(path[i], ahead) < SAME_POINT_METERS
    return if (noDirection) 0.0 else signedTurn(bearingDegrees(back, path[i]), bearingDegrees(path[i], ahead))
}

private fun pointBack(path: List<LatLng>, along: List<Double>, i: Int): LatLng =
    path[(i downTo 0).firstOrNull { along[i] - along[it] >= LOOK_METERS } ?: 0]

private fun pointAhead(path: List<LatLng>, along: List<Double>, i: Int): LatLng =
    path[(i..path.lastIndex).firstOrNull { along[it] - along[i] >= LOOK_METERS } ?: path.lastIndex]

/** -180 to 180: negative is to the left. */
private fun signedTurn(from: Double, to: Double): Double =
    ((to - from) % FULL_TURN + FULL_TURN + HALF_TURN) % FULL_TURN - HALF_TURN

internal fun maneuverFor(change: Double): Maneuver {
    val size = abs(change)
    val left = change < 0
    return when {
        size >= UTURN_DEGREES -> if (left) Maneuver.UTURN_LEFT else Maneuver.UTURN_RIGHT
        size >= SHARP_DEGREES -> if (left) Maneuver.TURN_SHARP_LEFT else Maneuver.TURN_SHARP_RIGHT
        size >= SLIGHT_DEGREES -> if (left) Maneuver.TURN_LEFT else Maneuver.TURN_RIGHT
        else -> if (left) Maneuver.TURN_SLIGHT_LEFT else Maneuver.TURN_SLIGHT_RIGHT
    }
}

/** The street covering most of points [from] to [to]. */
private fun streetAlong(streets: List<StreetSpan>, from: Int, to: Int): String? =
    streets.filter { it.name.isNotBlank() }
        .map { it.name to (minOf(it.to, to) - maxOf(it.from, from)) }
        .filter { it.second > 0 }
        .groupBy({ it.first }, { it.second })
        .maxByOrNull { (_, overlaps) -> overlaps.sum() }?.key

/**
 * Short parts are joined, so a jog across a street isn't its own step. A short part extends the one before it, and
 * its turn is added to the next part's: a jog left and back right is no turn at all, so that next part joins too.
 * A short first part joins the next and stays the start.
 */
private fun joinShort(parts: List<WalkPart>): List<WalkPart> {
    val joined = mutableListOf<WalkPart>()
    var carriedTurn = 0.0
    for (raw in parts) {
        val part = if (carriedTurn !=
            0.0
        ) {
            raw.copy(turn = raw.turn + carriedTurn).let { it.copy(maneuver = maneuverFor(it.turn)) }
        } else {
            raw
        }
        carriedTurn = 0.0
        val last = joined.lastOrNull()
        when {
            last != null && last.meters < MIN_PART_METERS && joined.size == 1 -> joined[0] = part.copy(
                maneuver = Maneuver.DEPART,
                meters = last.meters + part.meters,
                street = part.street ?: last.street,
                turn = 0.0,
            )
            last != null && (part.meters < MIN_PART_METERS || abs(part.turn) < TURN_DEGREES) -> {
                joined[joined.lastIndex] =
                    last.copy(meters = last.meters + part.meters, end = part.end, street = last.street ?: part.street)
                if (part.meters < MIN_PART_METERS) carriedTurn = part.turn
            }
            else -> joined += part
        }
    }
    return joined
}
