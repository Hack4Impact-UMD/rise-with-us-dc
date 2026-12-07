package org.hack4impact.risedc.core.data.transit

/** Google Routes computeRoutes, shared by Home's summary and the trip planner so they ask the same question. */
internal const val ROUTES_URL = "https://routes.googleapis.com/directions/v2:computeRoutes"

/**
 * Only Metrobus and Metrorail can be followed, so both calls ask for bus and subway only: Home's time then
 * comes from the same kind of route the planner will plan.
 */
internal val METRO_TRAVEL_MODES = listOf("BUS", "SUBWAY")
