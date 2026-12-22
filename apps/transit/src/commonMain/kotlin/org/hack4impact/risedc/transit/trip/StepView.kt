package org.hack4impact.risedc.transit.trip

import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.model.Vehicle
import org.hack4impact.risedc.core.data.model.instruction
import org.hack4impact.risedc.core.data.transit.Arrival
import org.hack4impact.risedc.core.data.transit.ArrivalStatus
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.core.data.transit.progress.TripProgressState

private const val METERS_PER_MILE = 1609.344
private const val GET_READY_STOPS = 2
private const val TENTHS = 10

// Fixed ring fractions for walk and wait; they don't measure progress.
private const val WALK_RING = 0.8f
private const val WAIT_RING = 0.5f

/** The icon beside the heading. */
enum class StepIcon { WALK, BUS_STOP, BUS, TRAIN }

sealed interface StepCircle {
    data class Arrow(val maneuver: Maneuver) : StepCircle
    data object Waiting : StepCircle
    data object Boarding : StepCircle

    /** On a ride; the count, when known, is in the caption. */
    data object Riding : StepCircle
}

/** The circle's color. */
enum class StepTone { NEUTRAL, WAIT, RIDING, GET_READY, GO }

/** The picture before the line. */
enum class LineIcon { LOOK, TURN_LEFT, TURN_RIGHT }

/** The part of the line shown as a tag, drawn by what it names. */
sealed interface LineTag {
    val text: String

    data class Street(override val text: String) : LineTag

    data class Stop(override val text: String) : LineTag

    /** A bus route, or a line WMATA doesn't run, exactly as the agency writes it. */
    data class BusRoute(override val text: String) : LineTag

    data class Rail(val line: RailLine) : LineTag {
        override val text get() = line.displayName
    }
}

/** Everything a step screen shows, worked out from the trip and the engine's state. */
data class StepView(
    val heading: String,
    val icon: StepIcon,
    /** The whole sentence; [tag] is a part of it. */
    val line: String,
    val tag: LineTag?,
    val circle: StepCircle,
    val tone: StepTone = StepTone.NEUTRAL,
    /** How much of the circle's ring is drawn, 0 to 1: the stops passed on a ride, fixed otherwise. */
    val ring: Float = 1f,
    val lineIcon: LineIcon? = null,
    /** True when there is no recent usable position, so no guess is shown. */
    val findingPosition: Boolean = false,
    /** Text under the circle: walk minutes, or when the bus or train comes. */
    val caption: String? = null,
    /** What Listen reads. */
    val spoken: String = "$heading. $line",
)

fun stepView(trip: Trip, progress: TripProgressState, nextArrival: Arrival? = null): StepView {
    // A wait moves on by arrivals, so a missing position there isn't worth a message.
    val waiting = progress.phase == Phase.WAIT || progress.phase == Phase.BOARD
    val finding = !progress.positionKnown && !waiting
    return when (val step = trip.steps[progress.stepIndex]) {
        is TripStep.Walk -> walkView(step, trip.steps.drop(progress.stepIndex + 1).firstOrNull { it !is TripStep.Walk })
        is TripStep.WaitBus -> waitView(
            progress.phase,
            "Bus",
            StepIcon.BUS_STOP,
            "Look for Bus ${step.route}",
            LineTag.BusRoute(step.route),
            nextArrival,
        )
        is TripStep.WaitRail -> waitView(
            progress.phase,
            "Train",
            StepIcon.TRAIN,
            // The arriving train's own destination, which its sign shows: it may end somewhere other than the planned
            // one and still reach the exit.
            "Look for the ${step.line.displayName} train to " +
                nextArrival?.destination.orEmpty().ifBlank { step.toward.name },
            LineTag.Rail(step.line),
            nextArrival,
        )
        is TripStep.RideBus -> rideView(
            progress.stopsToGo(trip),
            progress.ridden(trip),
            "bus",
            StepIcon.BUS,
            step.exitAt.name,
        )
        is TripStep.RideRail -> rideView(
            progress.stopsToGo(trip),
            progress.ridden(trip),
            "train",
            StepIcon.TRAIN,
            step.exitAt.name,
        )
        is TripStep.WaitOther -> otherWaitView(progress.phase, step)
        is TripStep.RideOther -> otherRideView(progress, trip, step)
    }.copy(findingPosition = finding)
}

