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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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
