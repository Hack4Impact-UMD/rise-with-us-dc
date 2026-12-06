package org.hack4impact.risedc.core.data.grocery

import org.hack4impact.risedc.core.data.TestData.ingredient
import org.hack4impact.risedc.core.data.TestData.item
import org.hack4impact.risedc.core.data.TestData.recipe
import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.StoreSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecipeToGroceryTest {
    @Test
    fun recipeWithNoIngredientsAddsNothing() {
        val list = GroceryList(id = "list", items = listOf(item("Bread")))
        assertEquals(list.items, list.addRecipe(recipe(ingredients = emptyList())).items)
    }

    @Test
    fun addingToEmptyListAddsEveryIngredientAsStillLooking() {
        val items = GroceryList(id = "list").addRecipe(recipe()).items

        assertEquals(listOf("Rice", "Black beans", "Onion"), items.map { it.name })
        assertTrue(items.none { it.gotIt })
    }

    @Test
    fun allNewItemsAreAddedAfterExistingOnes() {
        val list = GroceryList(id = "list", items = listOf(item("Bread")))
        assertEquals(listOf("Bread", "Rice", "Black beans", "Onion"), list.addRecipe(recipe()).items.map { it.name })
    }

    @Test
    fun manyRecipesCombineSharedIngredients() {
        val list =
            GroceryList(id = "list")
                .addRecipe(recipe(id = "r1", ingredients = listOf(ingredient("Eggs", "2"))))
                .addRecipe(recipe(id = "r2", ingredients = listOf(ingredient("eggs", "3"))))
                .addRecipe(recipe(id = "r3", ingredients = listOf(ingredient("EGGS ", "1"))))

        val eggs = list.items.single()
        assertEquals("2 + 3 + 1", eggs.amount)
        assertEquals(setOf("r1", "r2", "r3"), eggs.fromRecipeIds)
    }

    @Test
    fun duplicateIngredientsInsideOneRecipeAreMerged() {
        val salty = recipe(ingredients = listOf(ingredient("Salt", "1 tsp"), ingredient("salt", "1 pinch")))
        assertEquals("1 tsp + 1 pinch", GroceryList(id = "list").addRecipe(salty).items.single().amount)
    }

    @Test
    fun blankAmountsAreSkippedWhenCombining() {
        val list = GroceryList(id = "list", items = listOf(item("Salt", amount = "")))
        val salt = list.addRecipe(recipe(ingredients = listOf(ingredient("Salt", "1 tsp")))).items.single()
        assertEquals("1 tsp", salt.amount)
    }

    @Test
    fun alreadyCheckedItemGoesBackToStillLooking() {
        val list = GroceryList(id = "list", items = listOf(item("Onion", "2", gotIt = true)))
        val onion = list.addRecipe(recipe()).items.single { it.name == "Onion" }

        assertFalse(onion.gotIt)
        assertEquals("2 + 1", onion.amount)
    }

    @Test
    fun addingTheSameRecipeTwiceChangesNothing() {
        val once = GroceryList(id = "list").addRecipe(recipe())
        assertEquals(once, once.addRecipe(recipe()))
    }

    @Test
    fun reAddingAnEditedRecipeAddsOnlyItsNewIngredients() {
        val original = recipe(id = "r1")
        val edited = recipe(id = "r1", ingredients = original.ingredients + ingredient("Garlic", "2 cloves"))
        val list = GroceryList(id = "list").addRecipe(original).addRecipe(edited)

        assertEquals(listOf("Rice", "Black beans", "Onion", "Garlic"), list.items.map { it.name })
        assertEquals("1 bag", list.items.first().amount)
    }

    @Test
    fun checkedItemStaysCheckedWhenThereIsNothingMoreToBuy() {
        val list = GroceryList(id = "list", items = listOf(item("Salt", "1 tsp", gotIt = true)))
        val salt = list.addRecipe(recipe(ingredients = listOf(ingredient("Salt", "")))).items.single()

        assertTrue(salt.gotIt)
        assertEquals("1 tsp", salt.amount)
    }

    @Test
    fun mergeTakesTheRecipeSectionOverOther() {
        val list = GroceryList(id = "list", items = listOf(item("Eggs", section = StoreSection.OTHER)))
        val eggs = list.addRecipe(recipe(ingredients = listOf(ingredient("Eggs", "2", StoreSection.DAIRY_AND_EGGS))))
        assertEquals(StoreSection.DAIRY_AND_EGGS, eggs.items.single().storeSection)
    }

    @Test
    fun mergeKeepsASpecificSection() {
        val list = GroceryList(id = "list", items = listOf(item("Eggs", section = StoreSection.DAIRY_AND_EGGS)))
        val eggs = list.addRecipe(recipe(ingredients = listOf(ingredient("Eggs", "2", StoreSection.PRODUCE))))
        assertEquals(StoreSection.DAIRY_AND_EGGS, eggs.items.single().storeSection)
    }

    @Test
    fun inputListIsNotChanged() {
        val list = GroceryList(id = "list", items = listOf(item("Rice", "2 cups")))
        val before = list.copy()
        list.addRecipe(recipe())
        assertEquals(before, list)
    }
}

class RecipeToGroceryQuantityTest {
    private fun bread(recipeId: String) = recipe(id = recipeId, ingredients = listOf(ingredient("Bread", "1 loaf")))

    @Test
    fun newItemsStartAtOne() {
        assertTrue(GroceryList(id = "list").addRecipe(recipe()).items.all { it.quantity == 1 })
    }

    @Test
    fun twoRecipesSharingAnItemGiveQuantityTwo() {
        val list = GroceryList(id = "list").addRecipe(bread("r1")).addRecipe(bread("r2"))
        assertEquals(2, list.items.single().quantity)
    }

    @Test
    fun oneRecipeListingAnItemTwiceCountsOnce() {
        val salty = recipe(ingredients = listOf(ingredient("Salt", "1 tsp"), ingredient("salt", "1 pinch")))
        assertEquals(1, GroceryList(id = "list").addRecipe(salty).items.single().quantity)
    }

    @Test
    fun addingTheSameRecipeTwiceKeepsTheQuantity() {
        val once = GroceryList(id = "list").addRecipe(bread("r1")).addRecipe(bread("r2"))
        assertEquals(once, once.addRecipe(bread("r1")))
    }

    @Test
    fun quantityStopsAtTheMaximum() {
        val list = (1..21).fold(GroceryList(id = "list")) { acc, n -> acc.addRecipe(bread("r$n")) }
        assertEquals(GroceryItem.MAX_QUANTITY, list.items.single().quantity)
        assertEquals(21, list.items.single().fromRecipeIds.size)
    }

    @Test
    fun imageIdIsCopiedFromTheIngredient() {
        val items = GroceryList(id = "list").addRecipe(recipe()).items
        assertEquals(listOf("351", "287", null), items.map { it.imageId })
    }

    @Test
    fun mergeKeepsAnExistingPictureAndFillsAMissingOne() {
        val list = GroceryList(id = "list", items = listOf(item("Onion"), item("Rice", imageId = "352")))
        val merged = list.addRecipe(
            recipe(
                id = "r9",
                ingredients =
                recipe().ingredients + ingredient("Onion", "1", imageId = "1"),
            ),
        )
        assertEquals("1", merged.items.single { it.name == "Onion" }.imageId)
        assertEquals("352", merged.items.single { it.name == "Rice" }.imageId)
    }
}
