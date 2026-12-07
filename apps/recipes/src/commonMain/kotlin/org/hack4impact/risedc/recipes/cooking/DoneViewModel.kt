package org.hack4impact.risedc.recipes.cooking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeLookup

/**
 * ViewModel for the completed recipe (`Done`) screen: loads the recipe summary and ensures
 * any saved cooking progress is cleared.
 */
class DoneViewModel(
    private val recipeId: String,
    private val recipeLookup: RecipeLookup,
    private val progressStore: CookingProgressStore,
) : ViewModel() {
    private val _state = MutableStateFlow<DoneState>(DoneState.Loading)
    val state: StateFlow<DoneState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            progressStore.clearProgress()
            val recipe = recipeLookup.recipes(listOf(recipeId)).firstOrNull()
            _state.value = if (recipe == null) DoneState.Missing else DoneState.Loaded(recipe)
        }
    }
}

sealed interface DoneState {
    data object Loading : DoneState
    data object Missing : DoneState
    data class Loaded(val recipe: Recipe) : DoneState
}
