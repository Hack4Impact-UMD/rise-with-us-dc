package org.hack4impact.risedc.recipes.groceries

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.clock
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.ids
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BundledRecipesDraftTest : MainDispatcherTest() {
    @Test
    fun bothBundledMealsMakeADraftWhoseItemsTheSheetRecognises() = runTest {
        val saved = RecipeStore(MapSettings(), RiseJson)
        val start = RecipesRoute.GroceryDraft(
            recipeIds = listOf(BundledRecipes.toastJelly.id, BundledRecipes.yogurtParfait.id),
        )
        val vm = GroceryDraftViewModel(start, saved.lookup(), GroceriesTestData.store(), clock, ids())
        val items = vm.state.first { !it.loading }.items

        assertEquals(listOf("Bread", "Jelly", "Yogurt", "Granola", "Berries"), items.map { it.name })
        assertEquals(listOf("R01", "J02", "322", "R20", "111"), items.map { it.imageId })
        // Every catalog entry for these items is already on the draft, so the sheet won't tick it again.
        for (stickerId in listOf("R01", "J02", "322", "R20", "111")) vm.toggleInSheet(stickerId)
        assertTrue(vm.state.value.sheetSelection.isEmpty())
    }

    @Test
    fun allFourBundledMealsMakeADraftWhoseItemsTheSheetRecognises() = runTest {
        val saved = RecipeStore(MapSettings(), RiseJson)
        val start = RecipesRoute.GroceryDraft(recipeIds = BundledRecipes.all.map { it.id })
        val vm = GroceryDraftViewModel(start, saved.lookup(), GroceriesTestData.store(), clock, ids())
        val items = vm.state.first { !it.loading }.items

        assertEquals(
            listOf("Bread", "Jelly", "Yogurt", "Granola", "Berries", "Cereal", "Milk", "Bananas", "Cheese", "Crackers"),
            items.map { it.name },
        )
    }
}
