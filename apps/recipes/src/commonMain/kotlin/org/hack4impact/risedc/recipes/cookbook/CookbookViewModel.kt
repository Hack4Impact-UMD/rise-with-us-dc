package org.hack4impact.risedc.recipes.cookbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.SavedRecipeSource

/**
 * Edit Cookbook: the recipes saved on this device (handwritten, and saved from Snap & Cook), newest last, and
 * deleting one (three dots, Delete, then confirm).
 */
class CookbookViewModel(
    source: SavedRecipeSource,
    private val store: RecipeStore,
    private val progress: CookingProgressStore,
) : ViewModel() {
    private val pendingDelete = MutableStateFlow<Recipe?>(null)

    val state: StateFlow<CookbookState> =
        combine(source.observeSaved(), pendingDelete) { recipes, pending ->
            // A recipe that went meanwhile can't be asked about any more.
            CookbookState(loading = false, recipes = recipes, pendingDelete = pending?.takeIf { it in recipes })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CookbookState())

    /** Delete in a recipe's menu: asks first. */
    fun requestDelete(recipe: Recipe) {
        pendingDelete.value = recipe
    }

    fun cancelDelete() {
        pendingDelete.value = null
    }

    /**
     * Deletes the recipe asked about, everywhere it shows (Edit Cookbook, Recipes, Meals to Make), and forgets its
     * Keep cooking step. Grocery lists made from it keep their items: they hold copies, not the recipe.
     */
    fun confirmDelete() {
        val doomed = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch {
            // Finishes even if the screen goes straight away.
            withContext(NonCancellable) {
                store.delete(doomed.id)
                progress.clearProgressIf(doomed.id)
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/** [pendingDelete]: the recipe the delete question is about, while it shows. */
data class CookbookState(
    val loading: Boolean = true,
    val recipes: List<Recipe> = emptyList(),
    val pendingDelete: Recipe? = null,
)