/** The heading names where the walk leads: the next step that isn't a walk, or the destination. */
private fun walkView(step: TripStep.Walk, leadsTo: TripStep?): StepView {
    val heading = when (leadsTo) {
        is TripStep.WaitBus -> "Walk to Bus Stop"
        is TripStep.WaitRail -> "Walk to Station"
        is TripStep.WaitOther -> if (leadsTo.vehicle == Vehicle.BUS) "Walk to Bus Stop" else "Walk to Station"
        null -> "Walk to Your Destination"
        else -> "Walk"
    }
    val line = step.instruction().ifEmpty { "Keep going" }
    // UNKNOWN leaves the street out of the sentence, so there is no tag then.
    val tag = step.street?.takeIf { it.isNotBlank() && it in line }?.let(LineTag::Street)
    val lineIcon = when (step.maneuver) {
        Maneuver.TURN_LEFT, Maneuver.TURN_SLIGHT_LEFT, Maneuver.TURN_SHARP_LEFT, Maneuver.UTURN_LEFT ->
            LineIcon.TURN_LEFT
        Maneuver.TURN_RIGHT, Maneuver.TURN_SLIGHT_RIGHT, Maneuver.TURN_SHARP_RIGHT, Maneuver.UTURN_RIGHT ->
            LineIcon.TURN_RIGHT
        Maneuver.DEPART, Maneuver.STRAIGHT, Maneuver.UNKNOWN -> null
    }
    val caption = step.minutes?.let { count(it, "minute") }
    return StepView(
        heading,
        StepIcon.WALK,
        line,
        tag,
        StepCircle.Arrow(step.maneuver),
        ring = WALK_RING,
        lineIcon = lineIcon,
        caption = caption,
    )
}

internal fun waitView(phase: Phase, vehicle: String, icon: StepIcon, line: String, tag: LineTag, next: Arrival?) =
    if (phase == Phase.BOARD) {
        StepView("Get On $vehicle", icon, line, tag, StepCircle.Boarding, StepTone.GO, lineIcon = LineIcon.LOOK)
    } else {
        StepView(
            "Wait for $vehicle",
            icon,
            line,
            tag,
            StepCircle.Waiting,
            StepTone.WAIT,
            ring = WAIT_RING,
            lineIcon = LineIcon.LOOK,
        )
    }.let { view ->
        val arrival = when (next?.status) {
            ArrivalStatus.BOARDING -> "Boarding now"
            ArrivalStatus.ARRIVING -> "Arriving now"
            // On Get on, a later bus's minutes would contradict the heading.
            ArrivalStatus.MINUTES if phase == Phase.WAIT -> "Comes in ${count(next.minutes, "minute")}"
            else -> null
        }
        arrival?.let { view.copy(caption = it, spoken = "${view.spoken}. $it.") } ?: view
    }

internal fun rideView(stopsToGo: Int?, ring: Float, vehicle: String, icon: StepIcon, exit: String): StepView {
    val line = "Get off at $exit"
    val ride = StepView(
        "Stay on the $vehicle",
        icon,
        line,
        LineTag.Stop(exit),
        StepCircle.Riding,
        StepTone.RIDING,
        ring = ring,
        lineIcon = LineIcon.LOOK,
    )
    return when {
        stopsToGo == null -> ride
        stopsToGo == 0 -> ride.copy(
            heading = "Get off now",
            tone = StepTone.GO,
            caption = "${count(0, "stop")} to go",
            spoken = "Get off now. This is $exit.",
        )
        else -> {
            val heading = if (stopsToGo <= GET_READY_STOPS) "Get ready" else ride.heading
            ride.copy(
                heading = heading,
                tone = if (stopsToGo <= GET_READY_STOPS) StepTone.GET_READY else StepTone.RIDING,
                caption = "${count(stopsToGo, "stop")} to go",
                spoken = "$heading. ${count(stopsToGo, "stop")} to go. $line.",
            )
        }
    }
}

