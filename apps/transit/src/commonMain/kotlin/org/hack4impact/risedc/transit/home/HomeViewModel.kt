package org.hack4impact.risedc.transit.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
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
    /** Address search (Photon); null in tests that don't use it. */
    private val search: PlaceSearch? = null,
    /** Typed text also searches addresses (for everyone: adding places isn't restricted). */
    private val findAddresses: Boolean = false,
    private val photos: PlacePhotoStore? = null,
    /** True while a trip or a saved place still shows this photo, so it isn't deleted under it. */
    private val photoInUse: suspend (PhotoRef) -> Boolean = { false },
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ViewModel() {
    // Place writes (save, photo changes, removal) one at a time, so a check and a write can't interleave.
    private val storeLock = Mutex()
    private var foundAt = 0L

    private var photoJob: Job? = null
    private val ui = MutableStateFlow(Ui())
    private var routeJob: Job? = null
    private var locateJob: Job? = null
    private var searchJob: Job? = null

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
                canAddPhotos = photos?.canKeep == true,
                photoFailed = ui.photoFailed,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), HomeState())

    fun setQuery(text: String) {
        ui.update { it.copy(query = text) }
        if (findAddresses) findAddresses(text, waitFirst = true)
    }

    /** The keyboard's Search: opens the best match, or searches now if there are none yet (or Try again). */
    fun searchAddress() {
        val text = ui.value.query.trim()
        if (text.isEmpty()) return
        val found = ui.value.addresses as? AddressSearch.Found
        when {
            search == null -> ui.update { it.copy(addresses = AddressSearch.Unavailable) }
            found != null && found.matches.isNotEmpty() -> pickAddress(found.matches.first())
            else -> findAddresses(text, waitFirst = false, openFirst = true)
        }
    }

    /** Opens a match as an unsaved place: OpenStreetMap's name, address and position, which may be kept. */
    fun pickAddress(match: PlaceSuggestion) {
        ui.update { it.copy(addresses = AddressSearch.Idle) }
        select(Place(newId(), match.name, match.lat, match.lng, address = match.address))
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
            val matches = search.suggest(text)
            ui.update {
                it.copy(addresses = if (matches == null) AddressSearch.Failed else AddressSearch.Found(matches))
            }
            matches?.firstOrNull()?.takeIf { openFirst }?.let(::pickAddress)
        }
    }

    fun select(place: Place?) {
        // A search still loading would replace what's shown now; its spinner goes with it.
        searchJob?.cancel()
        val previous = ui.value.selected
        ui.update {
            it.copy(
                selected = place,
                confirmingRemove = false,
                route = RouteState.Idle,
                photoFailed = false,
                addresses = if (it.addresses == AddressSearch.Searching) AddressSearch.Idle else it.addresses,
            )
        }
        if (previous != null && previous.id != place?.id) forgetUnsavedPhoto(previous)
        planRoute()
    }

    /**
     * [picked] (camera or file) becomes the open place's photo, in place of any before it. [fromCamera] is the
     * camera's own temporary file, which isn't kept.
     */
    fun addPhoto(picked: PlatformFile, fromCamera: Boolean = false) {
        val place = ui.value.selected ?: return
        val photos = photos ?: return
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            val kept = photos.keep(picked, temporary = fromCamera)
            val stillOpen = ui.value.selected?.id == place.id
            when {
                kept == null -> if (stillOpen) photoFailed()
                // The place was closed while the photo was being resized: don't attach it to another, or leave it.
                !stillOpen -> withContext(NonCancellable) { photos.delete(kept) }
                else -> replacePhoto(place, kept)
            }
        }
    }

    /** The photo couldn't be taken or kept (no camera, a file that isn't a picture). */
    fun photoFailed() {
        ui.update { it.copy(photoFailed = true) }
    }

    /** The open place goes back to no photo of its own. */
    fun removePhoto() {
        val place = ui.value.selected?.takeIf { it.photo != null } ?: return
        photoJob?.cancel()
        photoJob = viewModelScope.launch { replacePhoto(place, null) }
    }

    // Saved places are saved again at once; an unsaved one keeps it until Save. The old file goes, unless a trip
    // still shows it.
    private suspend fun replacePhoto(place: Place, photo: PhotoRef?) {
        // From the stored copy, in one write: a change made meanwhile can't put the old photo back.
        val updated =
            storeLock.withLock { store.update(place.id) { it.copy(photo = photo) } } ?: place.copy(photo = photo)
        ui.update { if (it.selected?.id == place.id) it.copy(selected = updated, photoFailed = false) else it }
        // Storage only, off the main thread.
        place.photo?.let { old -> viewModelScope.launch(Dispatchers.Default) { deleteIfUnused(old) } }
    }

    /** A place picked from search but never saved leaves no photo file behind. */
    private fun forgetUnsavedPhoto(place: Place) {
        val photo = place.photo ?: return
        viewModelScope.launch(Dispatchers.Default) {
            // After any Save still being written (same lock), so a just-saved place keeps its photo.
            if (storeLock.withLock { store.get(place.id) } == null) deleteIfUnused(photo)
        }
    }

    private suspend fun deleteIfUnused(photo: PhotoRef) {
        if (!photoInUse(photo)) photos?.delete(photo)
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
            foundAt = now()
            ui.update { it.copy(location = found) }
            planRoute()
        }
    }

    /**
     * Back on Home (after a trip, or after a while away): a position over [STALE_AFTER_MILLIS] old is found again,
     * so the summary isn't from where the person used to be.
     */
    fun refreshLocationIfStale() {
        if (ui.value.location !is LocationState.Found || now() - foundAt <= STALE_AFTER_MILLIS) return
        // locate() only looks once per visit; this is a new visit. The summary is planned again from the new spot.
        ui.update { it.copy(location = LocationState.NotAsked) }
        locate()
    }

    /** The participant said no to location, so the summary explains how to turn it on. */
    fun locationDenied() {
        locateJob?.cancel()
        ui.update { it.copy(location = LocationState.Off) }
    }

    /** Try again after "Can't check right now." */
    fun retryRoute() = planRoute()

    fun save(place: Place) {
        viewModelScope.launch { storeLock.withLock { store.save(place) } }
    }

    /** the first tap asks inside the sheet (design rule 3: no popups), [remove] does it. */
    fun askToRemove(confirming: Boolean) {
        ui.update { it.copy(confirmingRemove = confirming) }
    }

    /** Removing the open place goes back to the list: its sheet would offer Start for a place that's gone. */
    fun remove(place: Place) {
        if (places.isBundled(place.id)) return
        photoJob?.cancel()
        // Closed directly (not through select), so the photo isn't also deleted as an unsaved place's.
        if (ui.value.selected?.id == place.id) {
            searchJob?.cancel()
            ui.update {
                it.copy(selected = null, confirmingRemove = false, route = RouteState.Idle, photoFailed = false)
            }
            routeJob?.cancel()
        } else {
            ui.update { it.copy(confirmingRemove = false) }
        }
        // Storage only, nothing on screen: off the main thread.
        viewModelScope.launch(Dispatchers.Default) {
            storeLock.withLock { store.delete(place.id) }
            place.photo?.let { deleteIfUnused(it) }
        }
    }

    private fun planRoute() {
        routeJob?.cancel()
        val current = ui.value
        val place = current.selected ?: return
        val here = (current.location as? LocationState.Found)?.at ?: return
        ui.update { it.copy(route = RouteState.Loading) }
        routeJob = viewModelScope.launch {
            val result = routes.summaryOrUnavailable(here, place)
            // By id: the place may have changed meanwhile (a new photo), and the answer is still for it.
            ui.update { if (it.selected?.id == place.id) it.copy(route = result.toRouteState()) else it }
        }
    }

    private data class Ui(
        val query: String = "",
        val selected: Place? = null,
        val location: LocationState = LocationState.NotAsked,
        val route: RouteState = RouteState.Idle,
        val confirmingRemove: Boolean = false,
        val addresses: AddressSearch = AddressSearch.Idle,
        val photoFailed: Boolean = false,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val MIN_ADDRESS_CHARS = 3
        const val TYPING_PAUSE_MILLIS = 400L
        const val STALE_AFTER_MILLIS = 2 * 60 * 1000L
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
    /** addresses matching [query]. */
    val addresses: AddressSearch = AddressSearch.Idle,
    /** this device can keep photos (not the browser). */
    val canAddPhotos: Boolean = false,
    /** The last photo couldn't be read or kept. */
    val photoFailed: Boolean = false,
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

    /** Up to five, best first; empty means none were found. */
    data class Found(val matches: List<PlaceSuggestion>) : AddressSearch

    data object Failed : AddressSearch

    /** This build can't look addresses up (no search service). */
    data object Unavailable : AddressSearch
}
