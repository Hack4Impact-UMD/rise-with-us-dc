package org.hack4impact.risedc.core.data.snap

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.StepAction
import org.hack4impact.risedc.core.data.model.StepItem
import org.hack4impact.risedc.core.data.model.StepParam
import org.hack4impact.risedc.core.data.model.StepVerb
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How a Gemini step's verb and inputs become the step's picture: its action, or its verb's plain tile. */
class StepPictureMappingTest {
    private val recipe = GeneratedRecipe(
        title = "Toast",
        mealType = MealType.BREAKFAST,
        minutes = 5,
        servings = 1,
        ingredients = emptyList(),
        utensils = emptyList(),
        steps = emptyList(),
    )

    @Test
    fun aVerbWithAnInputOutsideTheRecipeKeepsItsTileButNoAction() {
        val generated = recipe.copy(
            ingredients = listOf(GeneratedIngredient("Bread", "1 loaf", imageId = "R01")),
            utensils = listOf(GeneratedUtensil("Toaster", "K26"), GeneratedUtensil("Container", "K49")),
            steps = listOf(
                // Verbs match whatever their case; an input the verb doesn't take is ignored.
                step("Toast the bread for 2 minutes.", "HOT").copy(verb = "toast", food = "bread", into = "jam"),
                // "jam" isn't one of the recipe's ingredients, so there's nothing to draw in the food slot.
                step("Spread jam on the bread.").copy(verb = "SPREAD", food = "jam", onto = "bread"),
                // The toaster is in TOAST's own picture: a utensil is never its food, so no toaster in a toaster.
                step("Put the bread in the toaster.", "HOT").copy(verb = "TOAST", food = "Toaster"),
                // A container verb's food may be a utensil: the container, drawn open and empty (P15).
                step("Take the lid off the container.").copy(verb = "LID_OFF", food = "container"),
            ),
        )
        val steps = generated.toRecipe("id").steps
        val (toast, spread, toaster) = steps
        val lid = steps[3]
        assertEquals(StepAction(StepVerb.TOAST, mapOf(StepParam.FOOD to StepItem("Bread", "P01"))), toast.action)
        assertEquals("STEP02", spread.imageId)
        assertNull(spread.action)
        assertEquals("STEP12", toaster.imageId)
        assertNull(toaster.action)
        assertEquals(StepAction(StepVerb.LID_OFF, mapOf(StepParam.FOOD to StepItem("Container", "P15"))), lid.action)
    }

    @Test
    fun scoopDrawsASpoonfulGoingIntoItsContainerOrKeepsItsTile() {
        val generated = recipe.copy(
            ingredients = listOf(
                GeneratedIngredient("Yogurt", "1 tub", imageId = "322"),
                GeneratedIngredient("Jam", "1 jar", imageId = "J01"),
            ),
            utensils = listOf(GeneratedUtensil("Cup", "K43")),
            steps = listOf(
                // The cup is drawn empty (P14), ready for the spoonful.
                step("Scoop yogurt into the cup.").copy(verb = "SCOOP", food = "yogurt", into = "cup"),
                // No spoonful picture of jam: the plain scoop tile, not a jar beside an arrow.
                step("Scoop jam into the cup.").copy(verb = "SCOOP", food = "jam", into = "cup"),
                // Scoop into where? Without its container the call isn't complete: the plain tile.
                step("Scoop yogurt.").copy(verb = "SCOOP", food = "yogurt"),
                // Anywhere but a scoop, yogurt is the tub.
                step("Dip the jam in the yogurt.").copy(verb = "DIP", food = "jam", into = "yogurt"),
            ),
        )
        val steps = generated.toRecipe("id").steps
        val (yogurt, jam, nowhere) = steps
        val dip = steps[3]
        assertEquals(
            StepAction(
                StepVerb.SCOOP,
                mapOf(StepParam.FOOD to StepItem("Yogurt", "P05"), StepParam.INTO to StepItem("Cup", "P14")),
            ),
            yogurt.action,
        )
        assertEquals("STEP04", jam.imageId)
        assertNull(jam.action)
        assertEquals("STEP04", nowhere.imageId)
        assertNull(nowhere.action)
        assertEquals(StepItem("Yogurt", "322"), dip.action?.inputsByName?.get("INTO"))
    }

