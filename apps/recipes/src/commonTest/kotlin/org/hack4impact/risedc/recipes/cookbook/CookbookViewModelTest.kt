package org.hack4impact.risedc.recipes.cookbook

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.grocery.GroceryListStore
import org.hack4impact.risedc.core.data.grocery.addRecipe
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.SavedRecipeSource
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.core.data.recipes.publishedMeals
import org.hack4impact.risedc.core.data.recipes.savedRecipes
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.clock
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.noBundledRecipes
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.recipe
import org.hack4impact.risedc.recipes.groceries.GroceryDraftViewModel
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CookbookViewModelTest : MainDispatcherTest() {
    private val settings = MapSettings()
    private val store = RecipeStore(settings, RiseJson)
    private val progress = CookingProgressStore(settings, RiseJson)

    private fun viewModel(source: SavedRecipeSource = store.savedRecipes(noBundledRecipes)) =
        CookbookViewModel(source, store, progress).clearedAfterTest()

    @Test
    fun listsTheSavedRecipesAndFollowsNewOnes() = runTest {
        val saved = MutableStateFlow(listOf(recipe("a")))
        val vm = viewModel(SavedRecipeSource { saved })

        assertEquals(listOf("a"), vm.state.first { !it.loading }.recipes.map(Recipe::id))

        saved.value = listOf(recipe("a"), recipe("b"))
        assertEquals(listOf("a", "b"), vm.state.first { it.recipes.size == 2 }.recipes.map(Recipe::id))
    }

    @Test
    fun handwrittenAndSavedSnapRecipesAreBothListed() = runTest {
        store.save(recipe("handwritten"))
        store.save(recipe("snapped").copy(source = RecipeSource.GENERATED))
        val vm = viewModel()
        assertEquals(listOf("handwritten", "snapped"), vm.state.first { !it.loading }.recipes.map(Recipe::id))
    }

    @Test
    fun deleteAsksFirstThenRemovesTheRecipeEverywhereAndItsProgress() = runTest {
        val snapped = recipe("snapped", "Bread").copy(source = RecipeSource.GENERATED)
        store.save(recipe("kept"))
        store.save(snapped)
        progress.saveProgress("snapped", 1)
        val vm = viewModel()
        vm.state.first { it.recipes.size == 2 }

        vm.requestDelete(snapped)
        assertEquals(snapped, vm.state.first { it.pendingDelete != null }.pendingDelete)
        vm.cancelDelete()
        assertNull(vm.state.first { it.pendingDelete == null }.pendingDelete)
        assertEquals(2, store.observeAll().first().size)

        vm.requestDelete(snapped)
        vm.confirmDelete()
        assertEquals(listOf("kept"), vm.state.first { it.recipes.size == 1 }.recipes.map(Recipe::id))
        assertNull(store.get("snapped"))
        assertEquals(listOf("kept"), store.publishedMeals(noBundledRecipes).observeMeals().first().map { it.id })
        assertNull(progress.getProgress())
    }

    @Test
    fun deletingKeepsAnotherRecipesProgress() = runTest {
        val doomed = recipe("doomed")
        store.save(doomed)
        progress.saveProgress("other", 2)
        val vm = viewModel()
        vm.state.first { it.recipes.isNotEmpty() }
        vm.requestDelete(doomed)
        vm.confirmDelete()
        vm.state.first { it.recipes.isEmpty() }
        assertEquals("other", progress.getProgress()?.recipeId)
    }

    @Test
    fun aGroceryListMadeEarlierKeepsItsItems() = runTest {
        val snapped = recipe("snapped", "Bread", "Jam").copy(source = RecipeSource.GENERATED)
        store.save(snapped)
        val lists = GroceryListStore(settings, RiseJson)
        lists.save(GroceryList("list").addRecipe(snapped))
        val vm = viewModel()
        vm.state.first { it.recipes.isNotEmpty() }
        vm.requestDelete(snapped)
        vm.confirmDelete()
        vm.state.first { it.recipes.isEmpty() }

        // Use Last-Made List copies the saved list's items; it never looks the recipe up again.
        val draft = GroceryDraftViewModel(
            RecipesRoute.GroceryDraft(fromListId = "list"),
            store.lookup(noBundledRecipes),
            lists,
            clock,
            newId = { "new" },
        ).clearedAfterTest()
        assertEquals(listOf("Bread", "Jam"), draft.state.first { !it.loading }.items.map { it.name })
    }
}
