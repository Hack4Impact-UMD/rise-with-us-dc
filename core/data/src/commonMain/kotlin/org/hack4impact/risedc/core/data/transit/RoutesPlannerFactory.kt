package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import org.hack4impact.risedc.core.data.BuildKonfig

/** Whether this build carries a Google Routes key (never true for web). */
val hasRoutesKey: Boolean get() = BuildKonfig.GOOGLE_ROUTES_API_KEY.isNotBlank()

/** Builds the trip-summary planner from this build's key. Bound in dataModule, so apps never see the HTTP client. */
class RoutesPlannerFactory internal constructor(
    private val http: HttpClient,
    private val appIdentity: Map<String, String>,
) {
    /** Google Routes with this build's key, or [whenNoKey] when the build has none. */
    fun planner(whenNoKey: RoutePlanner): RoutePlanner =
        if (hasRoutesKey) GoogleRoutesPlanner(http, BuildKonfig.GOOGLE_ROUTES_API_KEY, appIdentity) else whenNoKey
}
