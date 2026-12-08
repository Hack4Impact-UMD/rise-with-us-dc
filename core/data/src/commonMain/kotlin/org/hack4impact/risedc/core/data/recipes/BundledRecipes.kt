package org.hack4impact.risedc.core.data.recipes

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
import org.hack4impact.risedc.core.data.sticker.InUseStickers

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
    private val cereal = Ingredient("Cereal", "1 box", imageId = "R18", storeSection = StoreSection.PANTRY)
    private val milk = Ingredient("Milk", "1 carton", imageId = "308", storeSection = StoreSection.DAIRY_AND_EGGS)
    private val cheeseSlices =
        Ingredient("Cheese slices", "1 pack", imageId = "R07", storeSection = StoreSection.DAIRY_AND_EGGS)
    private val crackers =
        Ingredient("Crackers", "1 box", imageId = "R25", storeSection = StoreSection.SNACKS_AND_DRINKS)

    private const val YOGURT_PARFAIT_IMAGE = "D05"
    private const val CEREAL_IMAGE = "D06"

    private val plate = Utensil("Plate", "K41")
    private val knife = Utensil("Knife", "K46")
    private val toaster = Utensil("Toaster", "K26")
    private val spoon = Utensil("Spoon", "K45")
    private val cup = Utensil("Cup", "K43")
    private val bowl = Utensil("Bowl", "K42")
    private val container = Utensil("Container", "K49")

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
                    action = call(StepVerb.TOAST, food = bread.inUse),
                    ingredients = items(bread),
                    utensils = items(toaster),
                ),
                RecipeStep(
                    "Take toast out and put on plate - be careful, It will be HOT!",
                    imageId = "STEP01",
                    action = call(StepVerb.PUT_ON_PLATE, food = toast),
                    ingredients = items(bread),
                    utensils = items(toaster, plate),
                    safety = listOf(HOT),
                ),
                RecipeStep(
                    "Spread jelly on the toast",
                    imageId = "STEP02",
                    action = call(StepVerb.SPREAD, food = jelly.item, onto = toast),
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
            imageId = YOGURT_PARFAIT_IMAGE,
            ingredients = listOf(yogurt, granola, berries),
            utensils = listOf(spoon, cup),
            steps =
            listOf(
                RecipeStep(
                    "Scoop 1 big spoon of yogurt into cup",
                    imageId = "STEP04",
                    action = call(StepVerb.SCOOP, food = yogurt.spoonful, into = cup.inUse),
                    ingredients = items(yogurt),
                    utensils = items(spoon, cup),
                ),
                RecipeStep(
                    "Pour granola into cup",
                    imageId = "STEP31",
                    action = call(StepVerb.POUR_DRY, food = granola.item, into = cup.inUse),
                    ingredients = items(granola),
                    utensils = items(cup),
                ),
                RecipeStep(
                    "Scoop 1 small spoon of yogurt into cup",
                    imageId = "STEP04",
                    action = call(StepVerb.SCOOP, food = yogurt.spoonful, into = cup.inUse),
                    ingredients = items(yogurt),
                    utensils = items(spoon, cup),
                ),
                RecipeStep(
                    "Put berries on top",
                    imageId = "STEP18",
                    action = call(StepVerb.PUT_ON_TOP, food = someBerries, onto = parfaitInCup),
                    ingredients = items(berries),
                    utensils = items(cup),
                ),
            ),
            source = RecipeSource.COOKBOOK,
            status = RecipeStatus.PUBLISHED,
        )

    val bowlOfCereal =
        Recipe(
            id = "bundled-bowl-of-cereal",
            title = "Cereal",
            mealTypes = listOf(MealType.BREAKFAST),
            minutes = 5,
            servings = 1,
            imageId = CEREAL_IMAGE,
            ingredients = listOf(cereal, milk, berries),
            utensils = listOf(bowl, spoon),
            steps =
            listOf(
                RecipeStep(
                    "Pour cereal into bowl",
                    imageId = "STEP31",
                    action = call(StepVerb.POUR_DRY, food = cereal.item, into = bowl.item),
                    ingredients = items(cereal),
                    utensils = items(bowl),
                ),
                RecipeStep(
                    "Pour milk into bowl",
                    imageId = "STEP05",
                    action = call(StepVerb.POUR, food = milk.item, into = bowl.item),
                    ingredients = items(milk),
                    utensils = items(bowl),
                ),
                RecipeStep(
                    "Add berries or toppings (optional)",
                    imageId = "STEP18",
                    action = call(StepVerb.PUT_ON_TOP, food = someBerries, onto = cerealInBowl),
                    ingredients = items(berries),
                    utensils = items(bowl),
                ),
            ),
            source = RecipeSource.COOKBOOK,
            status = RecipeStatus.PUBLISHED,
        )

    val cheeseAndCrackers =
        Recipe(
            id = "bundled-cheese-and-crackers",
            title = "Cheese and crackers",
            mealTypes = listOf(MealType.SNACK),
            minutes = 5,
            servings = 1,
            imageId = "D18",
            ingredients = listOf(crackers, cheeseSlices),
            utensils = listOf(container),
            steps =
            listOf(
                RecipeStep(
                    "Take off container lid",
                    imageId = "STEP14",
                    action = call(StepVerb.LID_OFF, food = container.inUse),
                    utensils = items(container),
                ),
                RecipeStep(
                    "Put cracker inside",
                    imageId = "STEP30",
                    action = call(StepVerb.PUT_IN, food = crackers.inUse),
                    ingredients = items(crackers),
                    utensils = items(container),
                ),
                RecipeStep(
                    "Put cheese slice inside",
                    imageId = "STEP30",
                    action = call(StepVerb.PUT_IN, food = cheeseSlices.inUse),
                    ingredients = items(cheeseSlices),
                    utensils = items(container),
                ),
                RecipeStep(
                    "Alternate crackers and cheese until container is full",
                    imageId = "STEP18",
                    action = call(StepVerb.PUT_ON_TOP, food = cheeseSlices.inUse, onto = crackers.inUse),
                    ingredients = items(crackers, cheeseSlices),
                    utensils = items(container),
                ),
                RecipeStep(
                    "Put on container lid",
                    imageId = "STEP15",
                    action = call(StepVerb.LID_ON, food = container.inUse),
                    utensils = items(container),
                ),
            ),
            source = RecipeSource.COOKBOOK,
            status = RecipeStatus.PUBLISHED,
        )

    val all: List<Recipe> = listOf(toastJelly, yogurtParfait, bowlOfCereal, cheeseAndCrackers)

    /** Safety tag for heat steps, as Snap & Cook tags them. */
    private const val HOT = "HOT"

    /** A step's action: [verb] with the given inputs (pass the ones [StepVerb.params] names). */
    private fun call(verb: StepVerb, food: StepItem? = null, onto: StepItem? = null, into: StepItem? = null) =
        StepAction(
            verb,
            listOfNotNull(
                food?.let { StepParam.FOOD to it },
                onto?.let { StepParam.ONTO to it },
                into?.let { StepParam.INTO to it },
            ).toMap(),
        )

    private val Ingredient.item get() = StepItem(name, imageId)

    /** The ingredient as a step input: its in-use picture, such as a bread slice for the bagged loaf. */
    private val Ingredient.inUse get() = StepItem(name, InUseStickers.forStep(imageId))

    // Inputs with no store sticker to map from: the bread once it's toasted, and berries for the "Berries"
    // ingredient, whose list picture is blueberries.
    private val toast get() = StepItem(bread.name, InUseStickers.TOAST_SLICE)
    private val someBerries get() = StepItem(berries.name, InUseStickers.BERRIES)

    private val Utensil.item get() = StepItem(name, imageId)

    // The parfait's layers in the cup before the berries go on: the finished dish, whose berries the step's
    // berries cover.
    private val parfaitInCup get() = StepItem(cup.name, YOGURT_PARFAIT_IMAGE)

    // The cereal and milk in the bowl, for the berries to go on: the finished dish, as for the parfait.
    private val cerealInBowl get() = StepItem(bowl.name, CEREAL_IMAGE)

    private val Ingredient.spoonful get() = StepItem(name, InUseStickers.spoonful(imageId))

    /** The utensil as a step input: its in-use picture, such as the container open and empty. */
    private val Utensil.inUse get() = StepItem(name, InUseStickers.forStep(imageId))

    private fun items(vararg ingredients: Ingredient) = ingredients.map { it.item }

    private fun items(vararg utensils: Utensil) = utensils.map { it.item }
}
