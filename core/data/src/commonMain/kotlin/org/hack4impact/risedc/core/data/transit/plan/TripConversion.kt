package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.model.TransitStop
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.model.Vehicle
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.Instant

internal const val METERS_PER_BLOCK = 140.0

/** Blocks for [meters], rounded: 140 m a block, which matched the practice trip's estimates. One constant to tune. */
internal fun blocksFor(meters: Int): Int = (meters.coerceAtLeast(0) / METERS_PER_BLOCK).roundToInt()

/**
 * Turns one Transitous itinerary into trip steps:
 * - a walk into one [TripStep.Walk] per stretch between turns ([walkParts]);
 * - a WMATA train into WaitRail and RideRail, by WMATA's platform codes (in Transitous's stop ids) and the line;
 * - a WMATA bus into WaitBus and RideBus, with WMATA's stop numbers (Transitous's stop codes) for arrivals;
 * - another agency's bus into WaitOther (the timetable's time, no live arrivals) and RideBus, stop by stop;
 * - another agency's train or streetcar into WaitOther and RideOther, followed along its line.
 * Anything else (on-demand rides, rentals) is [Reason.CantFollow].
 */
internal class TripConversion(stations: List<Station>, private val now: Instant) {
    private val byCode = stations.associateBy { it.code }

    fun steps(itinerary: MotisItinerary): List<TripStep> {
        val start = instant(itinerary.startTime)
        // Time before the first leg (a later start than now) is spent at the first stop.
        var spare = maxOf(0.0, (start - now).inWholeSeconds.toDouble())
        var previousEnd = start
        return itinerary.legs.flatMap { leg ->
            val legStart = instant(leg.startTime)
            val waitSeconds = (legStart - previousEnd).inWholeSeconds.toDouble().coerceAtLeast(0.0)
            previousEnd = instant(leg.endTime)
            if (leg.mode == WALK) {
                walk(leg)
            } else {
                ride(leg, waitSeconds + spare).also { spare = 0.0 }
            }
        }
    }

    private fun walk(leg: MotisLeg): List<TripStep.Walk> {
        val geometry = leg.legGeometry?.decode()?.takeIf { it.size >= 2 }
        val path = geometry ?: listOf(leg.from.position, leg.to.position)
        // Transitous's leg line is its steps' lines one after another, each with its own first point, so a step's
        // points start where the previous step's end. (Checked on the live answers: the counts add up.)
        var at = 0
        val streets = if (geometry == null) {
            emptyList()
        } else {
            leg.steps.map { step ->
                val size = step.polyline?.decode()?.size ?: 0
                StreetSpan(at, at + size - 1, step.streetName).also { at += size }
            }
        }
        val parts = walkParts(path, streets)
        val total = parts.sumOf { it.meters }
        return parts.map { part ->
            val meters = part.meters.roundToInt()
            TripStep.Walk(
                maneuver = part.maneuver,
                blocks = blocksFor(meters),
                street = part.street,
                // The last part ends where the walk does (the stop, or the place), not at a path point near it.
                end = if (part == parts.last()) leg.to.position else part.end,
                // A walk with no length (a transfer inside a station) still takes its time.
                minutes = minutesFor(if (total > 0) leg.duration * part.meters / total else leg.duration.toDouble()),
                meters = meters,
            )
        }
    }

    private fun ride(leg: MotisLeg, waitSeconds: Double): List<TripStep> {
        val minutes = minutesFor(leg.duration.toDouble())
        val meters = (leg.distance ?: pathMeters(leg)).coerceAtLeast(0.0).roundToInt()
        val wait = minutesFor(waitSeconds)
        return when {
            leg.isWmata() && leg.mode in RAIL_MODES -> wmataRail(leg, wait, minutes, meters)
            // WMATA's arrivals need its stop numbers; without them it's followed like another agency's bus.
            leg.isWmata() && leg.mode in BUS_MODES && leg.allStops().all { !it.stopCode.isNullOrBlank() } -> {
                val stops = leg.allStops().map { it.busStop(wmata = true) }
                listOf(
                    TripStep.WaitBus(
                        stops.first(),
                        leg.line(),
                        headsign = leg.headsign?.takeIf { it.isNotBlank() },
                        minutes = wait,
                        meters = 0,
                    ),
                    TripStep.RideBus(stops, stops.last(), minutes = minutes, meters = meters),
                )
            }
            leg.mode in BUS_MODES || leg.mode in OTHER_TRANSIT_MODES -> other(leg, wait, minutes, meters)
            else -> throw PlanFailure(Reason.CantFollow)
        }
    }

    private fun wmataRail(leg: MotisLeg, wait: Int, minutes: Int, meters: Int): List<TripStep> {
        val line = railLine(leg) ?: throw PlanFailure(Reason.CantFollow)
        val stops = (listOf(leg.from) + leg.intermediateStops + leg.to).map { station(it) }
        // The train's last stop is where it's heading ("toward"), which may be before the end of the line; if it isn't
        // one of WMATA's stations as we know them, the exit station still says which way.
        val toward = leg.tripTo?.let { stationOrNull(it) } ?: stops.last()
        return listOf(
            TripStep.WaitRail(stops.first(), line, toward, minutes = wait, meters = 0),
            TripStep.RideRail(stops, stops.last(), minutes = minutes, meters = meters),
        )
    }

