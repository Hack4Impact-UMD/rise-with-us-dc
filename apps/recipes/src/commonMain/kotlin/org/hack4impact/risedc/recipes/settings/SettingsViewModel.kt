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
import org.hack4impact.risedc.recipes.snap.SnapAccess
import org.hack4impact.risedc.recipes.snap.SnapAvailability

data class SettingsState(val readStepsAloud: Boolean, val snapAndCook: SnapSetting)

/** What Settings shows for Snap & Cook. */
sealed interface SnapSetting {
    /** A switch, [on] or off. */
    data class Switch(val on: Boolean) : SnapSetting

    /** This build doesn't have it yet: the row says so, and there is nothing to switch. */
    data object NotReady : SnapSetting

    /** There is no camera, so nothing leads to it: no row at all. */
    data object Hidden : SnapSetting
}

/** The Recipes settings, saved as soon as a switch is tapped. */
class SettingsViewModel(private val preferences: RecipePreferencesStore, private val snap: SnapAccess) : ViewModel() {
    /** Null until the saved settings are read, so a switch never shows the wrong side first. */
    val state: StateFlow<SettingsState?> = preferences.observePreferences()
        .map { SettingsState(it.readStepsAloud, snapSetting(on = it.snapAndCook)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setReadStepsAloud(enabled: Boolean) = save { preferences.setReadStepsAloud(enabled) }

    /** Does nothing where there is no switch. */
    fun setSnapAndCook(enabled: Boolean) {
        if (snap.offered) save { preferences.setSnapAndCook(enabled) }
    }

    private fun snapSetting(on: Boolean): SnapSetting = when (snap.availability) {
        SnapAvailability.Offered -> SnapSetting.Switch(on)
        SnapAvailability.NotReady -> SnapSetting.NotReady
        SnapAvailability.NoCamera -> SnapSetting.Hidden
    }

    /** Finishes the write even if Back is tapped straight after the switch. */
    private fun save(write: suspend () -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { write() } }
    }
}
