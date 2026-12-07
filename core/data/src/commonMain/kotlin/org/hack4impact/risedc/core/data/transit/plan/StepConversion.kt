package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.Maneuver
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.Instant

/**
 * Meters in one walking block. DC's blocks run from about 100 m to 180 m; 140 m matches the practice trip's
 * hand-made estimates (173 m is 1 block, 278 m is 2). A starting value: change it after real walks.
 */
internal const val METERS_PER_BLOCK = 140.0

private const val SECONDS_PER_MINUTE = 60.0

/**
 * Google Routes' `maneuver` as our [Maneuver]. Google's walking turns share our names; anything else (ramps,
 * forks, roundabouts, NAME_CHANGE, a value Google adds later, or none) is [Maneuver.UNKNOWN].
 */
internal fun maneuverOf(google: String?): Maneuver =
    Maneuver.entries.firstOrNull { it != Maneuver.UNKNOWN && it.name == google } ?: Maneuver.UNKNOWN

/** Blocks for a walk of [meters], rounded to the nearest block. A very short walk is 0 blocks. */
internal fun blocksFor(meters: Int): Int = (meters.coerceAtLeast(0) / METERS_PER_BLOCK).roundToInt()

/** Whole minutes for [seconds], rounded up so a step never promises less time than it takes; never negative. */
internal fun minutesFor(seconds: Double): Int = ceil(seconds.coerceAtLeast(0.0) / SECONDS_PER_MINUTE).toInt()

/** A Routes duration ("123s", "12.5s") in seconds, or null if it isn't one. Routes leaves out zero durations. */
internal fun secondsOf(duration: String?): Double? =
    if (duration == null) 0.0 else duration.removeSuffix("s").toDoubleOrNull()?.takeIf { it.isFinite() }

private val ONTO = Regex("""\bonto\s+""")
private val ON = Regex("""\bon\s+""")

// What can follow a street name in Google's walking instructions: "toward ...", ", then ...", "for 200 m".
private val AFTER_STREET = Regex("""\s+(toward|towards|for)\s+.*$|,.*$|\.$""")

/**
 * The street in a Google walking instruction, copied exactly, when the instruction names exactly one: the
 * words after "onto" ("Turn right onto 7th St SE"), or after "on" if there is no "onto" ("Head east on
 * Pennsylvania Ave NW toward 13th St NW"). Anything else ("Walk to Eastern Market", "Take the stairs", two
 * "on"s) is null rather than a guess. Only the first line is read: Google adds notes like "Destination will
 * be on the left" on the next one.
 */
internal fun streetFrom(instruction: String?): String? {
    val line = instruction?.lineSequence()?.firstOrNull()?.trim().orEmpty()
    val onto = ONTO.findAll(line).toList()
    val on = ON.findAll(line).toList()
    val match = when {
        onto.size == 1 -> onto.single()
        onto.isEmpty() && on.size == 1 -> on.single()
        else -> return null
    }
    return line.substring(match.range.last + 1).replace(AFTER_STREET, "").trim().takeIf { it.isNotEmpty() }
}

/**
 * Seconds to wait at the stop before each ride, by index in [steps]; a ride is left out when Google didn't give
 * what's needed. A transfer's wait is the next departure minus the last arrival and the walk between. The first
 * ride's wait is the rest of the route's [routeDuration] that no step or transfer accounts for.
 */
internal fun waitSeconds(routeDuration: String?, steps: List<ApiStep>): Map<Int, Double> {
    val rides = steps.indices.filter { steps[it].travelMode == "TRANSIT" }
    if (rides.isEmpty()) return emptyMap()
    val waits = mutableMapOf<Int, Double>()
    rides.zipWithNext { before, after ->
        val arrived = instantOf(steps[before].transitDetails?.stopDetails?.arrivalTime)
        val leaves = instantOf(steps[after].transitDetails?.stopDetails?.departureTime)
        val walks = (before + 1 until after).map { secondsOf(steps[it].staticDuration) }
        if (arrived != null && leaves != null && null !in walks) {
            waits[after] = ((leaves - arrived).inWholeMilliseconds / MILLIS_PER_SECOND - walks.sumOf { it ?: 0.0 })
                .coerceAtLeast(0.0)
        }
    }
    val total = routeDuration?.let(::secondsOf)
    val stepTimes = steps.map { secondsOf(it.staticDuration) }
    if (total != null && null !in stepTimes && waits.size == rides.size - 1) {
        waits[rides.first()] = (total - stepTimes.sumOf { it ?: 0.0 } - waits.values.sum()).coerceAtLeast(0.0)
    }
    return waits
}

private const val MILLIS_PER_SECOND = 1000.0

@Suppress("SwallowedException") // A time we can't read is a wait we don't show.
private fun instantOf(text: String?): Instant? = text?.let {
    try {
        Instant.parse(it)
    } catch (e: IllegalArgumentException) {
        null
    }
}
