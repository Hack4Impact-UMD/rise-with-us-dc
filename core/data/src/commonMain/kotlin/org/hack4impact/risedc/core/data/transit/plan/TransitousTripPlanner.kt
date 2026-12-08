package org.hack4impact.risedc.core.data.transit.plan

import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult
import org.hack4impact.risedc.core.data.transit.StationsUnavailableException
import org.hack4impact.risedc.core.data.transit.TripPlanResult
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.TripPlanner
import org.hack4impact.risedc.core.data.transit.WmataServiceArea
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import org.hack4impact.risedc.core.data.transit.isNonIoNetworkFailure
import org.hack4impact.risedc.core.data.transit.progress.TripProgress
import kotlin.math.ceil
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Ends planning with [reason]. Only thrown and caught inside this package. */
internal class PlanFailure(val reason: Reason) : Exception(reason.name)

/**
 * Plans trips with Transitous ([TransitousClient]) and answers Home's summary from the same plan: opening a place
 * plans the trip, and Start uses that plan if it's under [REUSE_FOR] old and the person hasn't moved more than
 * [REUSE_WITHIN_METERS], so a trip costs one request. Every ride's stops come from the agencies' timetables, so
 * any agency's bus is followed stop by stop; WMATA's stop numbers and platform codes keep live arrivals working.
 *
 * Never throws except for cancellation and bugs: whatever Transitous or the network does becomes a result.
 */
