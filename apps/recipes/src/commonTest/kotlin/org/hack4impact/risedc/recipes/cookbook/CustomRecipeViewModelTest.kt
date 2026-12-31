package org.hack4impact.risedc.recipes.cookbook

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.model.StepAction
import org.hack4impact.risedc.core.data.model.StepItem
import org.hack4impact.risedc.core.data.model.StepParam
import org.hack4impact.risedc.core.data.model.StepVerb
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.model.Utensil
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.core.data.recipes.publishedMeals
import org.hack4impact.risedc.core.data.recipes.savedRecipes
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.noBundledRecipes
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomRecipeViewModelTest : MainDispatcherTest() {
    private val settings = MapSettings()
    private val store = RecipeStore(settings, RiseJson)

    private val progress = CookingProgressStore(settings, RiseJson)

    /** A new recipe, or an edit of the saved one with [recipeId]. */
    private fun draft(recipeId: String? = null) = CustomRecipeViewModel(
        RecipesRoute.CustomRecipeDraft(recipeId),
        store,
        progress,
        newId = { "custom-1" },
    ).clearedAfterTest()

    /** A saved Snap & Cook recipe, with everything the form doesn't show. */
    private val snapped = Recipe(
        id = "snapped",
        title = "Toast",
        mealTypes = listOf(MealType.BREAKFAST, MealType.SNACK),
        minutes = 5,
        servings = 1,
        ingredients = listOf(
            Ingredient("Wheat bread", "1 bag", "R01", StoreSection.BAKERY),
            Ingredient("White bread", "2 bags", "R01", StoreSection.BAKERY), // the same sticker
            Ingredient("Secret sauce", "1 jar"), // no sticker
        ),
        utensils = listOf(Utensil("Plate", "K41")),
        steps = listOf(
            RecipeStep(
                "Toast the bread.",
                imageId = "STEP12",
                action = StepAction(StepVerb.TOAST, mapOf(StepParam.FOOD to StepItem("Bread", "R01"))),
                safety = listOf("HOT"),
                audioText = "Now toast the bread.",
            ),
            RecipeStep("Eat it."),
        ),
        source = RecipeSource.GENERATED,
        status = RecipeStatus.PUBLISHED,
    )

    private suspend fun edit(recipe: Recipe): CustomRecipeViewModel {
        store.save(recipe)
        return draft(recipe.id).also { vm -> vm.state.first { !it.loading } }
    }

    private suspend fun CustomRecipeViewModel.saved(): Recipe {
        save()
        return store.get(state.first { it.savedId != null }.savedId!!)!!
    }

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
    fun editingFillsInTheFormAndSavingItUntouchedChangesNothing() = runTest {
        val vm = edit(snapped)
        val form = vm.state.value.form
        assertTrue(vm.state.value.editing)
        assertEquals(listOf("Wheat bread", "White bread", "Secret sauce"), form.ingredients.map { it.name })
        assertEquals(listOf("R01", "R01", null), form.ingredients.map { it.imageId })
        assertEquals(3, form.ingredients.map { it.id }.toSet().size)
        assertEquals(snapped, vm.saved())
        assertEquals(1, store.observeAll().first().size)
    }

    @Test
    fun anEditChangesOnlyWhatWasEdited() = runTest {
        val vm = edit(snapped)
        vm.setTitle("Best toast")
        vm.removeItem(FormList.Ingredients, vm.state.value.form.ingredients[1].id)
        vm.pick(FormList.Utensils, "K46")
        val (toast, eat) = vm.state.value.form.steps
        vm.editStep(toast.id, "Toast it twice.")
        vm.removeStep(eat.id)

        val saved = vm.saved()
        assertEquals("Best toast", saved.title)
        assertEquals(listOf("1 bag", "1 jar"), saved.ingredients.map { it.amount })
        assertEquals(listOf("Plate", "Butter knife (table knife)"), saved.utensils.map { it.name })
        // The warning stays; the old words for reading aloud and the action drawn for them don't.
        assertEquals(
            listOf(snapped.steps[0].copy(instruction = "Toast it twice.", audioText = null, action = null)),
            saved.steps,
        )
        assertEquals(RecipeSource.GENERATED, saved.source)
    }

    @Test
    fun newWordsReplaceTheDrawnActionWithThePictureTheFormShowed() = runTest {
        val jelly = StepAction(
            StepVerb.SPREAD,
            mapOf(StepParam.FOOD to StepItem("Jelly", "R02"), StepParam.ONTO to StepItem("Bread", "R01")),
        )
        // No picture of its own: the form shows its verb's tile.
        val vm = edit(snapped.copy(steps = listOf(RecipeStep("Spread the jelly.", action = jelly))))
        val row = vm.state.value.form.steps.single()
        assertEquals("STEP02", row.imageId)
        vm.editStep(row.id, "Spread the peanut butter.")
        assertEquals(listOf(RecipeStep("Spread the peanut butter.", imageId = "STEP02")), vm.saved().steps)
    }

    @Test
    fun aWarningGoesOnlyWhenItIsRemoved() = runTest {
        val vm = edit(snapped)
        val toast = vm.state.value.form.steps[0]
        assertEquals(listOf("HOT"), toast.safety)
        vm.editStep(toast.id, "Butter the bread.")
        assertEquals(listOf("HOT"), vm.state.value.form.steps[0].safety)
        vm.removeWarning(toast.id, "HOT")
        assertTrue(vm.saved().steps[0].safety.isEmpty())
    }

    @Test
    fun anotherPictureReplacesTheStepsDrawnAction() = runTest {
        val vm = edit(snapped)
        vm.openPicture(PictureTarget.Step(vm.state.value.form.steps[0].id))
        assertEquals("STEP12", vm.state.value.picture?.selected)
        vm.togglePicture("STEP02")
        vm.usePicture()
        assertEquals(snapped.steps[0].copy(imageId = "STEP02", action = null), vm.saved().steps[0])
    }

    @Test
    fun keepCookingIsForgottenOnlyWhenTheStepsChange() = runTest {
        progress.saveProgress("snapped", 1)
        val renamed = edit(snapped)
        renamed.setTitle("Best toast")
        renamed.saved()
        assertEquals("snapped", progress.getProgress()?.recipeId)

        val shorter = edit(snapped)
        shorter.removeStep(shorter.state.value.form.steps[0].id)
        shorter.saved()
        assertNull(progress.getProgress())
    }

    @Test
    fun editingARecipeThatIsGoneSaysSo() = runTest {
        assertTrue(draft("gone").state.first { !it.loading }.missing)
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
