package org.hack4impact.risedc.recipes.cooking

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class DoneViewModelTest : MainDispatcherTest() {
    @Test
    fun loadsCompletedRecipeAndClearsProgress() = runTest {
        val settings = MapSettings()
        val progress = CookingProgressStore(settings, RiseJson).apply {
            saveProgress(BundledRecipes.yogurtParfait.id, stepIndex = 2)
        }
        val lookup = RecipeStore(settings, RiseJson).lookup()

        val vm = DoneViewModel(BundledRecipes.yogurtParfait.id, lookup, progress)
        val loaded = assertIs<DoneState.Loaded>(vm.state.first { it !is DoneState.Loading })

        assertEquals(BundledRecipes.yogurtParfait.title, loaded.recipe.title)
        assertNull(progress.getProgress())
    }
}
