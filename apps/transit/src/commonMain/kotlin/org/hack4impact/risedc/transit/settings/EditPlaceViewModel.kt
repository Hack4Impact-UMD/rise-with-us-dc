package org.hack4impact.risedc.transit.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.PlaceSearch
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.PlaceSuggestion
import org.hack4impact.risedc.transit.home.AddressSearch
import org.hack4impact.risedc.transit.photos.PlacePhotoStore

/**
 * Settings' Add Location / Edit Location (Figma "Add Pinned Location"): a saved place's title, meal type, address
 * and photo. [placeId] null adds a new place.
 *
 * The address is picked from OpenStreetMap's matches (Photon), which gives the position a trip needs; typing
 * again means picking again. Photos picked here and then replaced or never saved are deleted (any the app was
 * closed on are cleaned up at the next start, by TransitStartup).
 */
@Suppress("TooManyFunctions") // one small function per field
class EditPlaceViewModel(
    private val placeId: String?,
    private val store: PlaceStore,
    private val newId: () -> String,
    /** Address search (Photon); null in tests that don't use it. */
    private val search: PlaceSearch? = null,
    private val photos: PlacePhotoStore? = null,
    /** True while a trip or another place still shows this photo, so it isn't deleted under it. */
    private val photoInUse: suspend (PhotoRef) -> Boolean = { false },
) : ViewModel() {
    private val ui = MutableStateFlow(EditPlaceState(loading = placeId != null, canAddPhotos = photos?.canKeep == true))
    val state: StateFlow<EditPlaceState> = ui.asStateFlow()

    /** The place as stored when the screen opened; null when adding. */
    private var original: Place? = null
    private var searchJob: Job? = null
    private var photoJob: Job? = null

    init {
        if (placeId != null) {
            viewModelScope.launch {
                val place = store.get(placeId)
                original = place
                ui.update {
                    if (place == null) {
                        it.copy(loading = false, missing = true)
                    } else {
                        it.copy(
                            loading = false,
                            name = place.name,
                            mealType = place.mealType,
                            address = place.address ?: place.name,
                            at = LatLng(place.lat, place.lng),
                            photo = place.photo,
                        )
                    }
                }
            }
        }
    }

    fun setName(text: String) = ui.update { it.copy(name = text) }

    /** Null is no meal type: it's optional in the design. */
    fun setMealType(type: MealType?) = ui.update { it.copy(mealType = type) }

    /** Typing a new address forgets the picked one's position, so a match must be picked again. */
    fun setAddress(text: String) {
        ui.update { it.copy(address = text, at = null) }
        findAddresses(text, waitFirst = true)
    }

    /** The keyboard's Search, or Try again: picks the only match, otherwise searches now. */
    fun searchAddress() {
        val found = (ui.value.addresses as? AddressSearch.Found)?.matches.orEmpty()
        if (found.size == 1) pickAddress(found.single()) else findAddresses(ui.value.address, waitFirst = false)
    }

    /** The match's address and position; its name too, when no title is typed yet. */
    fun pickAddress(match: PlaceSuggestion) {
        searchJob?.cancel()
        ui.update {
            it.copy(
                address = match.address ?: match.name,
                at = LatLng(match.lat, match.lng),
                name = it.name.ifBlank { match.name },
                addresses = AddressSearch.Idle,
            )
        }
    }

    // Waits for a pause in typing, so each key doesn't cost a call (as on Home).
    private fun findAddresses(typed: String, waitFirst: Boolean) {
        searchJob?.cancel()
        val text = typed.trim()
        val search = search
        when {
            search == null -> ui.update { it.copy(addresses = AddressSearch.Unavailable) }
            text.length < MIN_ADDRESS_CHARS -> ui.update { it.copy(addresses = AddressSearch.Idle) }
            else -> {
                ui.update { it.copy(addresses = AddressSearch.Searching) }
                searchJob = viewModelScope.launch {
                    if (waitFirst) delay(TYPING_PAUSE_MILLIS)
                    val matches = search.suggest(text)
                    ui.update {
                        it.copy(addresses = if (matches == null) AddressSearch.Failed else AddressSearch.Found(matches))
                    }
                }
            }
        }
    }

    /** [picked] (camera or file) becomes the photo; [fromCamera] is the camera's own temporary file. */
    fun addPhoto(picked: PlatformFile, fromCamera: Boolean = false) {
        val photos = photos ?: return
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            val kept = photos.keep(picked, temporary = fromCamera)
            if (kept == null) {
                photoFailed()
            } else {
                replacePhoto(kept)
            }
        }
    }

    /** The photo couldn't be taken or kept (no camera, a file that isn't a picture). */
    fun photoFailed() = ui.update { it.copy(photoFailed = true) }

    fun removePhoto() {
        photoJob?.cancel()
        replacePhoto(null)
    }

    // A photo picked here and replaced before Save is deleted now; the stored one only once the change is saved.
    private fun replacePhoto(photo: PhotoRef?) {
        val previous = ui.value.photo
        ui.update { it.copy(photo = photo, photoFailed = false) }
        if (previous != null && previous != original?.photo) discard(previous)
    }

    fun save() {
        val now = ui.value
        val at = now.at
        if (!now.canSave || at == null) return
        ui.update { it.copy(saving = true) }
        viewModelScope.launch {
            val place = Place(
                id = placeId ?: newId(),
                name = now.name.trim(),
                lat = at.lat,
                lng = at.lng,
                photo = now.photo,
                address = now.address.trim(),
                mealType = now.mealType,
            )
            store.save(place)
            original?.photo?.takeIf { it != place.photo }?.let(::discard)
            original = place
            ui.update { it.copy(saving = false, saved = true) }
        }
    }

    // Storage only, off the main thread; kept if a trip or another place still shows it.
    private fun discard(photo: PhotoRef) {
        viewModelScope.launch(Dispatchers.Default) { if (!photoInUse(photo)) photos?.delete(photo) }
    }

    private companion object {
        const val MIN_ADDRESS_CHARS = 3
        const val TYPING_PAUSE_MILLIS = 400L
    }
}

data class EditPlaceState(
    /** Reading the place being edited. */
    val loading: Boolean = false,
    /** The place being edited is gone (removed from Home meanwhile). */
    val missing: Boolean = false,
    val name: String = "",
    val mealType: MealType? = null,
    /** The address box's text. */
    val address: String = "",
    /** The picked address's position; null until one is picked. */
    val at: LatLng? = null,
    val addresses: AddressSearch = AddressSearch.Idle,
    val photo: PhotoRef? = null,
    /** This device can keep photos (not the browser). */
    val canAddPhotos: Boolean = false,
    val photoFailed: Boolean = false,
    val saving: Boolean = false,
    /** Written to the device: the screen closes. */
    val saved: Boolean = false,
) {
    /** The design's required fields: a title, a picked address, and a photo where photos can be kept. */
    val canSave: Boolean
        get() = !loading &&
            !missing &&
            !saving &&
            !saved &&
            name.isNotBlank() &&
            at != null &&
            (photo != null || !canAddPhotos)
}
