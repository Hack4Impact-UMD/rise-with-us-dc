package org.hack4impact.risedc.recipes.cooking

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.publishedMeals
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LibraryViewModelTest : MainDispatcherTest() {
    @Test
    fun loadsAllFourBundledRecipesAndTracksInProgressRecipe() = runTest {
        val settings = MapSettings()
        val recipeStore = RecipeStore(settings, RiseJson)
        val progressStore = CookingProgressStore(settings, RiseJson)
        progressStore.saveProgress(BundledRecipes.toastJelly.id, stepIndex = 1)

        val vm = LibraryViewModel(recipeStore.publishedMeals(), progressStore)
        val state = vm.state.first { !it.loading }

        assertEquals(4, state.recipes.size)
        assertEquals(BundledRecipes.toastJelly.id, state.inProgress?.recipe?.id)
        assertEquals(1, state.inProgress?.stepIndex)

        vm.dismissProgress()
        val updated = vm.state.first { it.inProgress == null }
        assertNull(updated.inProgress)
    }

    @Test
    fun clampsOutOfRangeSavedStepAndIgnoresMissingRecipe() = runTest {
        val settings = MapSettings()
        val recipeStore = RecipeStore(settings, RiseJson)
        val progressStore = CookingProgressStore(settings, RiseJson)
        progressStore.saveProgress("missing-recipe", stepIndex = 0)

        val vm = LibraryViewModel(recipeStore.publishedMeals(), progressStore)
        val missingState = vm.state.first { !it.loading }
        assertNull(missingState.inProgress)

        progressStore.saveProgress(BundledRecipes.toastJelly.id, stepIndex = 99)
        val clampedState = vm.state.first { it.inProgress != null }
        assertEquals(BundledRecipes.toastJelly.steps.lastIndex, clampedState.inProgress?.stepIndex)
    }
}
