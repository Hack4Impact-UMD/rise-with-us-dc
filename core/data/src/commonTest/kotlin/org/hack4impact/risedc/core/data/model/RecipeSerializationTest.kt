package org.hack4impact.risedc.core.data.model

import org.hack4impact.risedc.core.data.TestData
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecipeSerializationTest {
    private val json = RiseJson

    @Test
    fun fullRecipeRoundTripsUnchanged() {
        val recipe = TestData.recipe()
        val decoded = json.decodeFromString(Recipe.serializer(), json.encodeToString(Recipe.serializer(), recipe))
        assertEquals(recipe, decoded)
    }

    @Test
    fun minimalRecipeRoundTripsUnchanged() {
        val recipe = Recipe(id = "r", title = "Toast", minutes = 2, servings = 1, source = RecipeSource.GENERATED)
        val decoded = json.decodeFromString(Recipe.serializer(), json.encodeToString(Recipe.serializer(), recipe))
        assertEquals(recipe, decoded)
    }

    @Test
    fun legacySavedRecipeJsonWithoutNewFieldsDecodesWithDefaults() {
        val legacyJson = """
            {
              "id": "legacy-1",
              "title": "Old Toast",
              "minutes": 5,
              "servings": 1,
              "ingredients": [{"name": "Bread", "amount": "1 loaf"}],
              "utensils": [{"name": "Toaster"}],
              "steps": [{"instruction": "Toast bread."}],
              "source": "COOKBOOK"
            }
        """.trimIndent()

        val decoded = json.decodeFromString(Recipe.serializer(), legacyJson)

        assertEquals("legacy-1", decoded.id)
        assertEquals("Old Toast", decoded.title)
        assertTrue(decoded.mealTypes.isEmpty())
        assertNull(decoded.imageId)
        assertEquals(RecipeStatus.DRAFT, decoded.status)
        assertEquals(1, decoded.steps.size)
        assertNull(decoded.steps.first().audioText)
        assertTrue(decoded.steps.first().safety.isEmpty())
    }

    @Test
    fun stepWithAudioTextAndCookingProgressRoundTrip() {
        val step = RecipeStep(
            instruction = "Toast bread",
            imageId = "STEP12",
            safety = listOf("HOT"),
            audioText = "Carefully place bread in the toaster.",
        )
        val decodedStep = json.decodeFromString(
            RecipeStep.serializer(),
            json.encodeToString(RecipeStep.serializer(), step),
        )
        assertEquals(step, decodedStep)

        val progress = CookingProgress(recipeId = "bundled-toast-jelly", stepIndex = 2, updatedAtMillis = 1234L)
        val decodedProgress = json.decodeFromString(
            CookingProgress.serializer(),
            json.encodeToString(CookingProgress.serializer(), progress),
        )
        assertEquals(progress, decodedProgress)
    }

    @Test
    fun stepActionRoundTripsWithReadableKeys() {
        val step = RecipeStep(
            instruction = "Spread jelly on the toast",
            imageId = "STEP02",
            action = StepAction(
                StepVerb.SPREAD,
                mapOf(StepParam.FOOD to StepItem("Jelly", "J02"), StepParam.ONTO to StepItem("Bread", "R01")),
            ),
        )
        val encoded = json.encodeToString(RecipeStep.serializer(), step)
        assertTrue("\"verb\":\"SPREAD\"" in encoded, encoded)
        assertTrue("\"FOOD\":{\"name\":\"Jelly\"" in encoded, encoded)
        assertEquals(step, json.decodeFromString(RecipeStep.serializer(), encoded))
        assertNull(json.decodeFromString(RecipeStep.serializer(), """{"instruction":"Toast bread"}""").action)
    }

    @Test
    fun anActionIsCompleteOnlyWithEveryInputItsVerbTakes() {
        val jelly = StepItem("Jelly", "J02")
        val bread = StepItem("Bread", "R01")
        assertNull(StepAction(StepVerb.SPREAD, mapOf(StepParam.FOOD to jelly)).inputsInOrder())
        assertEquals(
            listOf(StepParam.FOOD to jelly, StepParam.ONTO to bread),
            StepAction(StepVerb.SPREAD, mapOf(StepParam.ONTO to bread, StepParam.FOOD to jelly)).inputsInOrder(),
        )
        // An input the verb doesn't take is left out.
        assertEquals(
            listOf(StepParam.FOOD to bread),
            StepAction(StepVerb.TOAST, mapOf(StepParam.FOOD to bread, StepParam.ONTO to jelly)).inputsInOrder(),
        )
    }

    @Test
    fun aStepWithAVerbOrInputThisBuildDoesntKnowStillLoads() {
        // As saved by a later build with a new verb and parameter: the recipe must load, and the step falls back.
        val saved = """{"instruction":"Juggle","imageId":"STEP99",
            "action":{"verb":"JUGGLE","inputs":{"HAT":{"name":"Hat"},"FOOD":{"name":"Egg"}}}}"""
        val step = json.decodeFromString(RecipeStep.serializer(), saved)
        val action = assertNotNull(step.action)
        assertNull(action.verb)
        assertNull(action.inputsInOrder())
    }

    @Test
    fun aScoopSavedBeforeItTookIntoStillLoadsAndShowsItsPlainTile() {
        // SCOOP once took only its food: such a step loads, but isn't a complete call, so its tile shows.
        val saved = """{"instruction":"Scoop yogurt into cup","imageId":"STEP04",
            "action":{"verb":"SCOOP","inputs":{"FOOD":{"name":"Yogurt","imageId":"P05"}}}}"""
        val step = json.decodeFromString(RecipeStep.serializer(), saved)
        assertEquals("STEP04", step.imageId)
        assertEquals(StepVerb.SCOOP, step.action?.verb)
        assertNull(step.action?.inputsInOrder())
    }
}
