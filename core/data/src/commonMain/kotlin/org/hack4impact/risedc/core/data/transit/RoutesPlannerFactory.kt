package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import org.hack4impact.risedc.core.data.BuildKonfig
import org.hack4impact.risedc.core.data.transit.plan.GoogleTripPlanner
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Whether this build carries a Google Routes key (never true for web). */
val hasRoutesKey: Boolean get() = BuildKonfig.GOOGLE_ROUTES_API_KEY.isNotBlank()

/** Builds the route planners from this build's keys. Bound in dataModule, so apps never see the HTTP client. */
class RoutesPlannerFactory internal constructor(
    private val http: HttpClient,
    private val appIdentity: Map<String, String>,
    private val stations: StationRepository,
    private val arrivals: TransitArrivals,
) {
    /**
     * Google Places search with this build's Google Maps key (the Routes key, which is also enabled for Places),
     * or null when the build has none (always on web).
     */
    fun placeSearch(): PlaceSearch? = placeSearch

    // One for the app: one HTTP client, and one in-memory photo hand-over between a pick and its sheet.
    private val placeSearch: PlaceSearch? by lazy {
        if (hasRoutesKey) GooglePlaceSearch(http, BuildKonfig.GOOGLE_ROUTES_API_KEY, appIdentity) else null
    }

    /** Google Routes with this build's key, or [whenNoKey] when the build has none. */
    fun planner(whenNoKey: RoutePlanner): RoutePlanner =
        if (hasRoutesKey) GoogleRoutesPlanner(http, BuildKonfig.GOOGLE_ROUTES_API_KEY, appIdentity) else whenNoKey

    /**
     * Google Routes and WMATA with this build's keys, or [whenNoKey] when the build has no Routes key. Without
     * a WMATA key only a walk can be planned; a trip with a ride is [TripPlanResult.Unavailable.Reason.NoKey].
     */
    @OptIn(ExperimentalUuidApi::class)
    fun tripPlanner(whenNoKey: TripPlanner): TripPlanner = if (hasRoutesKey) {
        GoogleTripPlanner(
            httpClient = http,
            routesKey = BuildKonfig.GOOGLE_ROUTES_API_KEY,
            wmataKey = BuildKonfig.WMATA_API_KEY,
            appIdentity = appIdentity,
            stations = stations::all,
            lineStations = arrivals::lineStations,
            newId = { Uuid.random().toString() },
        )
    } else {
        whenNoKey
    }
}