    @Test
    fun aBananaIsPeeledByHandWithNoWarningThenCutWholeAndToppedAsSlices() {
        val generated = recipe.copy(
            ingredients = listOf(
                GeneratedIngredient("Banana", "1 bunch", imageId = "141"),
                GeneratedIngredient("Bread", "1 loaf", imageId = "R01"),
            ),
            steps = listOf(
                step("Peel the banana.").copy(verb = "PEEL_BY_HAND", food = "banana"),
                step("Cut the banana into slices.", "SHARP").copy(verb = "CUT", food = "banana"),
                step("Put the banana slices on the bread.").copy(verb = "PUT_ON_TOP", food = "banana", onto = "bread"),
                // A peeler picture still needs its SHARP tag.
                step("Peel the banana with a peeler.").copy(verb = "PEEL", food = "banana"),
            ),
        )
        val steps = generated.toRecipe("id").steps
        val banana = { id: String -> mapOf(StepParam.FOOD to StepItem("Banana", id)) }
        assertEquals("STEP32", steps[0].imageId)
        assertEquals(StepAction(StepVerb.PEEL_BY_HAND, banana("P18")), steps[0].action)
        assertEquals(StepAction(StepVerb.CUT, banana("P16")), steps[1].action)
        assertEquals(StepItem("Banana", "P17"), steps[2].action?.inputsByName?.get("FOOD"))
        assertNull(steps[3].imageId)
        assertNull(steps[3].action)
    }

    @Test
    fun sprinklingTipsThePackageNotAPile() {
        val generated = recipe.copy(
            ingredients = listOf(
                GeneratedIngredient("Granola", "1 bag", imageId = "R20"),
                GeneratedIngredient("Yogurt", "1 tub", imageId = "322"),
            ),
            steps = listOf(
                // SPRINKLE draws its food tipped over the onto: the bag, which has an opening, not the pile (P07).
                step("Sprinkle granola on the yogurt.").copy(verb = "SPRINKLE", food = "granola", onto = "yogurt"),
            ),
        )
        val food = generated.toRecipe("id").steps.single().action?.inputsByName?.get("FOOD")
        assertEquals(StepItem("Granola", "R20"), food)
    }

    @Test
    fun aHazardVerbOnAStepWithoutItsWarningGetsNoPicture() {
        val generated = recipe.copy(
            ingredients = listOf(GeneratedIngredient("Bread", "1 loaf", imageId = "R01")),
            steps = listOf(
                step("Warm the bread.").copy(verb = "BAKE", food = "bread"),
                step("Break the bread.").copy(verb = "CUT", food = "bread"),
                step("Bake the bread for 5 minutes at 350°F.", "HOT").copy(verb = "BAKE", food = "bread"),
            ),
        )
        val (warm, cut, bake) = generated.toRecipe("id").steps
        assertNull(warm.imageId, "a flame picture on a step not tagged HOT")
        assertNull(warm.action)
        assertNull(cut.imageId, "a knife picture on a step not tagged SHARP")
        assertEquals("STEP21", bake.imageId)
        assertEquals(StepVerb.BAKE, bake.action?.verb)
    }

    @Test
    fun theSchemaOffersEveryVerbAndLeavesInputsOptional() {
        val step = SnapPrompt.RESPONSE_SCHEMA.obj("properties").obj("recipes").obj("items")
            .obj("properties").obj("steps").obj("items")
        val verbs = step.obj("properties").obj("verb")["enum"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(StepVerb.entries.map { it.name } + SnapPrompt.NO_IMAGE, verbs)
        val required = step["required"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertTrue("verb" in required)
        assertEquals(emptyList(), listOf("food", "onto", "into").filter { it in required })
        assertTrue(listOf("food", "onto", "into").all { it in step.obj("properties") })
        // A reply that leaves the inputs out still decodes.
        val reply = """{"foodFound":true,"recipes":[{"title":"Toast","mealType":"BREAKFAST","minutes":5,"servings":1,
            "imageId":"NONE","ingredients":[],"utensils":[],"steps":[{"instruction":"Wait.","verb":"WAIT",
            "ingredients":[],"utensils":[],"safety":[]}]}]}"""
        val decoded = RiseJson.decodeFromString(GeneratedReply.serializer(), reply)
        assertEquals("", decoded.recipes.single().steps.single().food)
    }

    private fun JsonObject.obj(key: String): JsonObject = this[key]!!.jsonObject

    private fun step(instruction: String, vararg safety: String) = GeneratedStep(instruction, safety = safety.toList())
}
