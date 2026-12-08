package org.hack4impact.risedc.core.data.recipes

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.TestData
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals

class RecipeSourcesTest {
    private val saved = RecipeStore(MapSettings(), RiseJson)
    private val bundledIds = BundledRecipes.all.map { it.id }

    private fun recipe(id: String, status: RecipeStatus = RecipeStatus.PUBLISHED) =
        TestData.recipe(id).copy(status = status)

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

    @Test
    fun savedRecipesAreHandwrittenAndSavedSnapRecipesInSaveOrder() = runTest {
        assertEquals(emptyList(), saved.savedRecipes().observeSaved().first())

        saved.save(recipe("custom-1"))
        saved.save(recipe("snap").copy(source = RecipeSource.GENERATED))
        saved.save(recipe(BundledRecipes.toastJelly.id).copy(title = "Saved copy"))
        saved.save(recipe("custom-2"))

        assertEquals(
            listOf("custom-1", "snap", "custom-2"),
            saved.savedRecipes().observeSaved().first().map { it.id },
        )
    }
}
