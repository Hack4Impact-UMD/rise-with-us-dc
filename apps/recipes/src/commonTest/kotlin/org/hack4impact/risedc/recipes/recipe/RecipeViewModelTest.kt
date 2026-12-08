package org.hack4impact.risedc.recipes.recipe

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.model.Utensil
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.clock
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import org.hack4impact.risedc.recipes.recipe.ChecklistItem.Kind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecipeViewModelTest : MainDispatcherTest() {
    private val toast = Recipe(
        id = "toast",
        title = "Toast",
        minutes = 5,
        servings = 1,
        ingredients = listOf(Ingredient("Bread", ""), Ingredient("Bread", "")),
        utensils = listOf(Utensil("Plate")),
        steps = listOf(
            RecipeStep("Put the bread in the toaster.", safety = listOf("HOT")),
            RecipeStep("Spread the jelly.", audioText = "Spread the jelly on the toast."),
            RecipeStep("Eat."),
        ),
        source = RecipeSource.COOKBOOK,
    )
    private val lookup = RecipeLookup { ids -> listOf(toast).filter { it.id in ids } }
    private val progress = CookingProgressStore(MapSettings(), RiseJson)
    private val preferences = RecipePreferencesStore(MapSettings(), RiseJson)
    private val speaker = FakeSpeaker()

    private fun viewModel(recipeId: String = "toast") =
        RecipeViewModel(recipeId, lookup, progress, preferences, speaker, clock)

    /** A ViewModel with the recipe loaded and both stores read, so reading aloud starts straight away. */
    private suspend fun loaded(): RecipeViewModel {
        preferences.getPreferences()
        progress.getProgress()
        return viewModel().also { ready(it) }
    }

    /** Runs [block] on a [loaded] ViewModel, then waits for the steps it saved, which finish off the main thread. */
    private fun cooking(block: suspend (RecipeViewModel) -> Unit) = runTest {
        block(loaded())
        progress.getProgress()
    }

    private suspend fun ready(vm: RecipeViewModel) = vm.state.first {
        it is RecipePageState.Ready
    } as RecipePageState.Ready

    @Test
    fun itemsWithTheSameNameAreTickedSeparately() = runTest {
        val vm = viewModel()
        ready(vm)
        vm.toggle(ChecklistItem(Kind.Ingredient, 0))
        vm.toggle(ChecklistItem(Kind.Utensil, 0))
        assertFalse(ready(vm).allTicked)

        vm.toggle(ChecklistItem(Kind.Ingredient, 1))
        assertTrue(ready(vm).allTicked)

        vm.toggle(ChecklistItem(Kind.Utensil, 0)) // unticks
        assertFalse(ready(vm).allTicked)
    }

    @Test
    fun cookingInstructionsIsNeverADeadEnd() = runTest {
        val vm = viewModel()
        ready(vm)
        assertFalse(vm.startCooking()) // first early tap: the reminder
        assertTrue(ready(vm).earlyTap)
        assertTrue(vm.startCooking()) // second tap goes on

        val ticked = viewModel()
        ready(ticked).items.forEach(ticked::toggle)
        assertTrue(ticked.startCooking()) // everything ticked: straight on
    }

    @Test
    fun tickingClearsTheReminder() = runTest {
        val vm = viewModel()
        ready(vm)
        vm.startCooking()
        vm.toggle(ChecklistItem(Kind.Ingredient, 0))
        assertFalse(ready(vm).earlyTap)
    }

    @Test
    fun aMissingRecipeSaysSo() = runTest {
        val vm = viewModel("gone")
        assertEquals(RecipePageState.Missing, vm.state.first { it != RecipePageState.Loading })
    }

    @Test
    fun aStepIsReadWhenShownWarningFirst() = cooking { vm ->
        vm.showStep(0, listOf("Hot — be careful"))
        assertEquals(listOf("Hot — be careful. Put the bread in the toaster."), speaker.spoken)

        vm.showStep(1, emptyList())
        assertEquals("Spread the jelly on the toast.", speaker.spoken.last()) // the audio text, when there is one
    }

    @Test
    fun withReadAloudOffNothingIsSpoken() = cooking { vm ->
        preferences.setReadStepsAloud(false)
        vm.showStep(0, listOf("Hot — be careful"))
        vm.showStep(1, emptyList())
        assertTrue(speaker.spoken.isEmpty())
    }

    @Test
    fun speechStopsWhenTheStepLeavesOrChanges() = cooking { vm ->
        vm.showStep(0, emptyList())
        vm.hideStep(0) // paused or left
        assertEquals(0, speaker.playing)

        vm.showStep(1, emptyList())
        vm.showStep(2, emptyList()) // Next, before step 1's pause arrives
        vm.hideStep(1) // step 1's pause doesn't stop step 2
        assertEquals(1, speaker.playing)
        assertEquals("Eat.", speaker.spoken.last())
    }

    @Test
    fun theSameStepShownAgainIsNotReadAgainButGoingBackToOneIs() = cooking { vm ->
        vm.showStep(1, emptyList())
        vm.hideStep(1)
        vm.showStep(1, emptyList()) // rotated, or back from another app
        assertEquals(1, speaker.spoken.size)

        vm.showStep(2, emptyList())
        vm.showStep(1, emptyList()) // Back
        assertEquals(3, speaker.spoken.size)

        vm.showStep(0, emptyList())
        ready(vm).items.forEach(vm::toggle)
        assertTrue(vm.startCooking()) // Back to the checklist, then Cooking Instructions
        vm.showStep(0, emptyList())
        assertEquals(5, speaker.spoken.size)
    }

    @Test
    fun eachStepShownIsSavedAndFinishForgetsIt() = cooking { vm ->
        vm.showStep(1, emptyList())
        assertEquals(1, progress.observeProgress().first { it != null }?.stepIndex)
        vm.showStep(2, emptyList())
        val saved = progress.observeProgress().first { it?.stepIndex == 2 }
        assertEquals("toast", saved?.recipeId)
        assertEquals(clock.now().toEpochMilliseconds(), saved?.updatedAtMillis)

        vm.finish()
        assertNull(progress.observeProgress().first { it == null })
    }

    @Test
    fun keepCookingIsOfferedOnlyForTheRecipeLeftPartWay() = runTest {
        progress.saveProgress("other", 2)
        assertNull(ready(loaded()).keepCookingStep)

        progress.saveProgress("toast", 0)
        assertNull(ready(loaded()).keepCookingStep) // its first step: Cooking Instructions starts there anyway

        progress.saveProgress("toast", 2)
        assertEquals(2, ready(loaded()).keepCookingStep)
    }
}
