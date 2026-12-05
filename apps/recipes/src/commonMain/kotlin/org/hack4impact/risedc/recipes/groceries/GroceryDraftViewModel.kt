package org.hack4impact.risedc.recipes.groceries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.grocery.GroceryCatalog
import org.hack4impact.risedc.core.data.grocery.GroceryCatalogEntry
import org.hack4impact.risedc.core.data.grocery.GroceryListStore
import org.hack4impact.risedc.core.data.grocery.addRecipe
import org.hack4impact.risedc.core.data.grocery.toGroceryItem
import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.key
import org.hack4impact.risedc.core.data.model.keyOf
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import kotlin.time.Clock

/**
 * The draft list behind Groceries screens 2–4 (Edit Shopping List, the Add Ingredient sheet and
 * Number of Ingredients). It lives in memory only; [makeList] is the one place it is saved.
 * Scoped to the [RecipesRoute.GroceryDraft] graph, so leaving the graph discards it.
 */
@Suppress("TooManyFunctions") // one small function per user action on three screens
class GroceryDraftViewModel(
    start: RecipesRoute.GroceryDraft,
    recipes: RecipeLookup,
    private val store: GroceryListStore,
    private val clock: Clock,
    newId: () -> String,
    /** What the sheet offers. */
    val catalog: List<GroceryCatalogEntry> = GroceryCatalog.entries,
) : ViewModel() {
    /** Fixed when the draft is created, so a repeated Make List saves the same list again (a no-op), not two lists. */
    private val listId = newId()

    private val _state = MutableStateFlow(DraftState())
    val state: StateFlow<DraftState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val items =
                if (start.fromListId != null) {
                    store.get(start.fromListId)?.items.orEmpty().map { it.copy(gotIt = false) }
                } else {
                    recipes.recipes(start.recipeIds)
                        .fold(GroceryList(listId)) { list, recipe -> list.addRecipe(recipe) }
                        .items
                }
            _state.update { it.copy(loading = false, items = items) }
        }
    }

    fun openSheet() = _state.update { it.copy(sheetOpen = true) }

    /** Closes the sheet but keeps its ticks, so they come back if it is reopened. */
    fun closeSheet() = _state.update { it.copy(sheetOpen = false) }

    fun setQuery(query: String) = _state.update { it.copy(query = query) }

    /** Ticks or unticks a catalog item in the sheet. Items already on the draft can't be ticked. */
    fun toggleInSheet(stickerId: String) = _state.update { s ->
        val entry = catalog.firstOrNull { it.stickerId == stickerId } ?: return@update s
        if (keyOf(entry.name) in s.itemKeys) return@update s
        val selection = if (stickerId in
            s.sheetSelection
        ) {
            s.sheetSelection - stickerId
        } else {
            s.sheetSelection + stickerId
        }
        s.copy(sheetSelection = selection)
    }

    /** Adds the ticked catalog items at the end (quantity 1), clears the ticks and the search, and closes the sheet. */
    fun addSelected() = _state.update { s ->
        val added = catalog
            .filter { it.stickerId in s.sheetSelection && keyOf(it.name) !in s.itemKeys }
            .map { it.toGroceryItem() }
        s.copy(items = s.items + added, sheetSelection = emptySet(), sheetOpen = false, query = "")
    }

    /** Leaving screen 2 forward discards any ticks left in the sheet. */
    fun onAddNumbers() = _state.update { it.copy(sheetSelection = emptySet(), sheetOpen = false, query = "") }

    fun requestDelete(key: String) = _state.update { s ->
        s.copy(pendingDelete = s.items.firstOrNull { it.key == key })
    }

    fun cancelDelete() = _state.update { it.copy(pendingDelete = null) }

    fun confirmDelete() = _state.update { s ->
        val doomed = s.pendingDelete ?: return@update s
        s.copy(items = s.items.filterNot { it.key == doomed.key }, pendingDelete = null)
    }

    fun increase(key: String) = changeQuantity(key, +1)

    fun decrease(key: String) = changeQuantity(key, -1)

    private fun changeQuantity(key: String, by: Int) = _state.update { s ->
        s.copy(
            items = s.items.map {
                if (it.key == key) it.copy(quantity = (it.quantity + by).coerceIn(1, GroceryItem.MAX_QUANTITY)) else it
            },
        )
    }

    /** Saves the draft as a new list and returns its id. Calling it again saves the same list again. */
    suspend fun makeList(): String {
        _state.update { it.copy(saving = true) }
        store.save(
            GroceryList(id = listId, items = state.value.items, createdAtMillis = clock.now().toEpochMilliseconds()),
        )
        return listId
    }
}

data class DraftState(
    val loading: Boolean = true,
    val items: List<GroceryItem> = emptyList(),
    val sheetOpen: Boolean = false,
    /** Sticker ids ticked in the sheet. */
    val sheetSelection: Set<String> = emptySet(),
    val query: String = "",
    /** The item waiting for the delete confirmation, or null. */
    val pendingDelete: GroceryItem? = null,
    /** True once Make List has been tapped, so it can't be tapped twice. */
    val saving: Boolean = false,
) {
    val itemKeys: Set<String> get() = items.mapTo(mutableSetOf()) { it.key }
}
