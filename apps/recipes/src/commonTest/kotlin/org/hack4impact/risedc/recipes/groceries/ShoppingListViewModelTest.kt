package org.hack4impact.risedc.recipes.groceries

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.keyOf
import kotlin.test.Test
import kotlin.test.assertEquals

class ShoppingListViewModelTest : MainDispatcherTest() {
    private val store = GroceriesTestData.store()

    @Test
    fun aTickIsSavedAndSeenByANewViewModel() = runTest {
        store.save(GroceryList("list", listOf(GroceryItem("Milk", ""), GroceryItem("Bread", "")), createdAtMillis = 1))
        val vm = ShoppingListViewModel("list", store)
        vm.state.first { it is ShoppingListState.Loaded }
        vm.toggle(keyOf("Bread"))

        val again = ShoppingListViewModel("list", store)
        val loaded = again.state.first {
            it is ShoppingListState.Loaded && it.list.items[1].gotIt
        } as ShoppingListState.Loaded
        assertEquals(listOf(false, true), loaded.list.items.map { it.gotIt })
        assertEquals(listOf("Milk", "Bread"), loaded.list.items.map { it.name })
    }

    @Test
    fun aMissingListSaysSo() = runTest {
        val vm = ShoppingListViewModel("gone", store)
        assertEquals(ShoppingListState.Missing, vm.state.first { it != ShoppingListState.Loading })
    }
}
