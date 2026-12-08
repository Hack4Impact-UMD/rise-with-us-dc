package org.hack4impact.risedc.recipes.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.recipes.MealSource

/** The Recipes list: the published recipes, in the order [MealSource] gives them (the cookbook's). */
class LibraryViewModel(meals: MealSource) : ViewModel() {
    val state: StateFlow<LibraryState> =
        meals.observeMeals()
            .map<List<Recipe>, LibraryState> { LibraryState(loading = false, recipes = it) }
            // A failed load shows a message, not an empty screen or a crash.
            .catch { emit(LibraryState(loading = false, failed = true)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LibraryState())

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

data class LibraryState(
    val loading: Boolean = true,
    val recipes: List<Recipe> = emptyList(),
    val failed: Boolean = false,
)