/** "1 stop", "8 stops", "2 minutes". */
private fun count(n: Int, unit: String) = if (n == 1) "1 $unit" else "$n ${unit}s"

val RailLine.displayName
    get() = when (this) {
        RailLine.RD -> "Red Line"
        RailLine.BL -> "Blue Line"
        RailLine.OR -> "Orange Line"
        RailLine.SV -> "Silver Line"
        RailLine.GR -> "Green Line"
        RailLine.YL -> "Yellow Line"
    }

enum class LegKind(val words: String) { WALK("walking"), BUS("on the bus"), TRAIN("on the train") }

/** Consecutive walks, or a wait and its ride. [steps] are indexes into the trip. */
data class Leg(val kind: LegKind, val steps: IntRange)

fun Trip.legs(): List<Leg> {
    val legs = mutableListOf<Leg>()
    steps.forEachIndexed { i, step ->
        val kind = when (step) {
            is TripStep.Walk -> LegKind.WALK
            is TripStep.WaitBus, is TripStep.RideBus -> LegKind.BUS
            is TripStep.WaitRail, is TripStep.RideRail -> LegKind.TRAIN
            is TripStep.WaitOther -> if (step.vehicle == Vehicle.BUS) LegKind.BUS else LegKind.TRAIN
            is TripStep.RideOther -> if (step.vehicle == Vehicle.BUS) LegKind.BUS else LegKind.TRAIN
        }
        val last = legs.lastOrNull()
        // A wait starts a new transit leg; its ride joins it; walks join walks.
        val isWait = step is TripStep.WaitBus || step is TripStep.WaitRail || step is TripStep.WaitOther
        val joins = last != null && last.kind == kind && !isWait
        if (joins) legs[legs.lastIndex] = last.copy(steps = last.steps.first..i) else legs += Leg(kind, i..i)
    }
    return legs
}

/** The first step of the leg that [stepIndex] is in: where "Start this part again" goes back to. */
fun Trip.partStart(stepIndex: Int): Int = legs().first { stepIndex in it.steps }.steps.first

/** How much of [leg] is done, from 0 to 1. A ride fills stop by stop. */
fun Leg.filled(trip: Trip, progress: TripProgressState): Float = when {
    progress.phase == Phase.ARRIVED || progress.stepIndex > steps.last -> 1f
    progress.stepIndex < steps.first -> 0f
    else -> (progress.stepIndex - steps.first + progress.ridden(trip)) / (steps.last - steps.first + 1)
}

/** Screen reader text, such as "Part 2 of 3, on the bus". */
fun progressDescription(legs: List<Leg>, progress: TripProgressState): String {
    val current = legs.indexOfFirst { progress.stepIndex in it.steps }
    return "Part ${current + 1} of ${legs.size}, ${legs[current].kind.words}"
}

/** "20 min (1.2 mi)" left from the current step on, or null if any step lacks a time. */
fun timeLeft(trip: Trip, stepIndex: Int): String? {
    val rest = trip.steps.drop(stepIndex)
    if (rest.any { it.minutes == null }) return null
    val distance = if (rest.all { it.meters != null }) " (${miles(rest.sumOf { it.meters ?: 0 })} mi)" else ""
    return "${rest.sumOf { it.minutes ?: 0 }} min$distance"
}

/** Miles to one decimal place, rounded down. */
private fun miles(meters: Int): String {
    val tenths = (meters / METERS_PER_MILE * TENTHS).toInt()
    return "${tenths / TENTHS}.${tenths % TENTHS}"
}
