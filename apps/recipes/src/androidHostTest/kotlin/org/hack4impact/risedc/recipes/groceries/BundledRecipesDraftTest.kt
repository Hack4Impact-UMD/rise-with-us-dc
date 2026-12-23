package org.hack4impact.risedc.recipes.groceries

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.recipes.cookbook.CookbookTestFiles
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.clock
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.ids
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BundledRecipesDraftTest : MainDispatcherTest() {
    private val lookup = RecipeStore(MapSettings(), RiseJson).lookup(CookbookTestFiles.source)

    @Test
    fun bothBundledMealsMakeADraftWhoseItemsTheSheetRecognises() = runTest {
        val start = RecipesRoute.GroceryDraft(
            recipeIds = listOf("bundled-toast-jelly", "bundled-yogurt-parfait"),
        )
        val vm = GroceryDraftViewModel(start, lookup, GroceriesTestData.store(), clock, ids())
        val items = vm.state.first { !it.loading }.items

        assertEquals(listOf("Bread", "Jelly", "Yogurt", "Granola", "Berries"), items.map { it.name })
        assertEquals(listOf("R01", "J02", "322", "R20", "111"), items.map { it.imageId })
        // Every catalog entry for these items is already on the draft, so the sheet won't tick it again.
        for (stickerId in listOf("R01", "J02", "322", "R20", "111")) vm.toggleInSheet(stickerId)
        assertTrue(vm.state.value.sheetSelection.isEmpty())
    }

    @Test
    fun everyBundledMealTogetherMakesADraftWhoseItemsTheSheetRecognises() = runTest {
        val start = RecipesRoute.GroceryDraft(recipeIds = CookbookTestFiles.recipes.map { it.id })
        val vm = GroceryDraftViewModel(start, lookup, GroceriesTestData.store(), clock, ids())
        val items = vm.state.first { !it.loading }.items

        val ingredients = CookbookTestFiles.recipes.flatMap { it.ingredients }
        assertEquals(ingredients.map { it.name }.distinct(), items.map { it.name })
        items.forEach { vm.toggleInSheet(it.imageId!!) }
        assertTrue(vm.state.value.sheetSelection.isEmpty())
    }
}
