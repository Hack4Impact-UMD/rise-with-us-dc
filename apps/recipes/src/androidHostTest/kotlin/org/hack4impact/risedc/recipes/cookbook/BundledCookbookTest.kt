package org.hack4impact.risedc.recipes.cookbook

import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.grocery.GroceryCatalog
import org.hack4impact.risedc.core.data.grocery.addRecipe
import org.hack4impact.risedc.core.data.grocery.toGroceryItem
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.StepVerb
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.model.keyOf
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.sticker.InUseStickers
import org.hack4impact.risedc.core.data.sticker.StickerCatalog
import org.hack4impact.risedc.core.ui.components.BundledStickers
import org.hack4impact.risedc.core.ui.components.StepTemplates
import org.hack4impact.risedc.recipes.recipe.stepTemplate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Transcribed but not shown (status DRAFT): the cookbook gives no time or setting for the toaster oven. When RISE
 * gives them, add them to the recipe, set it to PUBLISHED and take it out of here.
 */
private val WAITING_ON_RISE = setOf("bundled-hot-sandwich-toasted-cheese", "bundled-quesadilla-cheese")

/** The microwave safety badge: a microwave with no time on its clock. */
private const val MICROWAVE_BADGE = "SAFE03"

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
                    // a dish (what is in the cup or on the plate so far, for the toppings to go on).
                    val own = items.filter { it.first == item.name }.map { it.second }
                    assertTrue(own.isNotEmpty(), "${recipe.id} step $i: ${item.name} isn't the recipe's")
                    assertTrue(
                        item.imageId in own + InUseStickers.ids + StickerCatalog.dishes.keys,
                        "${recipe.id} step $i: ${item.name}'s picture is neither its own, an in-use one nor a dish",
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
                    val stepPicture = step.imageId
                    val plain = (step.ingredients + step.utensils).map { it.imageId } + r.imageId + MICROWAVE_BADGE
                    val fits = stepPicture in StickerCatalog.steps || (step.action == null && stepPicture in plain)
                    // No picture at all is only for a recipe that isn't shown yet.
                    val notDrawnYet = stepPicture == null && r.id in WAITING_ON_RISE
                    if (!fits && !notDrawnYet) add("${r.id} step picture $stepPicture")
                    step.ingredients.mapNotNull { it.imageId }.filterNot { it in StickerCatalog.ingredients }
                        .forEach { add("${r.id} step ingredient $it") }
                    step.utensils.mapNotNull { it.imageId }.filterNot { it in StickerCatalog.utensils }
                        .forEach { add("${r.id} step utensil $it") }
                }
            }
        }
        assertTrue(missing.isEmpty(), "Not in StickerCatalog: $missing")
    }

    /** The cookbook's own warnings, and the ones it leaves out; the four original recipes are kept as they were. */
    @Test
    fun hotAndSharpStepsHaveTheirBadges() {
        val hot = Regex("hot(?!dog)|microwave|toaster oven", RegexOption.IGNORE_CASE)
        val sharp = Regex("\\bcut\\b", RegexOption.IGNORE_CASE)
        for (recipe in all) {
            for (step in recipe.steps) {
                val expected = listOfNotNull(
                    "HOT".takeIf { hot.containsMatchIn(step.instruction) },
                    "SHARP".takeIf { sharp.containsMatchIn(step.instruction) },
                )
                assertTrue(step.safety.containsAll(expected), "${recipe.id}: ${step.instruction} needs $expected")
                assertTrue(step.safety.all { it == "HOT" || it == "SHARP" }, "${recipe.id}: ${step.safety}")
            }
        }
    }

    /** The microwave tile has 1:00 on its clock, so a step with another time can't use it. */
    @Test
    fun theMicrowaveTileIsOnlyForOneMinute() {
        val shown = all.flatMap { it.steps }.filter { it.imageId == StepVerb.MICROWAVE.stickerId }
        assertTrue(shown.all { "1 minute" in it.instruction }, shown.map { it.instruction }.toString())
    }

    @Test
    fun everyPictureIsBundled() {
        val shown = all.flatMap { recipe ->
            listOf(recipe.imageId) +
                recipe.ingredients.map { it.imageId } +
                recipe.utensils.map { it.imageId } +
                recipe.steps.flatMap { step ->
                    listOf(step.imageId) + (step.ingredients + step.utensils).map { it.imageId } +
                        step.action?.inputsByName?.values.orEmpty().map { it.imageId }
                }
        }
        assertEquals(emptyList(), shown.filterNotNull().filterNot { it in BundledStickers.ids }.distinct())
    }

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
        val cereal = CookbookTestFiles.recipe("bundled-bowl-of-cereal")
        assertEquals(5, cereal.minutes)
        assertEquals(listOf("Cereal", "Milk", "Berries"), cereal.ingredients.map { it.name })
        assertEquals(listOf("Bowl", "Spoon"), cereal.utensils.map { it.name })
        assertEquals(
            listOf("Pour cereal into bowl", "Pour milk into bowl", "Add berries or toppings (optional)"),
            cereal.steps.map { it.instruction },
        )

        val cheese = CookbookTestFiles.recipe("bundled-cheese-and-crackers")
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

    @Test
    fun everyStepWithAnActionIsDrawnAsATemplate() {
        for (recipe in all) {
            recipe.steps.forEachIndexed { i, step ->
                if (step.action != null) {
                    assertNotNull(stepTemplate(step), "${recipe.id} step $i falls back to its plain picture")
                }
            }
        }
    }

    @Test
    fun everyBundledStepsTintIsItsFoodsColour() {
        // A tinted slot (POUR's stream, SQUEEZE's sauce) with no colour for its food falls back to the tile's
        // own, such as blue milk; so every bundled one needs a colour in the script's FOOD_LOOKS.
        for (recipe in all) {
            recipe.steps.forEachIndexed { i, step ->
                val (verb, inputs) = stepTemplate(step) ?: return@forEachIndexed
                for (slot in StepTemplates.slots.getValue(verb).filter { it.tint != null }) {
                    val id = inputs.getValue(slot.name)
                    assertNotNull(StepTemplates.stickerColors[id], "${recipe.id} step $i: no colour for $id")
                }
            }
        }
    }
}
