package org.hack4impact.risedc.recipes.cookbook

import org.hack4impact.risedc.core.data.model.StepVerb
import org.hack4impact.risedc.core.data.sticker.InUseStickers
import org.hack4impact.risedc.core.data.sticker.StickerCatalog
import org.hack4impact.risedc.core.ui.components.BundledStickers
import org.hack4impact.risedc.core.ui.components.StepTemplates
import org.hack4impact.risedc.recipes.recipe.stepTemplate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The microwave safety badge: a microwave with no time on its clock. */
private const val MICROWAVE_BADGE = "SAFE03"

/** The pictures and safety badges of the recipe files that ship. */
class BundledCookbookStepsTest {
    private val all = CookbookTestFiles.recipes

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

    @Test
    fun onlyBlendingAndTheBagelCutShowAPlainActionTile() {
        // The other tiles' own scenes hold a made-up food (a loaf being cut), which is wrong for the recipe's.
        // STEP33 is drawn as a bagel.
        val plain = all.flatMap { r -> r.steps.filter { it.action == null }.mapNotNull { it.imageId } }
        assertEquals(setOf("STEP10", "STEP33"), plain.filter { it.startsWith("STEP") }.toSet())
    }

    @Test
    fun blenderAndTopSliceStepsUseTheStickersDrawnForThem() {
        // Those tiles draw part of the blender over what's inside it, so any other sticker wouldn't line up.
        val blenders = (31..35).map { "P$it" }
        val openSandwiches = (25..27).map { "P$it" }
        val used = all.flatMap { it.steps }.mapNotNull { it.action }.filter { it.verb?.cookbookOnly == true }
        fun drawn(end: String, param: String) =
            used.filter { it.verbName.endsWith(end) }.map { it.inputsByName.getValue(param).imageId }

        assertEquals(emptyList(), drawn("_BLENDER", "INTO").filterNot { it in blenders })
        assertEquals(emptyList(), drawn("TOP_SLICE", "ONTO").filterNot { it in openSandwiches })
        assertEquals(setOf<String?>("P24"), drawn("TOP_SLICE", "FOOD").toSet())
    }
}
