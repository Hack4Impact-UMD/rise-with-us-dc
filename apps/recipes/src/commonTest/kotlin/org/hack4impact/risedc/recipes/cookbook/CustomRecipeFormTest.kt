package org.hack4impact.risedc.recipes.cookbook

import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.model.Utensil
import org.hack4impact.risedc.core.data.sticker.StickerCatalog
import org.hack4impact.risedc.core.ui.components.BundledStickers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomRecipeFormTest {
    private fun rows(vararg texts: String) = texts.mapIndexed { i, text -> FormRow(i, text) }

    private val bread = IngredientChoices.single { it.id == "R01" }
    private val plate = UtensilChoices.single { it.id == "K41" }
    private val knife = UtensilChoices.single { it.id == "K46" }

    private val complete = CustomRecipeForm(
        title = "  Banana toast ",
        minutes = "5",
        servings = "1",
        mealType = MealType.BREAKFAST,
        ingredients = listOf(bread),
        utensils = listOf(plate, knife),
        steps = rows("Toast the bread.", "", "Slice the banana on top."),
    )

    @Test
    fun aCompleteFormBecomesAPublishedCookbookRecipe() {
        val recipe = complete.toRecipe("custom-1")

        assertEquals("custom-1", recipe.id)
        assertEquals("Banana toast", recipe.title)
        assertEquals(listOf(MealType.BREAKFAST), recipe.mealTypes)
        assertEquals(5, recipe.minutes)
        assertEquals(1, recipe.servings)
        assertEquals(RecipeSource.COOKBOOK, recipe.source)
        assertEquals(RecipeStatus.PUBLISHED, recipe.status)
        assertEquals(
            listOf(Utensil("Dinner plate", "K41"), Utensil("Butter knife (table knife)", "K46")),
            recipe.utensils,
        )
        assertEquals(listOf(RecipeStep("Toast the bread."), RecipeStep("Slice the banana on top.")), recipe.steps)
    }

    @Test
    fun ingredientsKeepTheirStickerAndStoreSection() {
        assertEquals(
            listOf(Ingredient("Bread", "", imageId = "R01", storeSection = StoreSection.BAKERY)),
            complete.toRecipe("custom-1").ingredients,
        )
    }

    @Test
    fun theSheetsOfferEveryIngredientAndUtensilOnce() {
        assertEquals(IngredientChoices.size, IngredientChoices.map { it.id }.toSet().size)
        assertEquals(StickerCatalog.utensils.size, UtensilChoices.size)
        assertEquals(UtensilChoices.sortedBy { it.name.lowercase() }, UtensilChoices)
    }

    @Test
    fun stepsKeepTheirPictureAndStepPicturesReadWithoutTheCatalogPrefix() {
        val recipe = complete.copy(
            steps = listOf(FormRow(0, " Spread it. ", imageId = "STEP02"), FormRow(1, "", "STEP07")),
        )
            .toRecipe("x")
        assertEquals(listOf(RecipeStep("Spread it.", imageId = "STEP02")), recipe.steps)
        assertEquals("Spread", StepPictureChoices.single { it.id == "STEP02" }.name)
        assertEquals(StickerCatalog.steps.size, StepPictureChoices.size)
    }

    @Test
    fun everyItemTheSheetsOfferHasABundledPicture() {
        val offered = IngredientChoices + UtensilChoices + StepPictureChoices + DishPictureChoices
        val missing = offered.map { it.id }.filterNot { it in BundledStickers.ids }
        assertTrue(missing.isEmpty(), "Not bundled (add to scripts/sticker-ids.txt): $missing")
    }

    @Test
    fun theRecipePictureIsOptionalAndSaved() {
        assertNull(complete.toRecipe("x").imageId)
        assertEquals("D05", complete.copy(imageId = "D05").toRecipe("x").imageId)
        assertEquals(StickerCatalog.dishes.size, DishPictureChoices.size)
    }

    @Test
    fun utensilsAreOptional() {
        val noUtensils = complete.copy(utensils = emptyList())
        assertTrue(noUtensils.infoProblems().isEmpty())
        assertTrue(noUtensils.toRecipe("x").utensils.isEmpty())
    }

    @Test
    fun noMealTypeSavesAnEmptyList() {
        assertTrue(complete.copy(mealType = null).toRecipe("x").mealTypes.isEmpty())
    }

    @Test
    fun eachMissingInfoFieldIsAProblem() {
        val empty = CustomRecipeForm(steps = rows(""))

        assertEquals(
            setOf(
                FormProblem.Title,
                FormProblem.Minutes,
                FormProblem.Servings,
                FormProblem.Ingredients,
            ),
            empty.infoProblems(),
        )
        assertEquals(setOf(FormProblem.Steps), empty.stepProblems())
        assertTrue(complete.infoProblems().isEmpty() && complete.stepProblems().isEmpty())
    }

    @Test
    fun numbersOutsideTheirRangeAreProblems() {
        assertEquals(setOf(FormProblem.Minutes), complete.copy(minutes = "0").infoProblems())
        assertEquals(setOf(FormProblem.Minutes), complete.copy(minutes = "601").infoProblems())
        assertEquals(setOf(FormProblem.Servings), complete.copy(servings = "21").infoProblems())
    }

    @Test
    fun anIncompleteFormCantBecomeARecipe() {
        assertFailsWith<IllegalStateException> { complete.copy(steps = rows("")).toRecipe("x") }
    }
}