    private fun other(leg: MotisLeg, wait: Int, minutes: Int, meters: Int): List<TripStep> {
        val vehicle = if (leg.mode in BUS_MODES) Vehicle.BUS else Vehicle.TRAIN
        // Both stops need a name: the screens say "Wait at" and "Get off at" them.
        if (leg.from.name.isBlank() || leg.to.name.isBlank()) throw PlanFailure(Reason.CantFollow)
        val board = TransitStop(leg.from.name, leg.from.position)
        val waitStep = TripStep.WaitOther(
            board,
            leg.line(),
            vehicle,
            headsign = leg.headsign,
            agency = leg.agencyName,
            departsAtMillis = instant(leg.startTime).toEpochMilliseconds(),
            minutes = wait,
            meters = 0,
        )
        val ride = if (vehicle == Vehicle.BUS) {
            val stops = leg.allStops().map { it.busStop(wmata = false) }
            TripStep.RideBus(stops, stops.last(), minutes = minutes, meters = meters)
        } else {
            val exit = TransitStop(leg.to.name, leg.to.position)
            TripStep.RideOther(board, exit, ridePath(leg), vehicle, leg.intermediateStops.size + 1, minutes, meters)
        }
        return listOf(waitStep, ride)
    }

    private fun station(place: MotisPlace): Station = stationOrNull(place) ?: throw PlanFailure(Reason.CantFollow)

    private fun stationOrNull(place: MotisPlace): Station? =
        place.stopId?.let { PLATFORM.find(it)?.groupValues?.get(1) }?.let { byCode[it] }

    private fun MotisLeg.line(): String = listOfNotNull(routeShortName, routeLongName).firstOrNull { it.isNotBlank() }
        ?: throw PlanFailure(Reason.CantFollow)

    private fun MotisPlace.busStop(wmata: Boolean): BusStop {
        // WMATA's arrivals know a stop by its number, which Transitous gives as the stop code.
        val id =
            (if (wmata) stopCode else null)?.takeIf { it.isNotBlank() } ?: stopId
                ?: throw PlanFailure(Reason.CantFollow)
        return BusStop(id, name, lat, lon)
    }

    private fun railLine(leg: MotisLeg): RailLine? = leg.routeId?.substringAfterLast('_')?.let { LINE_NAMES[it] }
        ?: leg.routeShortName?.let { LINE_LETTERS[it.trim().uppercase()] }

    private companion object {
        const val WALK = "WALK"

        /** "us-dc-WMATA-rail_PF_C01_C": WMATA's platform code, C01. */
        val PLATFORM = Regex("""_PF_([A-Z]\d\d)_""")
        val RAIL_MODES = setOf("SUBWAY", "METRO")
        val BUS_MODES = setOf("BUS", "COACH")
        val OTHER_TRANSIT_MODES = setOf("TRAM", "RAIL", "REGIONAL_RAIL", "REGIONAL_FAST_RAIL", "SUBURBAN", "FERRY")

        /** Transitous's route ids end in the line ("us-dc-WMATA-rail_ORANGE"); its short names are letters. */
        val LINE_NAMES = mapOf(
            "RED" to RailLine.RD,
            "BLUE" to RailLine.BL,
            "ORANGE" to RailLine.OR,
            "SILVER" to RailLine.SV,
            "GREEN" to RailLine.GR,
            "YELLOW" to RailLine.YL,
        )
        val LINE_LETTERS = mapOf(
            "R" to RailLine.RD,
            "B" to RailLine.BL,
            "O" to RailLine.OR,
            "S" to RailLine.SV,
            "G" to RailLine.GR,
            "Y" to RailLine.YL,
        )
    }
}

private const val PATH_STEP_METERS = 5.0
private const val PATH_GAP_METERS = 25.0

/** [points] without near-duplicates and with no gap over 25 m, so progress along it is measured finely. */
internal fun densify(points: List<LatLng>): List<LatLng> {
    val kept = mutableListOf(points.first())
    for (point in points.drop(1)) {
        val last = kept.last()
        val gap = distanceMetersBetween(last, point)
        if (gap < PATH_STEP_METERS && point != points.last()) continue
        val parts = ceil(gap / PATH_GAP_METERS).toInt()
        for (k in 1 until parts) {
            val f = k.toDouble() / parts
            kept += LatLng(last.lat + (point.lat - last.lat) * f, last.lng + (point.lng - last.lng) * f)
        }
        kept += point
    }
    return if (kept.size >= 2) kept else listOf(points.first(), points.last())
}

/** The line a train or streetcar runs along, from its stops when Transitous gives no geometry. */
private fun ridePath(leg: MotisLeg): List<LatLng> {
    val line = leg.legGeometry?.decode()?.takeIf { it.size >= 2 }
    val points = line ?: (leg.intermediateStops.map { it.position })
    return densify(listOf(leg.from.position) + points + leg.to.position)
}

private fun pathMeters(leg: MotisLeg): Double {
    val path = leg.legGeometry?.decode() ?: (listOf(leg.from) + leg.intermediateStops + leg.to).map { it.position }
    return path.zipWithNext().sumOf { (a, b) -> distanceMetersBetween(a, b) }
}

private fun MotisLeg.allStops() = listOf(from) + intermediateStops + to

private fun MotisLeg.isWmata() = agencyName == "WMATA" || from.stopId?.startsWith("us-dc-WMATA-") == true
