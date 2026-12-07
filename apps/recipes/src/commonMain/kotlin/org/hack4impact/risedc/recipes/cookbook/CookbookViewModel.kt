package org.hack4impact.risedc.recipes.cookbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.recipes.CustomRecipeSource

/** Edit Cookbook: the custom recipes saved on this device, newest last. */
class CookbookViewModel(source: CustomRecipeSource) : ViewModel() {
    val state: StateFlow<CookbookState> =
        source.observeCustom()
            .map { CookbookState(loading = false, recipes = it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CookbookState())

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

data class CookbookState(val loading: Boolean = true, val recipes: List<Recipe> = emptyList())
