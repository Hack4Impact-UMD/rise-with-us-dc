package org.hack4impact.risedc.core.data.recipes

import org.hack4impact.risedc.core.data.grocery.GroceryCatalog
import org.hack4impact.risedc.core.data.grocery.addRecipe
import org.hack4impact.risedc.core.data.grocery.toGroceryItem
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.model.keyOf
import org.hack4impact.risedc.core.data.sticker.InUseStickers
import org.hack4impact.risedc.core.data.sticker.StickerCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BundledRecipesTest {
    private val all = BundledRecipes.all

    @Test
    fun idsAreUniqueAndEveryRecipeIsAPublishedCookbookRecipe() {
        assertEquals(4, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        for (recipe in all) {
            assertEquals(RecipeSource.COOKBOOK, recipe.source, recipe.id)
            assertEquals(RecipeStatus.PUBLISHED, recipe.status, recipe.id)
        }
    }

    @Test
    fun everyStepActionIsACompleteCallWithTheVerbsOwnTileAndTheRecipesItems() {
        for (recipe in all) {
            val items = recipe.ingredients.map { it.name to it.imageId } + recipe.utensils.map { it.name to it.imageId }
            recipe.steps.forEachIndexed { i, step ->
                val action = step.action ?: return@forEachIndexed // a step may show only its plain picture
                val verb = assertNotNull(action.verb, "${recipe.id} step $i: unknown verb ${action.verbName}")
                assertEquals(verb.stickerId, step.imageId, "${recipe.id} step $i: imageId is the verb's tile")
                val inputs = assertNotNull(action.inputsInOrder(), "${recipe.id} step $i is missing an input")
                for ((_, item) in inputs) {
                    // The input names one of the recipe's items; its picture is that item's, an in-use one, or
                    // the recipe's own dish (what is in the cup or bowl so far, for the toppings to go on).
                    val own = items.filter { it.first == item.name }.map { it.second }
                    assertTrue(own.isNotEmpty(), "${recipe.id} step $i: ${item.name} isn't the recipe's")
                    assertTrue(
                        item.imageId in own || item.imageId in InUseStickers.ids || item.imageId == recipe.imageId,
                        "${recipe.id} step $i: ${item.name}'s picture is neither its own, an in-use one nor the dish",
                    )
                }
            }
        }
    }

    @Test
    fun everyRecipeHasIngredientsAndSteps() {
        for (recipe in all) {
            assertTrue(recipe.ingredients.isNotEmpty(), "${recipe.id} has no ingredients")
            assertTrue(recipe.steps.isNotEmpty(), "${recipe.id} has no steps")
        }
    }

    @Test
    fun everyImageIdIsAStickerOfTheRightKind() {
        val missing = buildList {
            for (r in all) {
                r.imageId?.let { if (it !in StickerCatalog.dishes) add("${r.id} dish $it") }
                r.ingredients.mapNotNull { it.imageId }.filterNot { it in StickerCatalog.ingredients }
                    .forEach { add("${r.id} ingredient $it") }
                r.utensils.mapNotNull { it.imageId }.filterNot { it in StickerCatalog.utensils }
                    .forEach { add("${r.id} utensil $it") }
                for (step in r.steps) {
                    step.imageId?.let { if (it !in StickerCatalog.steps) add("${r.id} step $it") }
                    step.ingredients.mapNotNull { it.imageId }.filterNot { it in StickerCatalog.ingredients }
                        .forEach { add("${r.id} step ingredient $it") }
                    step.utensils.mapNotNull { it.imageId }.filterNot { it in StickerCatalog.utensils }
                        .forEach { add("${r.id} step utensil $it") }
                }
            }
        }
        assertTrue(missing.isEmpty(), "Not in StickerCatalog: $missing")
    }

    @Test
    fun everyIngredientSectionMatchesItsSticker() {
        for (ingredient in all.flatMap { it.ingredients }) {
            val id = ingredient.imageId ?: continue
            assertEquals(StickerCatalog.ingredients.getValue(id).storeSection, ingredient.storeSection, ingredient.name)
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
    fun stepItemsAreTheRecipesOwnItems() {
        for (r in all) {
            val ingredients = r.ingredients.map { it.name }.toSet()
            val utensils = r.utensils.map { it.name }.toSet()
            for (step in r.steps) {
                assertTrue(ingredients.containsAll(step.ingredients.map { it.name }), step.instruction)
                assertTrue(utensils.containsAll(step.utensils.map { it.name }), step.instruction)
            }
        }
    }

    @Test
    fun cerealAndCheeseAndCrackersAreAsTheCookbookHasThem() {
        val cereal = BundledRecipes.bowlOfCereal
        assertEquals(5, cereal.minutes)
        assertEquals(listOf("Cereal", "Milk", "Berries"), cereal.ingredients.map { it.name })
        assertEquals(listOf("Bowl", "Spoon"), cereal.utensils.map { it.name })
        assertEquals(
            listOf("Pour cereal into bowl", "Pour milk into bowl", "Add berries or toppings (optional)"),
            cereal.steps.map { it.instruction },
        )

        val cheese = BundledRecipes.cheeseAndCrackers
        assertEquals(5, cheese.minutes)
        assertEquals(listOf("Crackers", "Cheese slices"), cheese.ingredients.map { it.name })
        assertEquals(listOf("Container"), cheese.utensils.map { it.name })
        assertEquals(
            listOf(
                "Take off container lid",
                "Put cracker inside",
                "Put cheese slice inside",
                "Alternate crackers and cheese until container is full",
                "Put on container lid",
            ),
            cheese.steps.map { it.instruction },
        )
        assertTrue(cheese.steps.all { it.safety.isEmpty() })
    }

    @Test
    fun addingBothRecipesGivesEveryIngredientOnce() {
        val list =
            GroceryList(id = "list")
                .addRecipe(BundledRecipes.toastJelly)
                .addRecipe(BundledRecipes.yogurtParfait)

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
        val items = GroceryList(id = "list", items = listOf(bread)).addRecipe(BundledRecipes.toastJelly).items

        assertEquals(listOf("Bread", "Jelly"), items.map { it.name })
        assertEquals(2, items.first().quantity)
        assertEquals("1 loaf", items.first().amount)
    }
}
