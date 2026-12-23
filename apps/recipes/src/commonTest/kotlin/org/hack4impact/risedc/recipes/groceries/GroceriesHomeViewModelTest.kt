package org.hack4impact.risedc.recipes.groceries

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.publishedMeals
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.recipe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GroceriesHomeViewModelTest : MainDispatcherTest() {
    private val store = GroceriesTestData.store()
    private val meals = GroceriesTestData.FakeMeals(listOf(recipe("a"), recipe("b"), recipe("c")))

    private suspend fun home(): GroceriesHomeViewModel {
        val vm = GroceriesHomeViewModel(meals, store)
        vm.state.first { !it.loading }
        return vm
    }

    @Test
    fun withNoSavedListThereIsNoLastMadeList() = runTest {
        assertNull(home().state.value.lastMadeListId)
    }

    @Test
    fun lastMadeIsTheNewestList() = runTest {
        store.save(GroceryList("older", createdAtMillis = 1))
        store.save(GroceryList("newer", createdAtMillis = 2))
        val vm = home()
        assertEquals("newer", vm.state.first { it.lastMadeListId != null }.lastMadeListId)
    }

    @Test
    fun keepShoppingOffersTheNewestListUntilItIsFinished() = runTest {
        assertNull(home().state.value.keepShoppingListId)
        store.save(GroceryList("older", createdAtMillis = 1))
        store.save(GroceryList("newer", createdAtMillis = 2))
        val vm = home()
        assertEquals("newer", vm.state.first { it.keepShoppingListId != null }.keepShoppingListId)

        ShoppingListViewModel("newer", store).clearedAfterTest().finish()
        // The older list isn't offered instead, and the finished one can still be used again.
        val state = vm.state.first { it.keepShoppingListId == null }
        assertEquals("newer", state.lastMadeListId)
    }

    @Test
    fun ticksComeBackInGridOrder() = runTest {
        val vm = home()
        vm.toggle("c")
        vm.toggle("a")
        vm.toggle("b")
        vm.toggle("b")
        vm.state.first { it.checked == setOf("a", "c") }
        assertEquals(listOf("a", "c"), vm.selectedInGridOrder())
    }

    @Test
    fun onlyPublishedSavedRecipesAreMeals() = runTest {
        val recipes = RecipeStore(MapSettings(), RiseJson)
        recipes.save(recipe("published"))
        recipes.save(recipe("pending", status = RecipeStatus.PENDING))
        recipes.save(recipe("draft", status = RecipeStatus.DRAFT))
        assertEquals(
            listOf("published"),
            recipes.publishedMeals(GroceriesTestData.noBundledRecipes).observeMeals().first().map {
                it.id
            },
        )
    }
}
