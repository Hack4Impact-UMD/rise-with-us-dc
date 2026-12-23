package org.hack4impact.risedc.recipes.groceries

import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.grocery.GroceryCatalog
import org.hack4impact.risedc.core.data.grocery.GroceryListStore
import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.keyOf
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.clock
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.ids
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.lookupOf
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.recipe
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroceryDraftViewModelTest : MainDispatcherTest() {
    private val store = GroceriesTestData.store()
    private val toast = recipe("toast", "Bread", "Butter")
    private val sandwich = recipe("sandwich", "Bread", "Peanut butter", "Jelly")

    private suspend fun draft(
        start: RecipesRoute.GroceryDraft = RecipesRoute.GroceryDraft(recipeIds = listOf("toast", "sandwich")),
        store: GroceryListStore = this.store,
    ): GroceryDraftViewModel {
        val vm = GroceryDraftViewModel(start, lookupOf(toast, sandwich), store, clock, ids())
        vm.state.first { !it.loading }
        return vm
    }

    private fun GroceryDraftViewModel.item(name: String): GroceryItem = state.value.items.single { it.name == name }

    @Test
    fun fromMealsItemsFollowTheGivenOrderAndUnknownIdsAreSkipped() = runTest {
        val vm = draft(RecipesRoute.GroceryDraft(recipeIds = listOf("sandwich", "nope", "toast")))
        assertEquals(listOf("Bread", "Peanut butter", "Jelly", "Butter"), vm.state.value.items.map { it.name })
        assertEquals(2, vm.item("Bread").quantity)
    }

    @Test
    fun withNoMealsTheDraftIsEmpty() = runTest {
        assertTrue(draft(RecipesRoute.GroceryDraft()).state.value.items.isEmpty())
    }

    @Test
    fun fromALastMadeListTicksAreResetAndQuantitiesKept() = runTest {
        val old = GroceryList(
            "old",
            listOf(GroceryItem("Milk", "", gotIt = true, quantity = 3, imageId = "308"), GroceryItem("Bread", "")),
            createdAtMillis = 5,
        )
        store.save(old)
        val items = draft(RecipesRoute.GroceryDraft(fromListId = "old")).state.value.items
        assertEquals(listOf("Milk", "Bread"), items.map { it.name })
        assertTrue(items.none { it.gotIt })
        assertEquals(3, items.first().quantity)
        assertEquals("308", items.first().imageId)
    }

    @Test
    fun itemsAlreadyOnTheDraftCannotBeSelectedInTheSheet() = runTest {
        val vm = draft()
        val jelly = GroceryCatalog.entries.single { it.name == "Jelly" }
        vm.toggleInSheet(jelly.stickerId)
        assertTrue(vm.state.value.sheetSelection.isEmpty())
    }

    @Test
    fun addSelectedAddsAtQuantityOneAtTheEndAndClosesTheSheet() = runTest {
        val vm = draft()
        vm.openSheet()
        val milk = GroceryCatalog.entries.single { it.name == "Milk" }
        val apples = GroceryCatalog.entries.single { it.name == "Apples" }
        vm.toggleInSheet(milk.stickerId)
        vm.toggleInSheet(apples.stickerId)
        vm.addSelected()
        val s = vm.state.value
        // Catalog order, after the recipe items.
        assertEquals(listOf("Apples", "Milk"), s.items.takeLast(2).map { it.name })
        assertTrue(s.items.takeLast(2).all { it.quantity == 1 && it.amount == "" })
        assertTrue(s.sheetSelection.isEmpty())
        assertFalse(s.sheetOpen)
    }

    @Test
    fun selectionSurvivesClosingTheSheetAndIsClearedByAddNumbers() = runTest {
        val vm = draft()
        val milk = GroceryCatalog.entries.single { it.name == "Milk" }
        vm.openSheet()
        vm.toggleInSheet(milk.stickerId)
        vm.closeSheet()
        assertEquals(setOf(milk.stickerId), vm.state.value.sheetSelection)
        vm.onAddNumbers()
        assertTrue(vm.state.value.sheetSelection.isEmpty())
    }

    @Test
    fun theStepperStopsAtOneAndAtTheMaximum() = runTest {
        val vm = draft()
        val key = keyOf("Butter")
        vm.decrease(key)
        assertEquals(1, vm.item("Butter").quantity)
        repeat(GroceryItem.MAX_QUANTITY + 5) { vm.increase(key) }
        assertEquals(GroceryItem.MAX_QUANTITY, vm.item("Butter").quantity)
    }

    @Test
    fun cancellingADeleteKeepsTheItemAndConfirmingRemovesIt() = runTest {
        val vm = draft()
        vm.requestDelete(keyOf("Jelly"))
        assertEquals("Jelly", vm.state.value.pendingDelete?.name)
        vm.cancelDelete()
        assertNull(vm.state.value.pendingDelete)
        assertTrue(vm.state.value.items.any { it.name == "Jelly" })

        vm.requestDelete(keyOf("Jelly"))
        vm.confirmDelete()
        assertFalse(vm.state.value.items.any { it.name == "Jelly" })
        assertNull(vm.state.value.pendingDelete)
    }

    @Test
    fun nothingIsSavedBeforeMakeList() = runTest {
        val vm = draft()
        vm.increase(keyOf("Butter"))
        vm.requestDelete(keyOf("Jelly"))
        vm.confirmDelete()
        assertTrue(store.observeAll().first().isEmpty())
    }

    @Test
    fun makeListTwiceStoresOneList() = runTest {
        val vm = draft()
        vm.makeList()
        vm.makeList()
        // The list is in the store a moment before the ViewModel hears that it was saved.
        vm.state.first { it.savedListId != null }
        val saved = store.observeAll().first()
        assertEquals(1, saved.size)
        assertEquals(saved.single().id, vm.state.value.savedListId)
        assertFalse(vm.state.value.saving)
        assertEquals(GroceriesTestData.NOW, saved.single().createdAtMillis)
        assertEquals(vm.state.value.items, saved.single().items)
    }

    @Test
    fun aFailedSaveLetsMakeListBeTappedAgain() = runTest {
        val broken = object : Settings by MapSettings() {
            override fun putString(key: String, value: String) = throw IllegalStateException("storage full")
        }
        val vm = draft(store = GroceryListStore(broken, RiseJson))
        vm.makeList()
        vm.state.first { !it.saving }
        assertNull(vm.state.value.savedListId)
    }
}
