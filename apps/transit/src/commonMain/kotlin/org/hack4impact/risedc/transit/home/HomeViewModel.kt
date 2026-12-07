package org.hack4impact.risedc.transit.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.GooglePositions
import org.hack4impact.risedc.core.data.transit.PlacePhoto
import org.hack4impact.risedc.core.data.transit.PlaceSearch
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.PlaceSuggestion
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason
import org.hack4impact.risedc.transit.photos.PlacePhotoStore
import kotlin.time.Clock

/**
 * Transit Home (task 19): the places to go, the one picked, where the participant is, and how long the trip takes.
 * The position is asked for once and only kept in memory (decision 0008). Each selection makes at most one
 * planner call, cancelled if the sheet goes back to the list.
 */
@Suppress("TooManyFunctions") // one small function per user action on Home
class HomeViewModel(
    private val places: PlaceSource,
    private val store: PlaceStore,
    private val location: LocationProvider,
    private val routes: RoutePlanner,
    private val newId: () -> String,
    /** Null when the build has no Google key (web): typed addresses can't be looked up. */
    private val search: PlaceSearch? = null,
    /** Staff mode: typed text also searches addresses. */
    private val findAddresses: Boolean = false,
    private val photos: PlacePhotoStore? = null,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ViewModel() {

    private var photoJob: Job? = null
    private val ui = MutableStateFlow(Ui())
    private var routeJob: Job? = null
    private var locateJob: Job? = null
    private var searchJob: Job? = null
    private var session = newId()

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
                addresses = ui.addresses,
                googlePhoto = ui.googlePhoto,
                canAddPhotos = photos?.canKeep == true,
                photoFailed = ui.photoFailed,
                mapPlace = ui.selected?.takeIf { GooglePositions.usable(it, now()) },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), HomeState())

    fun setQuery(text: String) {
        ui.update { it.copy(query = text) }
        // A cleared box ends the search: the next one is billed as a new session.
        if (text.isBlank()) session = newId()
        if (findAddresses) findAddresses(text, waitFirst = true)
    }

    /** Staff mode, the keyboard's Search: opens the best match, or searches now if there are none yet. */
    fun searchAddress() {
        val text = ui.value.query.trim()
        if (text.isEmpty()) return
        val found = ui.value.addresses as? AddressSearch.Found
        val retry = ui.value.lastPick.takeIf { ui.value.addresses == AddressSearch.Failed }
        when {
            search == null -> ui.update { it.copy(addresses = AddressSearch.Unavailable) }
            // Try again after a failed pick opens the same address, not the first match.
            retry != null -> pickAddress(retry)
            found != null && found.matches.isNotEmpty() -> pickAddress(found.matches.first())
            else -> findAddresses(text, waitFirst = false, openFirst = true)
        }
    }

    /** Staff mode: opens a match as an unsaved place, with its real position. */
    fun pickAddress(match: PlaceSuggestion) {
        val search = search ?: return
        searchJob?.cancel()
        ui.update { it.copy(addresses = AddressSearch.Searching, lastPick = match) }
        searchJob = viewModelScope.launch {
            val place = search.place(match, session, newId())?.copy(positionFetchedAtMillis = now())
            if (place == null) {
                ui.update { it.copy(addresses = AddressSearch.Failed) }
                return@launch
            }
            // The pick ends this search session; the next search is billed as a new one.
            session = newId()
            ui.update { it.copy(addresses = AddressSearch.Idle, lastPick = null) }
            show(place)
        }
    }

    // Waits for a pause in typing, so each key doesn't cost a call.
    private fun findAddresses(typed: String, waitFirst: Boolean, openFirst: Boolean = false) {
        searchJob?.cancel()
        val text = typed.trim()
        val search = search
        if (search == null || text.length < MIN_ADDRESS_CHARS) {
            ui.update { it.copy(addresses = AddressSearch.Idle) }
            return
        }
        // Searching from the first key, so the spinner shows through the pause too.
        ui.update { it.copy(addresses = AddressSearch.Searching) }
        searchJob = viewModelScope.launch {
            if (waitFirst) delay(TYPING_PAUSE_MILLIS)
            val matches = search.suggest(text, session)
            ui.update {
                it.copy(addresses = if (matches == null) AddressSearch.Failed else AddressSearch.Found(matches))
            }
            matches?.firstOrNull()?.takeIf { openFirst }?.let(::pickAddress)
        }
    }

    fun select(place: Place?) {
        // A pick still loading would replace the place opened now.
        searchJob?.cancel()
        show(place)
    }

    private fun show(place: Place?) {
        val previous = ui.value.selected
        ui.update {
            it.copy(
                selected = place,
                confirmingRemove = false,
                route = RouteState.Idle,
                googlePhoto = null,
                photoFailed = false,
            )
        }
        if (previous != null && previous.id != place?.id) forgetUnsavedPhoto(previous)
        if (place != null && !GooglePositions.usable(place, now())) refreshPosition(place) else planRoute()
        showGooglePhoto()
    }

    /** A saved Google place whose coordinates are too old (or cleared) gets fresh ones before they're used. */
    private fun refreshPosition(place: Place) {
        routeJob?.cancel()
        ui.update { it.copy(route = RouteState.Loading) }
        routeJob = viewModelScope.launch {
            val fresh = GooglePositions.fresh(place, search, store, now()) as? GooglePositions.Fresh.Ready
            if (fresh == null) {
                ui.update { if (it.selected?.id == place.id) it.copy(route = RouteState.Unavailable) else it }
                return@launch
            }
            ui.update { if (it.selected?.id == place.id) it.copy(selected = fresh.place) else it }
            planRoute()
        }
    }

    /** Staff mode: [picked] (camera or file) becomes the open place's photo, in place of any before it. */
    fun addPhoto(picked: PlatformFile) {
        val place = ui.value.selected ?: return
        val photos = photos ?: return
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            val kept = photos.keep(picked)
            when {
                kept == null -> ui.update { it.copy(photoFailed = true) }
                // Staff moved on while it was being resized: don't attach it to another place, and don't leave it.
                ui.value.selected?.id != place.id -> withContext(NonCancellable) { photos.delete(kept) }
                else -> replacePhoto(place, kept)
            }
        }
    }

    /** Staff mode: the open place goes back to no photo of its own. */
    fun removePhoto() {
        val place = ui.value.selected?.takeIf { it.photo != null } ?: return
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            replacePhoto(place, null)
            showGooglePhoto()
        }
    }

    // Saved places are saved again at once; an unsaved one keeps it until Save. The old file goes.
    private suspend fun replacePhoto(place: Place, photo: PhotoRef?) {
        // From the stored copy, in one write: a refresh running meanwhile can't put the old photo back.
        val updated = store.update(place.id) { it.copy(photo = photo) } ?: place.copy(photo = photo)
        ui.update {
            if (it.selected?.id ==
                place.id
            ) {
                it.copy(selected = updated, googlePhoto = null, photoFailed = false)
            } else {
                it
            }
        }
        place.photo?.let { withContext(NonCancellable) { photos?.delete(it) } }
    }

    /** A place picked from search but never saved leaves no photo file behind. */
    private fun forgetUnsavedPhoto(place: Place) {
        val photo = place.photo ?: return
        viewModelScope.launch { if (store.get(place.id) == null) photos?.delete(photo) }
    }

    /**
     * Google's photo of the open place, when it has none of its own: on the sheet only, and fetched each time
     * (Google's terms don't allow keeping it). The list's cards show staff photos only, to keep the cost down.
     */
    private fun showGooglePhoto() {
        val place = ui.value.selected
        val id = place?.googlePlaceId?.takeIf { place.photo == null }
        val search = search
        if (place == null || id == null || search == null) return
        viewModelScope.launch {
            val photo = search.photo(id) ?: return@launch
            ui.update {
                if (it.selected?.id == place.id &&
                    it.selected.photo == null
                ) {
                    it.copy(googlePhoto = photo)
                } else {
                    it
                }
            }
        }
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
        viewModelScope.launch {
            store.delete(place.id)
            place.photo?.let { photos?.delete(it) }
        }
    }

    private fun planRoute() {
        routeJob?.cancel()
        val current = ui.value
        val place = current.selected ?: return
        val here = (current.location as? LocationState.Found)?.at ?: return
        ui.update { it.copy(route = RouteState.Loading) }
        routeJob = viewModelScope.launch {
            // Google coordinates over 30 days old aren't used (they're refreshed first; see refreshPosition).
            if (!GooglePositions.usable(place, now())) {
                ui.update { it.copy(route = RouteState.Unavailable) }
                return@launch
            }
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
        val addresses: AddressSearch = AddressSearch.Idle,
        val googlePhoto: PlacePhoto? = null,
        val photoFailed: Boolean = false,
        /** The match being opened, so Try again after a failure opens the same one. */
        val lastPick: PlaceSuggestion? = null,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val MIN_ADDRESS_CHARS = 3
        const val TYPING_PAUSE_MILLIS = 400L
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
    /** Staff mode: addresses matching [query]. */
    val addresses: AddressSearch = AddressSearch.Idle,
    /** Google's photo of [selected], when it has none of its own; shown with its credit, never stored. */
    val googlePhoto: PlacePhoto? = null,
    /** Staff mode: this device can keep photos (not the browser). */
    val canAddPhotos: Boolean = false,
    /** The last photo couldn't be read or kept. */
    val photoFailed: Boolean = false,
    /** [selected], when its coordinates may be shown on the map (Google's only for 30 days). */
    val mapPlace: Place? = null,
) {
    /** Start opens the trip only once its summary is in. */
    val canStart: Boolean get() = selected != null && route is RouteState.Ready

    /** Where the participant is, for the map. */
    val here: LatLng? get() = (location as? LocationState.Found)?.at
}

/** Staff mode's address matches for the typed text. */
sealed interface AddressSearch {
    data object Idle : AddressSearch

    data object Searching : AddressSearch

    /** Up to five, best first; empty means Google found none. */
    data class Found(val matches: List<PlaceSuggestion>) : AddressSearch

    data object Failed : AddressSearch

    /** This build can't look addresses up (no Google key, or web). */
    data object Unavailable : AddressSearch
}
