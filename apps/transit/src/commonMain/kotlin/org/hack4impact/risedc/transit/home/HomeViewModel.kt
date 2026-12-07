package org.hack4impact.risedc.transit.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.PlaceStore

/** Transit Home: saved places filtered by the search text, and the place picked to go to. */
class HomeViewModel(private val places: PlaceStore, private val newId: () -> String) : ViewModel() {
    private val query = MutableStateFlow("")
    private val selected = MutableStateFlow<Place?>(null)

    val state: StateFlow<HomeState> =
        combine(places.observeAll(), query, selected) { saved, text, place ->
            HomeState(
                loading = false,
                hasSavedPlaces = saved.isNotEmpty(),
                places = saved.filter { it.name.contains(text.trim(), ignoreCase = true) },
                query = text,
                selected = place,
                selectedIsSaved = saved.any { it.id == place?.id },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), HomeState())

    fun setQuery(text: String) {
        query.value = text
    }

    fun select(place: Place?) {
        selected.value = place
    }

    /** Staff mode only: opens the typed address as an unsaved place. */
    fun searchAddress() {
        val address = query.value.trim()
        if (address.isEmpty()) return
        // TODO(maps): PlaceSearch (task 19). Until then every typed address points at downtown DC.
        selected.value = Place(newId(), address, DC_LAT, DC_LNG)
    }

    fun save(place: Place) {
        viewModelScope.launch { places.save(place) }
    }

    fun remove(place: Place) {
        viewModelScope.launch { places.delete(place.id) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val DC_LAT = 38.9072
        const val DC_LNG = -77.0369
    }
}

data class HomeState(
    val loading: Boolean = true,
    /** False shows the "ask staff" empty state; true with no [places] means the search matched nothing. */
    val hasSavedPlaces: Boolean = false,
    /** Saved places whose name contains [query]. */
    val places: List<Place> = emptyList(),
    val query: String = "",
    /** Null shows the list; otherwise the place's details with Start. */
    val selected: Place? = null,
    val selectedIsSaved: Boolean = false,
)
