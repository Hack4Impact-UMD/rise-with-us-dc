package org.hack4impact.risedc.recipes.cooking

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CookViewModelTest : MainDispatcherTest() {
    @Test
    fun autoplaysOnceWhenEnabledAndDoesNotRestartOnDuplicateResume() = runTest {
        val settings = MapSettings()
        val progress = CookingProgressStore(settings, RiseJson)
        val prefs = RecipePreferencesStore(settings, RiseJson)
        val speaker = FakeSpeaker()
        val lookup = RecipeStore(settings, RiseJson).lookup()

        val vm = CookViewModel(
            recipeId = BundledRecipes.toastJelly.id,
            requestedStep = 0,
            recipeLookup = lookup,
            progressStore = progress,
            preferencesStore = prefs,
            speaker = speaker,
            clock = GroceriesTestData.clock,
        )
        vm.state.first { it is CookState.Loaded }
        vm.onScreenResumed()

        assertEquals(listOf(BundledRecipes.toastJelly.steps[0].instruction), speaker.spoken)
        assertTrue(speaker.isSpeaking.value)

        // Simulates rotation/re-resume: speech stops on pause and does not restart unexpectedly.
        vm.onScreenPaused()
        assertFalse(speaker.isSpeaking.value)
        assertTrue(speaker.stopCount >= 1)
        vm.onScreenResumed()
        assertEquals(1, speaker.spoken.size)
        assertEquals(BundledRecipes.toastJelly.id, progress.getProgress()?.recipeId)
        assertEquals(0, progress.getProgress()?.stepIndex)
    }

    @Test
    fun respectsDisabledAutoplayPreference() = runTest {
        val settings = MapSettings()
        val progress = CookingProgressStore(settings, RiseJson)
        val prefs = RecipePreferencesStore(settings, RiseJson).apply { setAutoplayAudio(false) }
        val speaker = FakeSpeaker()
        val lookup = RecipeStore(settings, RiseJson).lookup()

        val vm = CookViewModel(
            recipeId = BundledRecipes.toastJelly.id,
            requestedStep = 1,
            recipeLookup = lookup,
            progressStore = progress,
            preferencesStore = prefs,
            speaker = speaker,
            clock = GroceriesTestData.clock,
        )
        vm.state.first { it is CookState.Loaded }
        vm.onScreenResumed()

        assertTrue(speaker.spoken.isEmpty())
        assertFalse(speaker.isSpeaking.value)
        assertEquals(1, progress.getProgress()?.stepIndex)
    }

    @Test
    fun usesOptionalAudioTextWhenProvided() = runTest {
        val settings = MapSettings()
        val recipe = Recipe(
            id = "custom-audio",
            title = "Custom",
            minutes = 2,
            servings = 1,
            ingredients = listOf(Ingredient("Bread", "1")),
            steps = listOf(RecipeStep(instruction = "Short text", audioText = "Detailed spoken text.")),
            source = RecipeSource.COOKBOOK,
            status = RecipeStatus.PUBLISHED,
        )
        val vm = CookViewModel(
            recipeId = recipe.id,
            requestedStep = 0,
            recipeLookup = GroceriesTestData.lookupOf(recipe),
            progressStore = CookingProgressStore(settings, RiseJson),
            preferencesStore = RecipePreferencesStore(settings, RiseJson),
            speaker = FakeSpeaker().also { it.autoComplete = true },
            clock = GroceriesTestData.clock,
        )
        val loaded = assertIs<CookState.Loaded>(vm.state.first { it is CookState.Loaded })
        assertEquals("Short text", loaded.step.instruction)

        val speaker = FakeSpeaker()
        val vm2 = CookViewModel(
            recipeId = recipe.id,
            requestedStep = 0,
            recipeLookup = GroceriesTestData.lookupOf(recipe),
            progressStore = CookingProgressStore(settings, RiseJson),
            preferencesStore = RecipePreferencesStore(settings, RiseJson),
            speaker = speaker,
            clock = GroceriesTestData.clock,
        )
        vm2.state.first { it is CookState.Loaded }
        vm2.onScreenResumed()
        assertEquals(listOf("Detailed spoken text."), speaker.spoken)
    }

    @Test
    fun finishAndExitToChecklistClearSavedCookingProgress() = runTest {
        val settings = MapSettings()
        val progress = CookingProgressStore(settings, RiseJson)
        val prefs = RecipePreferencesStore(settings, RiseJson)
        val speaker = FakeSpeaker()
        val lookup = RecipeStore(settings, RiseJson).lookup()

        val firstStepVm = CookViewModel(
            recipeId = BundledRecipes.toastJelly.id,
            requestedStep = 0,
            recipeLookup = lookup,
            progressStore = progress,
            preferencesStore = prefs,
            speaker = speaker,
            clock = GroceriesTestData.clock,
        )
        firstStepVm.state.first { it is CookState.Loaded }
        val exited = CompletableDeferred<Unit>()
        firstStepVm.navigateToPreviousStep(onPreviousStep = {}, onExitToChecklist = { exited.complete(Unit) })
        exited.await()
        assertNull(progress.getProgress())

        val lastStepIndex = BundledRecipes.toastJelly.steps.lastIndex
        val lastStepVm = CookViewModel(
            recipeId = BundledRecipes.toastJelly.id,
            requestedStep = lastStepIndex,
            recipeLookup = lookup,
            progressStore = progress,
            preferencesStore = prefs,
            speaker = speaker,
            clock = GroceriesTestData.clock,
        )
        lastStepVm.state.first { it is CookState.Loaded }
        assertEquals(lastStepIndex, progress.getProgress()?.stepIndex)

        val finished = CompletableDeferred<Unit>()
        lastStepVm.finishCooking { finished.complete(Unit) }
        finished.await()
        assertNull(progress.getProgress())
    }
}
