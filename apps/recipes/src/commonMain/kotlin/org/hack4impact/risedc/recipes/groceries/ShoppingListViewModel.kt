package org.hack4impact.risedc.recipes.groceries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.data.grocery.GroceryListStore
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.toggled

/** Groceries screen 6. Every tick is saved at once, so the list survives the app being closed in the store. */
class ShoppingListViewModel(private val listId: String, private val store: GroceryListStore) : ViewModel() {
    val state: StateFlow<ShoppingListState> =
        store.observeAll()
            .map { lists ->
                lists.firstOrNull { it.id == listId }?.let { ShoppingListState.Loaded(it) }
                    ?: ShoppingListState.Missing
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ShoppingListState.Loading)

    /** Flips Got it! / Still looking on the item with [key]. Ticked items stay where they are. */
    fun toggle(key: String) {
        viewModelScope.launch { store.update(listId) { it.toggled(key) } }
    }

    /** Finish: the list is done, so Keep Shopping goes. Saving outlives this ViewModel, as Finish closes the screen. */
    fun finish() {
        viewModelScope.launch { withContext(NonCancellable) { store.update(listId) { it.copy(finished = true) } } }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

sealed interface ShoppingListState {
    data object Loading : ShoppingListState

    /** The list isn't in storage (for example after storage was cleared). */
    data object Missing : ShoppingListState

    data class Loaded(val list: GroceryList) : ShoppingListState
}
