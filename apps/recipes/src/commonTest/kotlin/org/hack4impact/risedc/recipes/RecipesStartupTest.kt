package org.hack4impact.risedc.recipes

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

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

    private val cleared = mutableListOf<Duration>()

    private fun startup() = RecipesStartup(progress, lookup, clearCamera = { cleared += it })

    @Test
    fun appStartClearsOnlyOldCameraLeftoversOnce() = runTest {
        val startup = startup()
        startup.onAppStart()
        startup.onAppStart()
        assertEquals(listOf(10.minutes), cleared)
    }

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

    @Test
    fun progressPastTheLastStepIsKept() = runTest {
        progress.saveProgress("toast", 3)
        assertNull(startup().recipeToResume())
        assertEquals("toast", progress.getProgress()?.recipeId)
    }

    @Test
    fun aMissingRecipesProgressIsCleared() = runTest {
        progress.saveProgress("gone", 1)
        assertNull(startup().recipeToResume())
        assertNull(progress.getProgress())
    }

    @Test
    fun aLookupThatFailsClearsNothing() = runTest {
        progress.saveProgress("toast", 1)
        val failing = RecipesStartup(progress, { error("storage unreadable") }, clearCamera = {})
        assertNull(failing.recipeToResume())
        assertEquals("toast", progress.getProgress()?.recipeId)
    }

    @Test
    fun progressSavedForAnotherRecipeMeanwhileSurvives() = runTest {
        progress.saveProgress("gone", 1)
        // The participant starts another recipe while the lookup for the missing one runs.
        val racing = RecipeLookup { ids ->
            progress.saveProgress("toast", 2)
            listOf(toast).filter { it.id in ids }
        }
        assertNull(RecipesStartup(progress, racing, clearCamera = {}).recipeToResume())
        assertEquals("toast", progress.getProgress()?.recipeId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aLookupCancelledPartWayIsAskedAgainNextTime() = runTest {
        progress.saveProgress("toast", 1)
        val gate = CompletableDeferred<Unit>()
        val slow = RecipeLookup { ids ->
            gate.await()
            listOf(toast).filter { it.id in ids }
        }
        val startup = RecipesStartup(progress, slow, clearCamera = {})
        // The screen asking goes away (a rotation, say) while the lookup is still running.
        val first = launch { startup.recipeToResume() }
        runCurrent()
        first.cancelAndJoin()

        gate.complete(Unit)
        assertEquals("toast", startup.recipeToResume())
        assertEquals("toast", progress.getProgress()?.recipeId)
    }
}
