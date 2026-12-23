package org.hack4impact.risedc.recipes.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.core.data.snap.SnapAndCook

/** [snapAndCook] is null where Snap & Cook isn't available in this build: there is nothing to switch. */
data class SettingsState(val readStepsAloud: Boolean, val snapAndCook: Boolean?)

/** The Recipes settings, saved as soon as a switch is tapped. */
class SettingsViewModel(private val preferences: RecipePreferencesStore, private val snap: SnapAndCook) : ViewModel() {
    /** Null until the saved settings are read, so a switch never shows the wrong side first. */
    val state: StateFlow<SettingsState?> = preferences.observePreferences()
        .map { SettingsState(it.readStepsAloud, it.snapAndCook.takeIf { snap.isAvailable }) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setReadStepsAloud(enabled: Boolean) = save { preferences.setReadStepsAloud(enabled) }

    /** Does nothing where Snap & Cook isn't available. */
    fun setSnapAndCook(enabled: Boolean) {
        if (snap.isAvailable) save { preferences.setSnapAndCook(enabled) }
    }

    /** Finishes the write even if Back is tapped straight after the switch. */
    private fun save(write: suspend () -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { write() } }
    }
}
