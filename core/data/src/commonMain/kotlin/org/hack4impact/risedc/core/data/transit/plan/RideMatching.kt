package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import kotlin.math.abs

// WMATA writes a route's variants as the route plus "v1", "v2", … (e.g. "D10v1", "87cv2").
private val VARIANT = Regex("""v\d+$""")

/** [routeId] without its variant suffix: "D10v1" is "D10". */
internal fun baseRoute(routeId: String): String = routeId.replace(VARIANT, "")

/**
 * WMATA's id for the bus route Google named [googleName], given the stops near the boarding and exit points.
 * Only routes that serve both ends count. Google's name wins when WMATA lists it (in WMATA's spelling);
 * otherwise, if exactly one route serves both ends, that is the bus (WMATA renamed many routes in 2025, and
 * the name on the bus is WMATA's). Null when it can't tell.
 */
internal fun busRouteId(googleName: String?, nearBoard: List<WmataStop>, nearExit: List<WmataStop>): String? {
    fun routesAt(stops: List<WmataStop>) = stops.flatMap { it.routes }.map(::baseRoute).toSet()
    val both = routesAt(nearBoard) intersect routesAt(nearExit)
    return both.firstOrNull { googleName != null && it.equals(googleName.trim(), ignoreCase = true) }
        ?: both.singleOrNull()
}

/**
 * The stops ridden on one route, from a stop in [boardIds] to a later stop in [exitIds], in travel order.
 * The ids are in order of preference (closest first). If both directions fit, the one whose stop count is
 * closest to Google's [googleStopCount] (which leaves out the boarding stop) wins, then the shorter ride.
 * Null if no direction has a boarding stop followed by an exit stop, or a stop lacks an id or position: stops
 * are never invented.
 */
internal fun sliceRide(
    route: WmataRouteDetails,
    boardIds: List<String>,
    exitIds: List<String>,
    googleStopCount: Int?,
): List<BusStop>? = listOfNotNull(route.direction0, route.direction1)
    .mapNotNull { direction -> direction.slice(boardIds, exitIds) }
    .minWithOrNull(
        compareBy<List<WmataStop>>({ slice -> googleStopCount?.let { abs(slice.size - 1 - it) } ?: 0 }, { it.size }),
    )
    ?.map { it.toBusStop() ?: return null }

private fun WmataDirection.slice(boardIds: List<String>, exitIds: List<String>): List<WmataStop>? {
    val ids = stops.map { it.stopId }
    val board = boardIds.map { ids.indexOf(it) }.firstOrNull { it >= 0 }
    val exit = board?.let { start -> exitIds.map { ids.indexOf(it) }.firstOrNull { it > start } }
    return if (board != null && exit != null) stops.subList(board, exit + 1) else null
}

/** WMATA's docs say a stop without an id can have "0". */
private val WmataStop.usableId: String? get() = stopId?.takeIf { it.isNotBlank() && it != "0" }

private fun WmataStop.toBusStop(): BusStop? {
    val id = usableId
    val point = pointOrNull(lat, lon)
    return if (id != null && point != null) BusStop(id, name, point.lat, point.lng) else null
}

/** Ids of [stops] that have one and a position, closest to [point] first. */
internal fun idsByDistance(stops: List<WmataStop>, point: LatLng): List<String> = stops
    .mapNotNull { stop ->
        val id = stop.usableId
        val at = pointOrNull(stop.lat, stop.lon)
        if (id != null && at != null) id to distanceMetersBetween(point, at) else null
    }
    .sortedBy { it.second }
    .map { it.first }

/**
 * The Metro line Google named. Google's names aren't confirmed for DC, so this looks for the color word
 * ("Red", "Red Line") or a WMATA line code in either name; null if neither names exactly one line.
 */
internal fun railLineOf(name: String?, nameShort: String?): RailLine? {
    val words = listOfNotNull(name, nameShort).flatMap { it.lowercase().split(Regex("""\W+""")) }.toSet()
    val found = RailLine.entries.filter { line -> line.name.lowercase() in words || LINE_WORDS.getValue(line) in words }
    return found.singleOrNull()
}

private val LINE_WORDS = mapOf(
    RailLine.RD to "red",
    RailLine.BL to "blue",
    RailLine.OR to "orange",
    RailLine.SV to "silver",
    RailLine.GR to "green",
    RailLine.YL to "yellow",
)

/**
 * The platform of [line] closest to [point], within [radiusMeters]. In WMATA's list a transfer station has
 * one entry per platform code, each with its own lines, so this gives the code the ride starts or ends on.
 */
internal fun List<Station>.platformNear(point: LatLng, line: RailLine, radiusMeters: Double): Station? =
    filter { line in it.lines }
        .mapNotNull { station -> station.position?.let { station to distanceMetersBetween(point, it) } }
        .filter { it.second <= radiusMeters }
        .minByOrNull { it.second }
        ?.first

/**
 * The stations ridden from [board] to [exit] on a line whose stations, terminal to terminal, are [path], and
 * the terminal the train is heading to. Null if either isn't on the path, or a station isn't in [stations].
 */
internal fun railRide(path: List<String>, board: String, exit: String, stations: List<Station>): RailRide? {
    val from = path.indexOf(board)
    val to = path.indexOf(exit)
    if (from < 0 || to < 0 || from == to) return null
    val forward = from < to
    val codes = if (forward) path.subList(from, to + 1) else path.subList(to, from + 1).reversed()
    val byCode = stations.associateBy { it.code }
    val stops = codes.mapNotNull { byCode[it] }.takeIf { it.size == codes.size }
    val toward = byCode[if (forward) path.last() else path.first()]
    return if (stops != null && toward != null) RailRide(stops, toward) else null
}

internal data class RailRide(val stops: List<Station>, val toward: Station)
