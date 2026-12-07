package org.hack4impact.risedc.transit.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.LatLng
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason

/**
 * Transit Home (task 19): the places to go, the one picked, where the participant is, and how long the trip takes.
 * The position is asked for once and only kept in memory (decision 0008). Each selection makes at most one
 * planner call, cancelled if the sheet goes back to the list.
 */
class HomeViewModel(
    private val places: PlaceSource,
    private val store: PlaceStore,
    private val location: LocationProvider,
    private val routes: RoutePlanner,
    private val newId: () -> String,
) : ViewModel() {
    private val ui = MutableStateFlow(Ui())
    private var routeJob: Job? = null
    private var locateJob: Job? = null

    val state: StateFlow<HomeState> =
        combine(places.observeAll(), ui) { all, ui ->
            val text = ui.query.trim()
            HomeState(
                loading = false,
                placeCount = all.size,
                places = all.filter { it.name.contains(text, ignoreCase = true) },
                query = ui.query,
                selected = ui.selected,
                selectedKind = ui.selected?.let { place ->
                    when {
                        places.isBundled(place.id) -> PlaceKind.Bundled
                        all.any { it.id == place.id } -> PlaceKind.Saved
                        else -> PlaceKind.Unsaved
                    }
                } ?: PlaceKind.Unsaved,
                location = ui.location,
                route = ui.route,
                confirmingRemove = ui.confirmingRemove,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), HomeState())

    fun setQuery(text: String) {
        ui.update { it.copy(query = text) }
    }

    fun select(place: Place?) {
        ui.update { it.copy(selected = place, confirmingRemove = false, route = RouteState.Idle) }
        planRoute()
    }

    /** Finds where the participant is, once per visit (task 19: "once, on open"). Off can try again. */
    fun locate() {
        val now = ui.value.location
        if (now is LocationState.Locating || now is LocationState.Found) return
        ui.update { it.copy(location = LocationState.Locating) }
        locateJob = viewModelScope.launch {
            val found = when (val result = location.currentLocation()) {
                is LocationResult.Success -> LocationState.Found(LatLng(result.lat, result.lng))
                else -> LocationState.Off
            }
            ui.update { it.copy(location = found) }
            planRoute()
        }
    }

    /** The participant said no to location, so the summary explains how to turn it on. */
    fun locationDenied() {
        locateJob?.cancel()
        ui.update { it.copy(location = LocationState.Off) }
    }

    /** Try again after "Can't check right now." */
    fun retryRoute() = planRoute()

    /** Staff mode only: opens the typed address as an unsaved place. */
    fun searchAddress() {
        val address = ui.value.query.trim()
        if (address.isEmpty()) return
        // TODO(maps): PlaceSearch (task 19). Until then every typed address points at downtown DC.
        select(Place(newId(), address, DC_LAT, DC_LNG))
    }

    fun save(place: Place) {
        viewModelScope.launch { store.save(place) }
    }

    /** Staff mode: the first tap asks inside the sheet (design rule 3: no popups), [remove] does it. */
    fun askToRemove(confirming: Boolean) {
        ui.update { it.copy(confirmingRemove = confirming) }
    }

    /** Removing the open place goes back to the list: its sheet would offer Start for a place that's gone. */
    fun remove(place: Place) {
        if (places.isBundled(place.id)) return
        if (ui.value.selected?.id == place.id) select(null) else ui.update { it.copy(confirmingRemove = false) }
        viewModelScope.launch { store.delete(place.id) }
    }

    private fun planRoute() {
        routeJob?.cancel()
        val current = ui.value
        val place = current.selected ?: return
        val here = (current.location as? LocationState.Found)?.at ?: return
        ui.update { it.copy(route = RouteState.Loading) }
        routeJob = viewModelScope.launch {
            val result = routes.summaryOrUnavailable(here, place)
            ui.update { if (it.selected == place) it.copy(route = result.toRouteState()) else it }
        }
    }

    private data class Ui(
        val query: String = "",
        val selected: Place? = null,
        val location: LocationState = LocationState.NotAsked,
        val route: RouteState = RouteState.Idle,
        val confirmingRemove: Boolean = false,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val DC_LAT = 38.9072
        const val DC_LNG = -77.0369
    }
}

// The planners return every failure as a result; this is the last guard, so a bug there shows
// "Can't check right now" instead of closing the app.
@Suppress("TooGenericExceptionCaught")
private suspend fun RoutePlanner.summaryOrUnavailable(here: LatLng, place: Place): RouteSummaryResult = try {
    summary(here, place)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    RouteSummaryResult.Unavailable(Reason.Error)
}

private fun RouteSummaryResult.toRouteState(): RouteState = when (this) {
    is RouteSummaryResult.Ready -> RouteState.Ready(routeText(minutes, distanceMeters))
    RouteSummaryResult.NoRoute, RouteSummaryResult.OutsideServiceArea -> RouteState.CantPlan
    // A build with no key (web) can never get an answer, so Try again would be a dead end.
    RouteSummaryResult.Unavailable(Reason.NoKey) -> RouteState.CantPlan
    is RouteSummaryResult.Unavailable -> RouteState.Unavailable
}

/** Bundled places are read-only; Saved ones can be removed and Unsaved (typed) ones saved, in staff mode. */
enum class PlaceKind { Bundled, Saved, Unsaved }

sealed interface LocationState {
    /** Before the explain-then-ask step. */
    data object NotAsked : LocationState

    data object Locating : LocationState

    data class Found(val at: LatLng) : LocationState

    /** Denied, approximate only, or unavailable: the list works, the trip summary can't. */
    data object Off : LocationState
}

/** The summary line under the place's name (task 19's state table). */
sealed interface RouteState {
    /** Nothing asked yet: no place picked, or no position. */
    data object Idle : RouteState

    data object Loading : RouteState

    data class Ready(val text: RouteText) : RouteState

    /** No route, outside the WMATA area, or a build with no key: "Ask staff for help." */
    data object CantPlan : RouteState

    /** Offline, timed out or over quota: "Try again". */
    data object Unavailable : RouteState
}

data class HomeState(
    val loading: Boolean = true,
    /** Every place, before the search filter. */
    val placeCount: Int = 0,
    /** Places whose name contains [query]. */
    val places: List<Place> = emptyList(),
    val query: String = "",
    /** Null shows the list; otherwise the place's details with Start. */
    val selected: Place? = null,
    val selectedKind: PlaceKind = PlaceKind.Unsaved,
    val location: LocationState = LocationState.NotAsked,
    val route: RouteState = RouteState.Idle,
    val confirmingRemove: Boolean = false,
) {
    /** Start opens the trip only once its summary is in. */
    val canStart: Boolean get() = selected != null && route is RouteState.Ready

    /** Where the participant is, for the map. */
    val here: LatLng? get() = (location as? LocationState.Found)?.at
}
