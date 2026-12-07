package org.hack4impact.risedc.core.data.transit.plan

import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.transit.StationsUnavailableException
import org.hack4impact.risedc.core.data.transit.TripPlanResult
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.TripPlanner
import org.hack4impact.risedc.core.data.transit.WmataServiceArea
import org.hack4impact.risedc.core.data.transit.isNonIoNetworkFailure
import org.hack4impact.risedc.core.data.transit.progress.TripProgress

/** Ends planning with [reason]. Only thrown and caught inside this package. */
internal class PlanFailure(val reason: Reason) : Exception(reason.name)

/**
 * [TripPlanner] over Google Routes (the route and its walking steps) and WMATA (every stop on each ride),
 * both called from the app with this build's keys (decision 0008). The origin goes only to Google.
 *
 * Only Metrobus and Metrorail rides can be followed: any other ride, or one WMATA doesn't match, makes the
 * trip [Reason.CantFollow]. So does a trip missing a position the trip engine needs.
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
        else -> request(origin, place)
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
        // Every ride's stops come from WMATA.
        if (wmataKey.isBlank() && steps.any { it.travelMode == "TRANSIT" }) throw PlanFailure(Reason.NoKey)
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
            stopCount = details?.stopCount,
            waitMinutes = waitSeconds?.let(::minutesFor),
            minutes = minutesFor(step.seconds()),
            meters = (step.distanceMeters ?: 0).coerceAtLeast(0),
        )
        return when (ride.line?.vehicle?.type.orEmpty()) {
            in BUS_TYPES -> bus(ride)
            in RAIL_TYPES -> rail(ride)
            else -> throw PlanFailure(Reason.CantFollow)
        }
    }

    private suspend fun bus(ride: Ride): List<TripStep> {
        val nearBoard = wmata.stopsNear(ride.board, BUS_STOP_RADIUS_METERS)
        val nearExit = wmata.stopsNear(ride.exit, BUS_STOP_RADIUS_METERS)
        val routeId = busRouteId(ride.line?.nameShort ?: ride.line?.name, nearBoard, nearExit).orCantFollow()
        val stops = sliceRide(
            wmata.routeDetails(routeId),
            idsByDistance(nearBoard, ride.board),
            idsByDistance(nearExit, ride.exit),
            ride.stopCount,
        ).orCantFollow()
        return listOf(
            TripStep.WaitBus(stops.first(), routeId, minutes = ride.waitMinutes, meters = 0),
            TripStep.RideBus(stops, stops.last(), minutes = ride.minutes, meters = ride.meters),
        )
    }

    private suspend fun rail(ride: Ride): List<TripStep> {
        val all = stations()
        val line = railLineOf(ride.line?.name, ride.line?.nameShort).orCantFollow()
        val from = all.platformNear(ride.board, line, STATION_RADIUS_METERS).orCantFollow()
        val to = all.platformNear(ride.exit, line, STATION_RADIUS_METERS).orCantFollow()
        val ridden = railRide(wmata.linePath(line).orCantFollow(), from.code, to.code, all).orCantFollow()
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
        val stopCount: Int?,
        val waitMinutes: Int?,
        val minutes: Int,
        val meters: Int,
    )

    private fun ApiStep.seconds(): Double = secondsOf(staticDuration) ?: throw PlanFailure(Reason.BadResponse)

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L

        /** Google's stop and WMATA's are the same GTFS stop, so they should be meters apart. */
        const val BUS_STOP_RADIUS_METERS = 100

        /** A station's point can be an entrance or the middle of a long platform. */
        const val STATION_RADIUS_METERS = 300.0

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
