package org.hack4impact.risedc.core.data.transit

/** Google Routes computeRoutes, shared by Home's summary and the trip planner so they ask the same question. */
internal const val ROUTES_URL = "https://routes.googleapis.com/directions/v2:computeRoutes"

/**
 * Both calls ask for bus and subway only, so Home's time comes from the same kind of route the planner plans.
 * Buses of any agency come back (another agency's are followed with Google's data alone); commuter rail and
 * streetcars don't, as their modes (TRAIN, RAIL, LIGHT_RAIL) aren't asked for.
 */
internal val METRO_TRAVEL_MODES = listOf("BUS", "SUBWAY")
