package org.hack4impact.risedc.recipes.groceries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.hack4impact.risedc.core.data.grocery.GroceryListStore
import org.hack4impact.risedc.core.data.grocery.observeNewest
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.recipes.MealSource

/**
 * Groceries Home: the meals to pick from, which ones are ticked, and the newest saved list for "Keep Shopping" (until
 * Finish is tapped on it) and "Use Last-Made List". Ticks live here, so they survive rotation and coming back from the
 * draft, and reset when Groceries Home is opened fresh (a new back-stack entry gets a new ViewModel).
 */
class GroceriesHomeViewModel(meals: MealSource, store: GroceryListStore) : ViewModel() {
    private val checked = MutableStateFlow<Set<String>>(emptySet())

    val state: StateFlow<GroceriesHomeState> =
        combine(meals.observeMeals(), store.observeNewest(), checked) { recipes, newest, ticks ->
            GroceriesHomeState(
                loading = false,
                meals = recipes,
                checked = ticks,
                keepShoppingListId = newest?.takeUnless { it.finished }?.id,
                lastMadeListId = newest?.id,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), GroceriesHomeState())

    fun toggle(recipeId: String) = checked.update { if (recipeId in it) it - recipeId else it + recipeId }

    /** The ticked meals in grid order, whatever order they were ticked in. */
    fun selectedInGridOrder(): List<String> {
        val s = state.value
        return s.meals.map { it.id }.filter { it in s.checked }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

data class GroceriesHomeState(
    val loading: Boolean = true,
    val meals: List<Recipe> = emptyList(),
    val checked: Set<String> = emptySet(),
    /**
     * The newest saved list if Finish hasn't been tapped on it, or null (the button is hidden then). Only the newest:
     * making a new list replaces an older one that was never finished.
     */
    val keepShoppingListId: String? = null,
    /** The newest saved list, or null when there is none (the button is hidden then). */
    val lastMadeListId: String? = null,
)
