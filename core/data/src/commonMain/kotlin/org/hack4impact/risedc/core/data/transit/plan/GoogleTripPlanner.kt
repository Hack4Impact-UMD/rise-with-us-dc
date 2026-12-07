package org.hack4impact.risedc.core.data.transit.plan

import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.model.TransitStop
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.model.Vehicle
import org.hack4impact.risedc.core.data.transit.StationsUnavailableException
import org.hack4impact.risedc.core.data.transit.TripPlanResult
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.TripPlanner
import org.hack4impact.risedc.core.data.transit.WmataServiceArea
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import org.hack4impact.risedc.core.data.transit.isNonIoNetworkFailure
import org.hack4impact.risedc.core.data.transit.progress.TripProgress
import kotlin.math.ceil
import kotlin.time.Instant

/** Ends planning with [reason]. Only thrown and caught inside this package. */
internal class PlanFailure(val reason: Reason) : Exception(reason.name)

/**
 * [TripPlanner] over Google Routes (the route and its walking steps) and WMATA (every stop on each ride),
 * both called from the app with this build's keys (decision 0008). The origin goes only to Google.
 *
 * Metrobus and Metrorail rides are followed stop by stop with WMATA's data, and one WMATA doesn't match makes
 * the trip [Reason.CantFollow]; another agency's ride is followed along Google's line alone (WaitOther,
 * RideOther). A trip missing a position the trip engine needs is CantFollow too.
 *
 * Never throws except for cancellation and bugs: whatever Google, WMATA or the network does becomes a result.
 */
