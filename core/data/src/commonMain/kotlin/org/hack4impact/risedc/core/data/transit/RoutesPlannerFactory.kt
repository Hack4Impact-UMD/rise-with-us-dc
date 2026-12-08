package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import org.hack4impact.risedc.core.data.transit.plan.TransitousClient
import org.hack4impact.risedc.core.data.transit.plan.TransitousTripPlanner
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Builds the trip planner and the place search: Transitous and Photon, both free, keyless and built on open data
 * (decision 0015). Bound in dataModule, so apps never see the HTTP client.
 */
class RoutesPlannerFactory internal constructor(
    private val http: HttpClient,
    private val stations: StationRepository,
) {
    @OptIn(ExperimentalUuidApi::class)
    private val transitous by lazy {
        TransitousTripPlanner(http, USER_AGENT, stations::all, newId = { Uuid.random().toString() })
    }

    /** Home's summary. The same planner as [tripPlanner], so Start reuses the plan Home made. */
    fun planner(): RoutePlanner = transitous

    fun tripPlanner(): TripPlanner = transitous

    fun placeSearch(): PlaceSearch = photon

    private val photon by lazy { PhotonPlaceSearch(http, USER_AGENT) }

    companion object {
        /** Both services ask for the app's name and a contact; the project's public page is the contact. */
        const val USER_AGENT = "RiseDC-Transit/1.0 (+https://github.com/Hack4Impact-UMD/rise-with-us-dc)"

        /** Credit Transitous asks for, wherever its trips show. */
        const val TRANSITOUS_SOURCES_URL = TransitousClient.SOURCES_URL
    }
}
