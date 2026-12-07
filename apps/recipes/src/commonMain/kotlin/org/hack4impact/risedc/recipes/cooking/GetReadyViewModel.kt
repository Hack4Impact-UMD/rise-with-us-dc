package org.hack4impact.risedc.recipes.cooking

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
 * ViewModel for `GetReady` (Checklist screen): loads the selected recipe and tracks independent
 * check state for every ingredient and utensil. Checking everything highlights the primary button,
 * though cooking can always be started regardless of checked count.
 */
class GetReadyViewModel(private val recipeId: String, private val recipeLookup: RecipeLookup) : ViewModel() {
    private val _state = MutableStateFlow<GetReadyState>(GetReadyState.Loading)
    val state: StateFlow<GetReadyState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val recipe = recipeLookup.recipes(listOf(recipeId)).firstOrNull()
            _state.value = if (recipe == null) {
                GetReadyState.Missing
            } else {
                GetReadyState.Loaded(recipe = recipe)
            }
        }
    }

    fun toggleIngredient(index: Int) = toggleKey(ingredientKey(index))

    fun toggleUtensil(index: Int) = toggleKey(utensilKey(index))

    private fun toggleKey(key: String) {
        _state.update { current ->
            if (current !is GetReadyState.Loaded) return@update current
            val next = if (key in current.checkedKeys) {
                current.checkedKeys - key
            } else {
                current.checkedKeys + key
            }
            current.copy(checkedKeys = next)
        }
    }

    companion object {
        fun ingredientKey(index: Int): String = "ingredient:$index"
        fun utensilKey(index: Int): String = "utensil:$index"
    }
}

sealed interface GetReadyState {
    data object Loading : GetReadyState
    data object Missing : GetReadyState
    data class Loaded(val recipe: Recipe, val checkedKeys: Set<String> = emptySet()) : GetReadyState {
        private val totalChecklistItems: Int
            get() = recipe.ingredients.size + recipe.utensils.size

        val allChecked: Boolean
            get() = totalChecklistItems > 0 && checkedKeys.size >= totalChecklistItems
    }
}
