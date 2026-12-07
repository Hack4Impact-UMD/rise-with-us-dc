package org.hack4impact.risedc.recipes.cooking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore

/**
 * ViewModel for Settings (`RecipesRoute.StaffSettings`): exposes and persists cooking preferences,
 * including instruction audio autoplay.
 */
class SettingsViewModel(private val preferencesStore: RecipePreferencesStore) : ViewModel() {
    val state: StateFlow<SettingsState> = preferencesStore.observePreferences()
        .map { prefs -> SettingsState(loading = false, autoplayAudio = prefs.autoplayAudio) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsState())

    fun setAutoplayAudio(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setAutoplayAudio(enabled)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

data class SettingsState(val loading: Boolean = true, val autoplayAudio: Boolean = true)
