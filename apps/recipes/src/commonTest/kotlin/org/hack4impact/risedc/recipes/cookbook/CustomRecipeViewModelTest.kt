package org.hack4impact.risedc.recipes.cookbook

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.core.data.recipes.publishedMeals
import org.hack4impact.risedc.core.data.recipes.savedRecipes
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.noBundledRecipes
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomRecipeViewModelTest : MainDispatcherTest() {
    private val settings = MapSettings()
    private val store = RecipeStore(settings, RiseJson)

    private fun draft() = CustomRecipeViewModel(store, newId = { "custom-1" })

    /** Fills every required field: one ingredient, one utensil, one step. */
    private fun CustomRecipeViewModel.fillIn() {
        setTitle("Banana toast")
        setMinutes("5")
        setServings("1")
        pick(FormList.Ingredients, "R01") // Bread
        pick(FormList.Utensils, "K41") // Dinner plate
        editStep(state.value.form.steps.single().id, "Toast the bread.")
    }

    private fun CustomRecipeViewModel.pick(list: FormList, vararg ids: String) {
        openPicker(list)
        ids.forEach(::togglePicked)
        addPicked()
    }

    @Test
    fun theFormStartsWithNoItemsOneEmptyStepAndNoProblemsShown() {
        val s = draft().state.value
        assertTrue(s.form.ingredients.isEmpty())
        assertTrue(s.form.utensils.isEmpty())
        assertEquals(1, s.form.steps.size)
        assertTrue(s.visibleProblems.isEmpty())
        assertFalse(s.pickerOpen)
    }

    @Test
    fun numberFieldsKeepOnlyUpToThreeDigits() {
        val vm = draft()
        vm.setMinutes("1a2-34")
        vm.setServings("x")
        assertEquals("123", vm.state.value.form.minutes)
        assertEquals("", vm.state.value.form.servings)
    }

    @Test
    fun pickedItemsAreAddedInSheetOrderAndCanBeRemoved() {
        val vm = draft()
        vm.pick(FormList.Utensils, "K46", "K41") // Butter knife, Dinner plate
        val s = vm.state.value
        assertFalse(s.pickerOpen)
        assertEquals(listOf("Butter knife (table knife)", "Dinner plate"), s.form.utensils.map { it.name })
        assertTrue(s.pickerSelection.isEmpty() && s.pickerQuery.isEmpty())

        vm.removeItem(FormList.Utensils, "K46")
        assertEquals(listOf("K41"), vm.state.value.form.utensils.map { it.id })
    }

    @Test
    fun itemsAlreadyInTheRecipeCantBeTickedAgain() {
        val vm = draft()
        vm.pick(FormList.Ingredients, "R01")
        vm.openPicker(FormList.Ingredients)
        vm.togglePicked("R01")
        assertTrue(vm.state.value.pickerSelection.isEmpty())
        vm.addPicked()
        assertEquals(1, vm.state.value.form.ingredients.size)
    }

    @Test
    fun closingKeepsTheTicksButAnotherListStartsFresh() {
        val vm = draft()
        vm.openPicker(FormList.Ingredients)
        vm.setPickerQuery("bre")
        vm.togglePicked("R01")
        vm.closePicker()
        vm.openPicker(FormList.Ingredients)
        assertEquals(setOf("R01"), vm.state.value.pickerSelection)
        assertEquals("bre", vm.state.value.pickerQuery)

        vm.closePicker()
        vm.openPicker(FormList.Utensils)
        assertTrue(vm.state.value.pickerSelection.isEmpty())
        assertEquals("", vm.state.value.pickerQuery)
    }

    @Test
    fun theRecipeGetsADishPictureAndTheStepsKeepTheirOwn() {
        val vm = draft()
        vm.openPicture(PictureTarget.Recipe)
        assertEquals(DishPictureChoices, vm.state.value.picture?.choices)
        vm.togglePicture("D05")
        vm.usePicture()
        assertEquals("D05", vm.state.value.form.imageId)
        assertNull(vm.state.value.form.steps.single().imageId)

        vm.openPicture(PictureTarget.Recipe) // reopening shows it ticked; unticking removes it
        assertEquals("D05", vm.state.value.picture?.selected)
        vm.togglePicture("D05")
        vm.usePicture()
        assertNull(vm.state.value.form.imageId)
    }

    @Test
    fun aStepGetsTheOnePictureTickedInItsSheet() {
        val vm = draft()
        val step = vm.state.value.form.steps.single().id
        vm.openPicture(PictureTarget.Step(step))
        vm.togglePicture("STEP07") // Cut
        vm.togglePicture("STEP02") // Spread replaces it: one picture per step
        assertEquals("STEP02", vm.state.value.picture?.selected)
        vm.usePicture()

        assertNull(vm.state.value.picture)
        assertEquals("STEP02", vm.state.value.form.steps.single().imageId)

        vm.openPicture(PictureTarget.Step(step)) // reopening shows the step's picture ticked
        assertEquals("STEP02", vm.state.value.picture?.selected)
        vm.closePicture() // closing changes nothing
        assertEquals("STEP02", vm.state.value.form.steps.single().imageId)

        vm.openPicture(PictureTarget.Step(step)) // unticking it and confirming removes it
        vm.togglePicture("STEP02")
        vm.usePicture()
        assertNull(vm.state.value.form.steps.single().imageId)
    }

    @Test
    fun stepsAreAddedEditedAndRemovedButTheLastOneStays() {
        val vm = draft()
        vm.addStep()
        val (first, second) = vm.state.value.form.steps
        vm.editStep(second.id, "Toast it.")
        vm.removeStep(first.id)
        assertEquals(listOf("Toast it."), vm.state.value.form.steps.map { it.text })

        vm.removeStep(second.id)
        assertEquals(listOf(""), vm.state.value.form.steps.map { it.text })
    }

    @Test
    fun addInstructionsWaitsForTheRequiredFieldsAndShowsWhatIsMissing() {
        val vm = draft()
        assertFalse(vm.continueToSteps())
        assertTrue(FormProblem.Title in vm.state.value.visibleProblems)

        vm.fillIn()
        assertTrue(vm.state.value.visibleProblems.isEmpty())
        assertTrue(vm.continueToSteps())
    }

    @Test
    fun saveWritesTheRecipeAtOnceAndItSurvivesAFreshStore() = runTest {
        val vm = draft()
        vm.fillIn()
        vm.save()

        assertEquals("custom-1", vm.state.first { it.savedId != null }.savedId)
        // A new store over the same settings is what the app sees after it is closed and reopened.
        val reopened = RecipeStore(settings, RiseJson)
        val saved = reopened.get("custom-1")!!
        assertEquals("Banana toast", saved.title)
        assertEquals(RecipeSource.COOKBOOK, saved.source)
        assertEquals(listOf("custom-1"), reopened.savedRecipes(noBundledRecipes).observeSaved().first().map { it.id })
    }

    @Test
    fun aSavedRecipeIsListedAndOpensLikeAnyOtherRecipe() = runTest {
        val vm = draft()
        vm.fillIn()
        vm.save()
        vm.state.first { it.savedId != null }

        // The recipe flow and Groceries find recipes through these, with no Gemini call.
        assertEquals("Banana toast", store.lookup(noBundledRecipes).recipes(listOf("custom-1")).single().title)
        assertTrue(store.publishedMeals(noBundledRecipes).observeMeals().first().any { it.id == "custom-1" })
    }

    @Test
    fun saveWithSomethingMissingShowsProblemsAndWritesNothing() = runTest {
        val vm = draft()
        vm.save()

        assertNull(vm.state.value.savedId)
        assertTrue(FormProblem.Steps in vm.state.value.visibleProblems)
        assertTrue(store.observeAll().first().isEmpty())
    }

    @Test
    fun savingTwiceKeepsOneRecipe() = runTest {
        val vm = draft()
        vm.fillIn()
        vm.save()
        vm.save()
        vm.state.first { it.savedId != null }
        vm.save()
        assertEquals(1, store.observeAll().first().size)
    }
}
