package org.hack4impact.risedc.recipes.recipe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.recipes.RecipeLookup

/**
 * One recipe's pages (task 17): the checklist and its steps. Owned by the checklist's back-stack entry
 * and shared by the steps above it, so the recipe loads once, a recipe opened fresh starts with nothing
 * ticked, and the ticks are still there when Back on the first step returns to the checklist.
 */
class RecipeViewModel(private val recipeId: String, private val lookup: RecipeLookup) : ViewModel() {
    private val _state = MutableStateFlow<RecipePageState>(RecipePageState.Loading)
    val state: StateFlow<RecipePageState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val recipe = runCatching { lookup.recipes(listOf(recipeId)).firstOrNull() }.getOrNull()
            _state.value = recipe?.let { RecipePageState.Ready(it) } ?: RecipePageState.Missing
        }
    }

    /** Ticks or unticks one ingredient or utensil. */
    fun toggle(item: ChecklistItem) = updateReady { it.copy(ticked = it.ticked.toggle(item), earlyTap = false) }

    /**
     * Cooking Instructions. Never a dead end: with everything ticked, or on a second tap, it goes on
     * (returns true); the first early tap only shows the reminder under the button.
     */
    fun startCooking(): Boolean {
        val ready = _state.value as? RecipePageState.Ready ?: return false
        val goOn = ready.allTicked || ready.earlyTap
        if (!goOn) _state.value = ready.copy(earlyTap = true)
        return goOn
    }

    private fun updateReady(change: (RecipePageState.Ready) -> RecipePageState.Ready) =
        _state.update { if (it is RecipePageState.Ready) change(it) else it }

    private fun Set<ChecklistItem>.toggle(item: ChecklistItem) = if (item in this) this - item else this + item
}

/** An ingredient or utensil on the checklist, by its place in the recipe (two can share a name). */
data class ChecklistItem(val kind: Kind, val index: Int) {
    enum class Kind { Ingredient, Utensil }
}

sealed interface RecipePageState {
    data object Loading : RecipePageState

    /** No recipe has this id (for example a saved one that was deleted). */
    data object Missing : RecipePageState

    /** [earlyTap]: Cooking Instructions was tapped before everything was ticked. */
    data class Ready(val recipe: Recipe, val ticked: Set<ChecklistItem> = emptySet(), val earlyTap: Boolean = false) :
        RecipePageState {
        val items: List<ChecklistItem>
            get() = recipe.ingredients.indices.map { ChecklistItem(ChecklistItem.Kind.Ingredient, it) } +
                recipe.utensils.indices.map { ChecklistItem(ChecklistItem.Kind.Utensil, it) }

        val allTicked: Boolean get() = ticked.containsAll(items)
    }
}
