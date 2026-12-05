package org.hack4impact.risedc.core.data.recipes

import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.model.StepItem
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.model.Utensil

/**
 * Read-only recipes that ship with the app, transcribed from the RISE cookbook (wording kept as written).
 *
 * PLACEHOLDERS: two recipes so "Meals to Make" has content on a fresh install. Task 17 replaces this
 * with the whole cookbook transcribed into JSON. Ingredient names match `GroceryCatalog` names so the
 * same item picked by hand merges with the recipe's; image ids are sticker manifest ids.
 *
 * [all] is in cookbook order.
 */
object BundledRecipes {
    private val bread = Ingredient("Bread", "1 loaf", imageId = "R01", storeSection = StoreSection.BAKERY)
    private val jelly = Ingredient("Jelly", "1 jar", imageId = "J02", storeSection = StoreSection.PANTRY)
    private val yogurt = Ingredient("Yogurt", "1 tub", imageId = "322", storeSection = StoreSection.DAIRY_AND_EGGS)
    private val granola = Ingredient("Granola", "1 bag", imageId = "R20", storeSection = StoreSection.PANTRY)
    private val berries = Ingredient("Berries", "1 box", imageId = "111", storeSection = StoreSection.PRODUCE)

    private val plate = Utensil("Plate", "K41")
    private val knife = Utensil("Knife", "K46")
    private val toaster = Utensil("Toaster", "K26")
    private val spoon = Utensil("Spoon", "K45")
    private val cup = Utensil("Cup", "K43")

    val toastJelly =
        Recipe(
            id = "bundled-toast-jelly",
            title = "Toast: Jelly",
            mealTypes = listOf(MealType.BREAKFAST),
            minutes = 5,
            servings = 1,
            imageId = "D01",
            ingredients = listOf(bread, jelly),
            utensils = listOf(plate, knife, toaster),
            steps =
            listOf(
                RecipeStep(
                    "Put both slices of bread in the toaster",
                    imageId = "STEP12",
                    ingredients = items(bread),
                    utensils = items(toaster),
                ),
                RecipeStep(
                    "Take toast out and put on plate - be careful, It will be HOT!",
                    imageId = "STEP01",
                    ingredients = items(bread),
                    utensils = items(toaster, plate),
                    safety = listOf(HOT),
                ),
                RecipeStep(
                    "Spread jelly on the toast",
                    imageId = "STEP02",
                    ingredients = items(jelly),
                    utensils = items(knife, plate),
                ),
            ),
            source = RecipeSource.COOKBOOK,
            status = RecipeStatus.PUBLISHED,
        )

    val yogurtParfait =
        Recipe(
            id = "bundled-yogurt-parfait",
            title = "Yogurt parfait",
            mealTypes = listOf(MealType.BREAKFAST),
            minutes = 5,
            servings = 1,
            imageId = "D05",
            ingredients = listOf(yogurt, granola, berries),
            utensils = listOf(spoon, cup),
            steps =
            listOf(
                RecipeStep(
                    "Scoop 1 big spoon of yogurt into cup",
                    imageId = "STEP04",
                    ingredients = items(yogurt),
                    utensils = items(spoon, cup),
                ),
                RecipeStep(
                    "Pour granola into cup",
                    imageId = "STEP05",
                    ingredients = items(granola),
                    utensils = items(cup),
                ),
                RecipeStep(
                    "Scoop 1 small spoon of yogurt into cup",
                    imageId = "STEP04",
                    ingredients = items(yogurt),
                    utensils = items(spoon, cup),
                ),
                RecipeStep(
                    "Put berries on top",
                    imageId = "STEP18",
                    ingredients = items(berries),
                    utensils = items(cup),
                ),
            ),
            source = RecipeSource.COOKBOOK,
            status = RecipeStatus.PUBLISHED,
        )

    val all: List<Recipe> = listOf(toastJelly, yogurtParfait)

    /** Safety tag for a heat step, as Snap & Cook tags them. */
    private const val HOT = "HOT"

    private fun items(vararg ingredients: Ingredient) = ingredients.map { StepItem(it.name, it.imageId) }

    private fun items(vararg utensils: Utensil) = utensils.map { StepItem(it.name, it.imageId) }
}
