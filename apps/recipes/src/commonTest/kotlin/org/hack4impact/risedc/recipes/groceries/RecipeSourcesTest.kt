package org.hack4impact.risedc.recipes.groceries

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.clock
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.ids
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.recipe
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecipeSourcesTest {
    private val saved = RecipeStore(MapSettings(), RiseJson)
    private val bundled = BundledRecipes.all
    private val bundledIds = bundled.map { it.id }

    @Test
    fun aFreshInstallOffersTheBundledRecipes() = runTest {
        assertEquals(bundledIds, saved.publishedMeals().observeMeals().first().map { it.id })
    }

    @Test
    fun bundledComeFirstThenPublishedSavedWithNoDuplicates() = runTest {
        saved.save(recipe("saved-1"))
        saved.save(recipe("draft", status = RecipeStatus.DRAFT))
        // Same id as a bundled recipe: left out, the bundled one wins.
        saved.save(recipe(BundledRecipes.toastJelly.id).copy(title = "Saved copy"))
        saved.save(recipe("saved-2"))

        val meals = saved.publishedMeals().observeMeals().first()

        assertEquals(bundledIds + listOf("saved-1", "saved-2"), meals.map { it.id })
        assertEquals(BundledRecipes.toastJelly, meals.first())
    }

    @Test
    fun lookupFindsBundledAndSavedInTheOrderAskedAndBundledWins() = runTest {
        saved.save(recipe("saved-1"))
        saved.save(recipe(BundledRecipes.yogurtParfait.id).copy(title = "Saved copy"))

        val found = saved.lookup().recipes(listOf("saved-1", "unknown", BundledRecipes.yogurtParfait.id))

        assertEquals(listOf(recipe("saved-1"), BundledRecipes.yogurtParfait), found)
    }
}

class BundledRecipesDraftTest : MainDispatcherTest() {
    @Test
    fun bothBundledMealsMakeADraftWhoseItemsTheSheetRecognises() = runTest {
        val saved = RecipeStore(MapSettings(), RiseJson)
        val start = RecipesRoute.GroceryDraft(recipeIds = BundledRecipes.all.map { it.id })
        val vm = GroceryDraftViewModel(start, saved.lookup(), GroceriesTestData.store(), clock, ids())
        val items = vm.state.first { !it.loading }.items

        assertEquals(listOf("Bread", "Jelly", "Yogurt", "Granola", "Berries"), items.map { it.name })
        assertEquals(listOf("R01", "J02", "322", "R20", "111"), items.map { it.imageId })
        // Every catalog entry for these items is already on the draft, so the sheet won't tick it again.
        for (stickerId in listOf("R01", "J02", "322", "R20", "111")) vm.toggleInSheet(stickerId)
        assertTrue(vm.state.value.sheetSelection.isEmpty())
    }
}
