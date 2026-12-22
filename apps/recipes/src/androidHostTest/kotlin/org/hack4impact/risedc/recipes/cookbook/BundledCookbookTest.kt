package org.hack4impact.risedc.recipes.cookbook

import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.grocery.GroceryCatalog
import org.hack4impact.risedc.core.data.grocery.addRecipe
import org.hack4impact.risedc.core.data.grocery.toGroceryItem
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.model.keyOf
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.sticker.StickerCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Transcribed but not shown (status DRAFT): the cookbook gives no time or setting for the toaster oven. When RISE
 * gives them, add them to the recipe, set it to PUBLISHED and take it out of here.
 */
internal val WAITING_ON_RISE = setOf("bundled-hot-sandwich-toasted-cheese", "bundled-quesadilla-cheese")

/** The recipe files that ship (composeResources/files/recipes). */
class BundledCookbookTest {
    private val all = CookbookTestFiles.recipes
    private val toastJelly = CookbookTestFiles.recipe("bundled-toast-jelly")
    private val yogurtParfait = CookbookTestFiles.recipe("bundled-yogurt-parfait")

    /** Stricter than the app: a misspelled field ("saftey") or enum value fails instead of being dropped. */
    private val strict = Json(RiseJson) {
        ignoreUnknownKeys = false
        coerceInputValues = false
    }

    @Test
    fun everyFileIsListedAndDecodesStrictly() {
        val onDisk = CookbookTestFiles.directory.listFiles()!!.map { it.name }
        assertEquals(COOKBOOK_FILES.map { "$it.json" }.sorted(), onDisk.sorted())
        val decoded = COOKBOOK_FILES.map { strict.decodeFromString<Recipe>(CookbookTestFiles.text(it)) }
        assertEquals(decoded, all)
        // Saved progress, grocery lists and favorites point at these ids, so a file's name gives its id away.
        assertEquals(COOKBOOK_FILES.map { "bundled-$it" }, all.map { it.id })
    }

    @Test
    fun theFourRecipesThatWereKotlinAreUnchanged() {
        assertEquals(HandCodedRecipes.all, HandCodedRecipes.all.map { CookbookTestFiles.recipe(it.id) })
    }

    @Test
    fun idsAreUniqueAndEveryRecipeIsAPublishedCookbookRecipe() {
        assertEquals(all.size, all.map { it.id }.toSet().size)
        for (recipe in all) {
            assertEquals(RecipeSource.COOKBOOK, recipe.source, recipe.id)
            val status = if (recipe.id in WAITING_ON_RISE) RecipeStatus.DRAFT else RecipeStatus.PUBLISHED
            assertEquals(status, recipe.status, recipe.id)
        }
    }

    @Test
    fun everyRecipeHasIngredientsAndSteps() {
        for (recipe in all) {
            assertTrue(recipe.ingredients.isNotEmpty(), "${recipe.id} has no ingredients")
            assertTrue(recipe.steps.isNotEmpty(), "${recipe.id} has no steps")
            assertTrue(recipe.steps.all { it.instruction.isNotBlank() }, "${recipe.id} has a blank step")
            assertTrue(recipe.mealTypes.isNotEmpty(), "${recipe.id} has no meal type")
            assertTrue(recipe.minutes > 0 && recipe.servings > 0, recipe.id)
            // Everything the checklist shows needs a picture and a name of its own.
            val checklist = recipe.ingredients.map { it.name to it.imageId } +
                recipe.utensils.map { it.name to it.imageId }
            assertTrue(checklist.all { it.second != null }, "${recipe.id} has an item with no picture")
            assertEquals(checklist.size, checklist.map { it.first }.toSet().size, "${recipe.id} has an item twice")
        }
    }

    /** The cookbook's own warnings, and the ones it leaves out; the four original recipes are kept as they were. */

    /** The microwave tile has 1:00 on its clock, so a step with another time can't use it. */

    @Test
    fun everyIngredientSectionMatchesItsSticker() {
        for (ingredient in all.flatMap { it.ingredients }) {
            val id = ingredient.imageId ?: continue
            val section = StickerCatalog.ingredients.getValue(id).storeSection
            // Some stickers have no section (Other): the recipe then says where the food is in the store.
            if (section != StoreSection.OTHER) assertEquals(section, ingredient.storeSection, ingredient.name)
            assertNotEquals(StoreSection.OTHER, ingredient.storeSection, ingredient.name)
        }
    }

    @Test
    fun everyIngredientHasAGroceryCatalogEntryWithTheSameKeyAndPicture() {
        val catalog = GroceryCatalog.entries.associateBy { keyOf(it.name) }
        for (ingredient in all.flatMap { it.ingredients }) {
            val entry = assertNotNull(catalog[keyOf(ingredient.name)], "No GroceryCatalog entry for ${ingredient.name}")
            assertEquals(entry.stickerId, ingredient.imageId, ingredient.name)
        }
    }

    @Test
    fun addingBothRecipesGivesEveryIngredientOnce() {
        val list =
            GroceryList(id = "list")
                .addRecipe(toastJelly)
                .addRecipe(yogurtParfait)

        assertEquals(
            listOf(
                Triple("Bread", "1 loaf", StoreSection.BAKERY),
                Triple("Jelly", "1 jar", StoreSection.PANTRY),
                Triple("Yogurt", "1 tub", StoreSection.DAIRY_AND_EGGS),
                Triple("Granola", "1 bag", StoreSection.PANTRY),
                Triple("Berries", "1 box", StoreSection.PRODUCE),
            ),
            list.items.map { Triple(it.name, it.amount, it.storeSection) },
        )
        assertTrue(list.items.all { it.quantity == 1 && !it.gotIt && it.fromRecipeIds.size == 1 })
    }

    @Test
    fun aRecipeItemMergesWithTheSameItemPickedByHand() {
        val bread = GroceryCatalog.entries.first { it.name == "Bread" }.toGroceryItem()
        val items = GroceryList(id = "list", items = listOf(bread)).addRecipe(toastJelly).items

        assertEquals(listOf("Bread", "Jelly"), items.map { it.name })
        assertEquals(2, items.first().quantity)
        assertEquals("1 loaf", items.first().amount)
    }
}
