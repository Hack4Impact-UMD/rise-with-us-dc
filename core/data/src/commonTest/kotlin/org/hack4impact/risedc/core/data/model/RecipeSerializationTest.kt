package org.hack4impact.risedc.core.data.model

import org.hack4impact.risedc.core.data.TestData
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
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
}
