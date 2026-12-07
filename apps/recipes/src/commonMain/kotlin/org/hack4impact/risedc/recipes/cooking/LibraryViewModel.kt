package org.hack4impact.risedc.recipes.cooking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.MealSource

/**
 * ViewModel for the Recipe Library (`Library`) screen: observes published recipes (bundled + saved)
 * and any saved in-progress cooking session so the participant can tap "Keep cooking".
 */
class LibraryViewModel(meals: MealSource, private val progressStore: CookingProgressStore) : ViewModel() {
    val state: StateFlow<LibraryState> =
        combine(meals.observeMeals(), progressStore.observeProgress()) { recipes, progress ->
            val inProgress = progress?.let { saved ->
                val recipe = recipes.find { it.id == saved.recipeId }
                if (recipe != null && recipe.steps.isNotEmpty()) {
                    InProgressRecipe(
                        recipe = recipe,
                        stepIndex = saved.stepIndex.coerceIn(0, recipe.steps.lastIndex),
                    )
                } else {
                    null
                }
            }
            LibraryState(
                loading = false,
                recipes = recipes,
                inProgress = inProgress,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LibraryState())

    fun dismissProgress() {
        viewModelScope.launch {
            progressStore.clearProgress()
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

data class InProgressRecipe(val recipe: Recipe, val stepIndex: Int)

data class LibraryState(
    val loading: Boolean = true,
    val recipes: List<Recipe> = emptyList(),
    val inProgress: InProgressRecipe? = null,
)