internal class TransitousTripPlanner(
    httpClient: HttpClient,
    userAgent: String,
    /** WMATA's station list, one entry per platform code (StationRepository). */
    private val stations: suspend () -> List<Station>,
    private val newId: () -> String,
    private val clock: Clock = Clock.System,
    private val overallTimeoutMillis: Long = OVERALL_TIMEOUT_MILLIS,
) : TripPlanner,
    RoutePlanner {
    private val client = TransitousClient(httpClient, userAgent)
    private val mutex = Mutex()

    /** A plan for [place] from [origin] at [at]; [arrival] is when the itinerary gets there. */
    private class Planned(
        val place: Place,
        val origin: LatLng,
        val at: Instant,
        val result: TripPlanResult,
        val arrival: Instant?,
    )

    // Recent plans, in memory only, for Start after Home's summary and for going back and forth between places.
    private val recent = ArrayDeque<Planned>()

    override suspend fun plan(origin: LatLng, place: Place): TripPlanResult = planned(origin, place).let { planned ->
        // A reused trip gets a new id: the one it was first saved under may have been started, ended and deleted.
        (planned.result as? TripPlanResult.Planned)?.let { TripPlanResult.Planned(it.trip.copy(id = newId())) }
            ?: planned.result
    }

    private suspend fun planned(origin: LatLng, place: Place): Planned = mutex.withLock {
        val now = clock.now()
        recent.firstOrNull { it.fits(place, origin, now) }?.let { return@withLock it }
        val (result, arrival) = planNow(origin, place, now)
        val planned = Planned(place, origin, now, result, arrival)
        // Only answers worth reusing: not a failed connection, and not one that never asked (outside the area).
        val reusable = result is TripPlanResult.Planned || result == TripPlanResult.Unavailable(Reason.NoRoute)
        if (reusable && inArea(origin, place)) {
            recent.removeAll { it.place.id == place.id }
            recent.addFirst(planned)
            while (recent.size > KEPT_PLANS) recent.removeLast()
        }
        planned
    }

    // The same place where it was (a place edited or moved is planned again), recently (a clock that jumped back
    // doesn't count), from about the same spot.
    private fun Planned.fits(place: Place, origin: LatLng, now: Instant) =
        this.place == place.copy(photo = this.place.photo) &&
            (now - at) in Duration.ZERO..REUSE_FOR &&
            near(this.origin, origin)

    override suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult {
        val planned = planned(origin, destination)
        return when (val result = planned.result) {
            is TripPlanResult.Planned -> {
                val trip = result.trip
                // When it gets there, from the itinerary: per-step minutes are each rounded up.
                val minutes = planned.arrival?.let { minutesFor((it - clock.now()).inWholeSeconds.toDouble()) }
                    ?: trip.steps.sumOf { it.minutes ?: 0 }
                RouteSummaryResult.Ready(minutes = minutes, distanceMeters = trip.steps.sumOf { it.meters ?: 0 })
            }
            TripPlanResult.Unavailable(Reason.NoRoute) ->
                if (inArea(origin, destination)) RouteSummaryResult.NoRoute else RouteSummaryResult.OutsideServiceArea
            TripPlanResult.Unavailable(Reason.CantFollow) -> RouteSummaryResult.NoRoute
            TripPlanResult.Unavailable(Reason.NoNetwork) ->
                RouteSummaryResult.Unavailable(RouteSummaryResult.Unavailable.Reason.Offline)
            else -> RouteSummaryResult.Unavailable(RouteSummaryResult.Unavailable.Reason.Error)
        }
    }

    private fun inArea(origin: LatLng, place: Place) =
        WmataServiceArea.contains(origin.lat, origin.lng) && WmataServiceArea.contains(place.lat, place.lng)

    private suspend fun planNow(origin: LatLng, place: Place, now: Instant): Pair<TripPlanResult, Instant?> = when {
        !inArea(origin, place) -> TripPlanResult.Unavailable(Reason.NoRoute) to null
        // Past this, "no connection" beats a spinner that never ends. On Default, so the limit is real time.
        else -> withContext(Dispatchers.Default) {
            withTimeoutOrNull(overallTimeoutMillis) { request(origin, place, now) }
        } ?: (TripPlanResult.Unavailable(Reason.NoNetwork) to null)
    }

    // The catch has to be broad because a wasmJs fetch failure is a plain Error; cancellation and bugs are
    // rethrown (planFailure).
    @Suppress("TooGenericExceptionCaught")
    private suspend fun request(origin: LatLng, place: Place, now: Instant): Pair<TripPlanResult, Instant?> = try {
        val plan = client.plan(origin, LatLng(place.lat, place.lng), now)
        val conversion = TripConversion(stations(), now)
        // The first itinerary that can be followed; walking alone when Transitous says it's as fast.
        val candidates = plan.itineraries + plan.direct
        val attempts = candidates.map { attempt(it, conversion, place) }
        val followable = attempts.firstNotNullOfOrNull { it as? Attempt.Followable }
        val failure = attempts.firstNotNullOfOrNull { (it as? Attempt.Not)?.reason } ?: Reason.NoRoute
        if (followable != null) {
            TripPlanResult.Planned(followable.trip) to followable.arrival
        } else {
            TripPlanResult.Unavailable(failure) to null
        }
    } catch (e: PlanFailure) {
        TripPlanResult.Unavailable(e.reason) to null
    } catch (e: Throwable) {
        TripPlanResult.Unavailable(e.planFailure() ?: throw e) to null
    }

    private sealed interface Attempt {
        class Followable(val trip: Trip, val arrival: Instant) : Attempt

        /** [reason] is null for an itinerary with no steps at all. */
        class Not(val reason: Reason?) : Attempt
    }

    private fun attempt(itinerary: MotisItinerary, conversion: TripConversion, place: Place): Attempt {
        val steps = try {
            conversion.steps(itinerary)
        } catch (e: PlanFailure) {
            return Attempt.Not(e.reason)
        }
        val trip = steps.takeIf { it.isNotEmpty() }
            ?.let { Trip(id = newId(), name = place.name, steps = it, source = TripSource.AD_HOC) }
        return when {
            trip == null -> Attempt.Not(null)
            // A trip the engine would get stuck on is refused here rather than when it's opened.
            TripProgress.missingPositions(trip).isEmpty() -> Attempt.Followable(trip, instant(itinerary.endTime))
            else -> Attempt.Not(Reason.CantFollow)
        }
    }

    private fun near(a: LatLng, b: LatLng) = distanceMetersBetween(a, b) <= REUSE_WITHIN_METERS

    private companion object {
        const val OVERALL_TIMEOUT_MILLIS = 30_000L
        val REUSE_FOR = 5.minutes
        const val KEPT_PLANS = 10
        const val REUSE_WITHIN_METERS = 200.0
    }
}

internal fun minutesFor(seconds: Double): Int = ceil(seconds.coerceAtLeast(0.0) / SECONDS_PER_MINUTE).toInt()

private const val SECONDS_PER_MINUTE = 60.0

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
    // A value out of range (a position off the globe, a negative length) in an answer that otherwise parsed.
    is IllegalArgumentException,
    -> Reason.BadResponse
    else -> if (isNonIoNetworkFailure()) Reason.NoNetwork else null
}