internal class GoogleTripPlanner(
    httpClient: HttpClient,
    private val routesKey: String,
    private val wmataKey: String,
    appIdentity: Map<String, String>,
    /** WMATA's station list, one entry per platform code (see StationRepository). */
    private val stations: suspend () -> List<Station>,
    /** Station codes along a Metro line, terminal to terminal, or null if WMATA couldn't say (TransitArrivals). */
    private val lineStations: suspend (RailLine) -> List<String>?,
    private val overallTimeoutMillis: Long = OVERALL_TIMEOUT_MILLIS,
    private val newId: () -> String,
) : TripPlanner {
    private val http = httpClient.config {
        install(HttpTimeout) {
            requestTimeoutMillis = TIMEOUT_MILLIS
            socketTimeoutMillis = TIMEOUT_MILLIS
        }
    }
    private val google = GoogleTransitRoutes(http, routesKey, appIdentity)
    private val wmata = WmataRouteData(http, wmataKey)

    override suspend fun plan(origin: LatLng, place: Place): TripPlanResult = when {
        routesKey.isBlank() -> TripPlanResult.Unavailable(Reason.NoKey)
        !WmataServiceArea.contains(origin.lat, origin.lng) || !WmataServiceArea.contains(place.lat, place.lng) ->
            TripPlanResult.Unavailable(Reason.NoRoute)
        // Several calls run one after another; past this, "no connection" beats a spinner that never ends. On
        // Default, so the limit is real time wherever plan() is called from.
        else -> withContext(Dispatchers.Default) { withTimeoutOrNull(overallTimeoutMillis) { request(origin, place) } }
            ?: TripPlanResult.Unavailable(Reason.NoNetwork)
    }

    // The catch has to be broad because a wasmJs fetch failure is a plain Error; cancellation and bugs are
    // rethrown (planFailure).
    @Suppress("TooGenericExceptionCaught")
    private suspend fun request(origin: LatLng, place: Place): TripPlanResult = try {
        val route = google.route(origin, LatLng(place.lat, place.lng))
        val steps = route?.let { convert(it) }.orEmpty()
        if (steps.isEmpty()) {
            TripPlanResult.Unavailable(Reason.NoRoute)
        } else {
            val trip = Trip(id = newId(), name = place.name, steps = steps, source = TripSource.AD_HOC)
            // A trip the engine would get stuck on is refused here rather than when it's opened.
            if (TripProgress.missingPositions(trip).isEmpty()) {
                TripPlanResult.Planned(trip)
            } else {
                TripPlanResult.Unavailable(Reason.CantFollow)
            }
        }
    } catch (e: PlanFailure) {
        TripPlanResult.Unavailable(e.reason)
    } catch (e: Throwable) {
        TripPlanResult.Unavailable(e.planFailure() ?: throw e)
    }

    private suspend fun convert(route: ApiRoute): List<TripStep> {
        val steps = route.legs.flatMap { it.steps }
        val waits = waitSeconds(route.duration, steps)
        return steps.flatMapIndexed { index, step ->
            when (step.travelMode) {
                "WALK" -> listOf(walk(step))
                "TRANSIT" -> ride(step, waits[index])
                else -> throw PlanFailure(Reason.CantFollow)
            }
        }
    }

    private fun walk(step: ApiStep): TripStep.Walk {
        val meters = (step.distanceMeters ?: 0).coerceAtLeast(0)
        val instruction = step.navigationInstruction
        return TripStep.Walk(
            maneuver = maneuverOf(instruction?.maneuver),
            blocks = blocksFor(meters),
            street = streetFrom(instruction?.instructions),
            end = step.endLocation.toLatLng(),
            minutes = minutesFor(step.seconds()),
            meters = meters,
        )
    }

    /** A wait step and a ride step for one transit step. */
    private suspend fun ride(step: ApiStep, waitSeconds: Double?): List<TripStep> {
        val details = step.transitDetails
        val ride = Ride(
            board = details?.stopDetails?.departureStop?.location.toLatLng().orCantFollow(),
            exit = details?.stopDetails?.arrivalStop?.location.toLatLng().orCantFollow(),
            line = details?.transitLine,
            headsign = details?.headsign,
            stopCount = details?.stopCount,
            waitMinutes = waitSeconds?.let(::minutesFor),
            minutes = minutesFor(step.seconds()),
            meters = (step.distanceMeters ?: 0).coerceAtLeast(0),
        )
        // Another agency's bus (Shuttle-UM, Ride On, DASH, ...) or a vehicle Metro doesn't run is followed with
        // Google's data alone. A reply without agencies is taken as WMATA: its stops still have to match.
        val agencies = ride.line?.agencies.orEmpty()
        val type = ride.line?.vehicle?.type.orEmpty()
        val wmata = agencies.isEmpty() || agencies.any { it.isWmata() }
        val metro = wmata && (type in BUS_TYPES || type in RAIL_TYPES)
        if (metro && wmataKey.isBlank()) throw PlanFailure(Reason.NoKey)
        return when {
            wmata && type in BUS_TYPES -> bus(ride)
            wmata && type in RAIL_TYPES -> rail(ride)
            else -> other(ride, step, details)
        }
    }

    /**
     * A ride WMATA doesn't run, from Google alone: the two stops, the line's path, and Google's departure time in
     * place of live arrivals. The trip screens follow it by distance along the path, with no stop count.
     */
    private fun other(ride: Ride, step: ApiStep, details: ApiTransitDetails?): List<TripStep> {
        val stops = details?.stopDetails
        val line = listOfNotNull(ride.line?.nameShort, ride.line?.name).firstOrNull { it.isNotBlank() }.orCantFollow()
        val board = TransitStop(stops?.departureStop?.name.orCantFollow(), ride.board)
        val exit = TransitStop(stops?.arrivalStop?.name.orCantFollow(), ride.exit)
        val vehicle = if (ride.line?.vehicle?.type.orEmpty() in BUS_TYPES) Vehicle.BUS else Vehicle.TRAIN
        val departs = stops?.departureTime?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
        val path = pathBetween(ride.board, step.polyline?.encodedPolyline?.let(::decodePolyline), ride.exit)
        return listOf(
            TripStep.WaitOther(
                board,
                line,
                vehicle,
                headsign = ride.headsign,
                agency = ride.line?.agencies?.firstOrNull()?.name,
                departsAtMillis = departs,
                minutes = ride.waitMinutes,
                meters = 0,
            ),
            TripStep.RideOther(
                board,
                exit,
                path,
                vehicle,
                ride.stopCount,
                minutes = ride.minutes,
                meters = ride.meters,
            ),
        )
    }

    private suspend fun bus(ride: Ride): List<TripStep> {
        val nearBoard = wmata.stopsNear(ride.board, BUS_STOP_RADIUS_METERS)
        val nearExit = wmata.stopsNear(ride.exit, BUS_STOP_RADIUS_METERS)
        val route = busRouteId(ride.line?.nameShort ?: ride.line?.name, nearBoard, nearExit).orCantFollow()
        val boardIds = idsByDistance(nearBoard, ride.board)
        val exitIds = idsByDistance(nearExit, ride.exit)
        // The route as named, then its variants (other stop patterns), keeping the one closest to Google's count.
        val gap = { stops: List<BusStop> -> stopCountGap(stops, ride.stopCount) }
        val best = (listOf(route.id) + variantsAtBothEnds(route.id, nearBoard, nearExit))
            .fold<String, List<BusStop>?>(null) { best, id ->
                if (best != null && gap(best) == 0) return@fold best
                val slice = sliceRide(wmata.routeDetails(id), boardIds, exitIds, ride.stopCount)
                listOfNotNull(best, slice).minByOrNull(gap)
            }
        val stops = best.orCantFollow()
        // A wrong count would show a wrong "stops to go" all ride, and a route picked only because it serves
        // both ends has to be confirmed by the count.
        val confirmed = if (route.byName) {
            stopCountGap(stops, ride.stopCount) <= BUS_STOP_COUNT_TOLERANCE
        } else {
            ride.stopCount != null && stopCountGap(stops, ride.stopCount) == 0
        }
        if (!confirmed) throw PlanFailure(Reason.CantFollow)
        return listOf(
            TripStep.WaitBus(stops.first(), route.id, minutes = ride.waitMinutes, meters = 0),
            TripStep.RideBus(stops, stops.last(), minutes = ride.minutes, meters = ride.meters),
        )
    }

    private suspend fun rail(ride: Ride): List<TripStep> {
        val all = stations()
        val line = railLineOf(ride.line?.name, ride.line?.nameShort).orCantFollow()
        val from = all.platformNear(ride.board, line, STATION_RADIUS_METERS).orCantFollow()
        val to = all.platformNear(ride.exit, line, STATION_RADIUS_METERS).orCantFollow()
        val path = lineStations(line) ?: throw PlanFailure(Reason.NoNetwork)
        val ridden = railRide(path, from.code, to.code, all, ride.headsign).orCantFollow()
        // Every Metro train stops at every station, so the counts must agree exactly.
        if (stopCountGap(ridden.stops, ride.stopCount) != 0) throw PlanFailure(Reason.CantFollow)
        return listOf(
            TripStep.WaitRail(ridden.stops.first(), line, ridden.toward, minutes = ride.waitMinutes, meters = 0),
            TripStep.RideRail(ridden.stops, ridden.stops.last(), minutes = ride.minutes, meters = ride.meters),
        )
    }

    /** What one transit step from Google says about its ride. */
    private class Ride(
        val board: LatLng,
        val exit: LatLng,
        val line: ApiTransitLine?,
        val headsign: String?,
        val stopCount: Int?,
        val waitMinutes: Int?,
        val minutes: Int,
        val meters: Int,
    )

    /**
     * [line]'s points from [board] to [exit], without near-duplicates and with no gap over [PATH_GAP_METERS]
     * (points are added along long straight stretches), so progress along it is measured finely; just the two
     * stops without a line. The ends are always the stops themselves, so "Get off now" is at the exit stop.
     */
    private fun pathBetween(board: LatLng, line: List<LatLng>?, exit: LatLng): List<LatLng> {
        val kept = mutableListOf(board)
        for (point in line.orEmpty() + exit) {
            val last = kept.last()
            val gap = distanceMetersBetween(last, point)
            if (gap < PATH_STEP_METERS) continue
            val parts = ceil(gap / PATH_GAP_METERS).toInt()
            for (k in 1 until parts) {
                val f = k.toDouble() / parts
                kept += LatLng(last.lat + (point.lat - last.lat) * f, last.lng + (point.lng - last.lng) * f)
            }
            kept += point
        }
        // The exit stop closes the line even when the last point was within a few meters of it.
        if (kept.last() != exit) kept[kept.lastIndex] = exit
        return if (kept.size >= 2) kept else listOf(board, exit)
    }

    private fun ApiStep.seconds(): Double = secondsOf(staticDuration) ?: throw PlanFailure(Reason.BadResponse)

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val OVERALL_TIMEOUT_MILLIS = 30_000L

        /** WMATA's list and Google's count can differ by a stop or two (timing points, a moved stop). */
        const val BUS_STOP_COUNT_TOLERANCE = 1

        /** Google's stop and WMATA's are the same GTFS stop, so they should be meters apart. */
        const val BUS_STOP_RADIUS_METERS = 100

        /** A station's point can be an entrance or the middle of a long platform. */
        const val STATION_RADIUS_METERS = 300.0

        /** Path points this close to the one before add nothing. */
        const val PATH_STEP_METERS = 5.0

        /** Longest stretch of a ride's line without a point. */
        const val PATH_GAP_METERS = 25.0

        val BUS_TYPES = setOf("BUS", "TROLLEYBUS")

        // Google's docs don't say which type DC's Metrorail is, so take any of the three that fit.
        val RAIL_TYPES = setOf("SUBWAY", "METRO_RAIL", "HEAVY_RAIL")
    }
}

/** This, or a [Reason.CantFollow] failure when it's missing. */
private fun <T : Any> T?.orCantFollow(): T = this ?: throw PlanFailure(Reason.CantFollow)

/** What a failed call means for the plan, or null for cancellation and bugs, which are rethrown. */
private fun Throwable.planFailure(): Reason? = when (this) {
    is CancellationException -> null
    // StationRepository falls back to a saved or bundled list, so this is rare.
    is StationsUnavailableException -> Reason.NoNetwork
    // Before IOException, which it extends.
    is HttpRequestTimeoutException -> Reason.NoNetwork
    is IOException -> Reason.NoNetwork
    // An answer that isn't the JSON asked for: malformed, or not JSON at all (e.g. a Wi-Fi sign-in page).
    is ContentConvertException, is NoTransformationFoundException, is SerializationException,
    is ResponseException,
    -> Reason.BadResponse
    else -> if (isNonIoNetworkFailure()) Reason.NoNetwork else null
}
