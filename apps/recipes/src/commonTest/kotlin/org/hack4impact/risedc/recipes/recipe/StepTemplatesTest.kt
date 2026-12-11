package org.hack4impact.risedc.recipes.recipe

import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.model.StepAction
import org.hack4impact.risedc.core.data.model.StepItem
import org.hack4impact.risedc.core.data.model.StepParam
import org.hack4impact.risedc.core.data.model.StepVerb
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.data.sticker.InUseStickers
import org.hack4impact.risedc.core.ui.components.BundledStickers
import org.hack4impact.risedc.core.ui.components.StepTemplates
import org.hack4impact.risedc.core.ui.components.slotRect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The step templates (generated into core/ui by scripts/step-templates.py) match the step functions in core/data:
 * a template per verb, with a slot per parameter. If this fails, change TEMPLATES in the script to match
 * StepVerb and rerun it.
 */
class StepTemplatesTest {
    @Test
    fun everyVerbHasATemplateWithASlotPerParameter() {
        assertEquals(StepVerb.entries.map { it.name }.toSet(), StepTemplates.slots.keys)
        for (verb in StepVerb.entries) {
            val slots = StepTemplates.slots.getValue(verb.name).map { it.name }
            assertEquals(verb.params.map { it.name.lowercase() }.toSet(), slots.toSet(), verb.name)
            assertEquals(slots.size, slots.toSet().size, "${verb.name} has a slot twice")
        }
    }

    @Test
    fun everyVerbsPlainTileAndEveryInUsePictureIsBundled() {
        // A step falls back to its verb's plain tile, so each must be bundled; in-use pictures fill the slots.
        val needed = StepVerb.entries.map { it.stickerId } + InUseStickers.ids
        assertEquals(emptyList(), needed.filterNot { it in BundledStickers.ids })
    }

    @Test
    fun everyBundledStepIsDrawnAsATemplate() {
        for (recipe in BundledRecipes.all) {
            recipe.steps.forEachIndexed { i, step ->
                assertNotNull(stepTemplate(step), "${recipe.id} step $i falls back to its plain picture")
            }
        }
    }

    @Test
    fun everyBundledStepsTintIsItsFoodsColour() {
        // A tinted slot (POUR's stream, SQUEEZE's sauce) with no colour for its food falls back to the tile's
        // own, such as blue milk; so every bundled one needs a colour in the script's FOOD_LOOKS.
        for (recipe in BundledRecipes.all) {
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
    fun aTippedSlotPutsTheStickersOwnOpeningOnTheStream() {
        val slot = StepTemplates.slots.getValue("POUR").single { it.name == "food" }
        val at = assertNotNull(slot.openingAt)
        // The milk jug's cap isn't the default opening, so the sticker moves to bring it to the stream.
        val milk = assertNotNull(StepTemplates.stickerOpenings["308"])
        val rect = slotRect(slot, "308")
        val a = slot.rotation * PI.toFloat() / 180f
        val vx = (milk.x - 0.5f) * rect.width
        val vy = (milk.y - 0.5f) * rect.height
        val x = rect.x + rect.width / 2 + vx * cos(a) - vy * sin(a)
        val y = rect.y + rect.height / 2 + vx * sin(a) + vy * cos(a)
        assertTrue(abs(x - at.x) < 0.01f && abs(y - at.y) < 0.01f, "opening at $x, $y, not $at")
        // A sticker with the default opening uses the generated rect.
        assertEquals(slot.rect, slotRect(slot, "R39"))
    }

    @Test
    fun spreadDrawsBothInputsInTheirSlots() {
        val step = RecipeStep(
            "Spread jelly on the toast",
            imageId = "STEP02",
            action = StepAction(
                StepVerb.SPREAD,
                mapOf(StepParam.FOOD to StepItem("Jelly", "J02"), StepParam.ONTO to StepItem("Bread", "R01")),
            ),
        )
        assertEquals("SPREAD" to mapOf("food" to "J02", "onto" to "R01"), stepTemplate(step))
    }

    @Test
    fun aStepFallsBackToItsPlainPictureWhenAnInputCantBeDrawn() {
        val bread = StepItem("Bread", "R01")
        fun spread(jelly: StepItem?) = RecipeStep(
            "Spread jelly on the toast",
            imageId = "STEP02",
            action = StepAction(
                StepVerb.SPREAD,
                listOfNotNull(
                    jelly?.let { StepParam.FOOD to it },
                    StepParam.ONTO to bread,
                ).toMap(),
            ),
        )
        assertNull(stepTemplate(RecipeStep("Spread jelly on the toast", imageId = "STEP02")), "no action")
        assertNull(stepTemplate(spread(null)), "missing input")
        assertNull(stepTemplate(spread(StepItem("Jelly", null))), "input with no sticker")
        assertNull(stepTemplate(spread(StepItem("Jelly", "not-bundled"))), "input whose sticker isn't bundled")
    }

    @Test
    fun aStepWithoutItsOwnPictureFallsBackToItsVerbsTile() {
        val spread = StepAction(StepVerb.SPREAD, mapOf(StepParam.FOOD to StepItem("Jelly", null)))
        assertEquals("STEP02", plainStepPicture(RecipeStep("Spread jelly", action = spread)))
        assertEquals("STEP09", plainStepPicture(RecipeStep("Spread jelly", imageId = "STEP09", action = spread)))
        assertNull(plainStepPicture(RecipeStep("Juggle", action = StepAction("JUGGLE"))))
        assertNull(stepTemplate(RecipeStep("Juggle", action = StepAction("JUGGLE"))))
    }
}
