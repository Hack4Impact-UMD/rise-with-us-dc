package org.hack4impact.risedc.recipes

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecipesStartupTest {
    private val toast = Recipe(
        id = "toast",
        title = "Toast",
        minutes = 5,
        servings = 1,
        steps = listOf(RecipeStep("Toast."), RecipeStep("Spread."), RecipeStep("Eat.")),
        source = RecipeSource.COOKBOOK,
    )
    private val lookup = RecipeLookup { ids -> listOf(toast).filter { it.id in ids } }
    private val progress = CookingProgressStore(MapSettings(), RiseJson)

    private fun startup() = RecipesStartup(progress, lookup)

    @Test
    fun aRecipeLeftPartWayIsReopenedOnceAppStart() = runTest {
        progress.saveProgress("toast", 2)
        val startup = startup()
        assertEquals("toast", startup.recipeToResume())
        assertNull(startup.recipeToResume()) // later returns to Home
        assertEquals("toast", startup().recipeToResume()) // the next app start
    }

    @Test
    fun nothingIsReopenedWithoutAStepToKeepCookingFrom() = runTest {
        assertNull(startup().recipeToResume()) // nothing saved

        progress.saveProgress("toast", 0)
        assertNull(startup().recipeToResume()) // its first step: the checklist starts there anyway

        progress.saveProgress("toast", 3)
        assertNull(startup().recipeToResume()) // past its last step

        progress.saveProgress("gone", 1)
        assertNull(startup().recipeToResume()) // deleted since
    }
}
