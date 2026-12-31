package org.hack4impact.risedc.recipes.cookbook

import org.hack4impact.risedc.core.data.grocery.GroceryCatalog
import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.model.Utensil
import org.hack4impact.risedc.core.data.sticker.StickerCatalog
import org.hack4impact.risedc.recipes.recipe.plainStepPicture
import org.hack4impact.risedc.recipes.ui.PickerEntry

/**
 * One typed-in step, with the step sticker chosen for it ([imageId], or null). [id] keeps a step's
 * text field stable when steps are removed. [safety] is the saved step's warnings that haven't been removed, and
 * [original] the saved step it was filled from, when editing.
 */
data class FormRow(
    val id: Int,
    val text: String = "",
    val imageId: String? = null,
    val safety: List<String> = emptyList(),
    val original: RecipeStep? = null,
)

/** Something the form needs before it can move on or save. */
enum class FormProblem { Title, Minutes, Servings, Ingredients, Steps }

/**
 * What has been typed on the Add Recipe screens (Figma 383:1143 and 386:1910). Numbers are kept as the
 * typed text, so a half-typed field doesn't jump; [toRecipe] reads them once everything is valid.
 */
data class CustomRecipeForm(
    val title: String = "",
    val minutes: String = "",
    val servings: String = "",
    val mealType: MealType? = null,
    /** The finished-dish sticker (Recipe Picture), or null. Optional. */
    val imageId: String? = null,
    /** Picked from the ingredient catalog (Add Ingredients sheet), in the order they were added. */
    val ingredients: List<PickerEntry> = emptyList(),
    /** Picked from the utensil catalog (Add Utensils sheet). Optional. */
    val utensils: List<PickerEntry> = emptyList(),
    val steps: List<FormRow> = emptyList(),
    /** The saved recipe being edited, or null for a new one. [toRecipe] keeps what the form doesn't show. */
    val original: Recipe? = null,
) {
    /** Problems on the first screen (information and ingredients). Utensils are optional: some recipes need none. */
    fun infoProblems(): Set<FormProblem> = buildSet {
        if (title.isBlank()) add(FormProblem.Title)
        if (minutes.toIntOrNull() !in MINUTES) add(FormProblem.Minutes)
        if (servings.toIntOrNull() !in SERVINGS) add(FormProblem.Servings)
        if (ingredients.isEmpty()) add(FormProblem.Ingredients)
    }

    /** Problems on the second screen (the steps). */
    fun stepProblems(): Set<FormProblem> =
        if (steps.none { it.text.isNotBlank() }) setOf(FormProblem.Steps) else emptySet()

    /**
     * The recipe to save: a [RecipeSource.COOKBOOK] recipe, [RecipeStatus.PUBLISHED] so it is listed with
     * the others (decision 0012). Blank steps are dropped and text is trimmed. Ingredients and utensils
     * come from the catalogs, so each has its sticker (and an ingredient its store section); `amount` is ""
     * because the form doesn't ask for one (as for items added to a grocery list by hand).
     *
     * An edited recipe keeps everything of [original]'s that wasn't changed here: its source and status, its other
     * meal types, its items' own names and amounts, and what its steps carry (see [FormRow.toStep]).
     */
    fun toRecipe(id: String): Recipe {
        check(infoProblems().isEmpty() && stepProblems().isEmpty()) { "The form isn't complete" }
        val keptIngredients = original?.ingredients.orEmpty().byEntry { it.toEntry() }
        val keptUtensils = original?.utensils.orEmpty().byEntry { it.toEntry() }
        return Recipe(
            id = id,
            title = title.trim(),
            mealTypes = original?.mealTypes?.takeIf { it.firstOrNull() == mealType } ?: listOfNotNull(mealType),
            minutes = minutes.toInt(),
            servings = servings.toInt(),
            imageId = imageId,
            ingredients = ingredients.map { keptIngredients[it] ?: it.toIngredient() },
            utensils = utensils.map { keptUtensils[it] ?: Utensil(it.name, it.imageId) },
            steps = steps.filledSteps(),
            source = original?.source ?: RecipeSource.COOKBOOK,
            status = original?.status ?: RecipeStatus.PUBLISHED,
        )
    }

    companion object {
        /** Accepted cooking times, in minutes. */
        val MINUTES = 1..600

        /** Accepted serving sizes. */
        val SERVINGS = 1..20

        /** The longest number the time and serving fields take. */
        const val MAX_DIGITS = 3

        /** The form filled in from a saved [recipe], to edit it. */
        fun from(recipe: Recipe) = CustomRecipeForm(
            title = recipe.title,
            minutes = recipe.minutes.toString(),
            servings = recipe.servings.toString(),
            mealType = recipe.mealTypes.firstOrNull(),
            imageId = recipe.imageId,
            ingredients = recipe.ingredients.byEntry { it.toEntry() }.keys.toList(),
            utensils = recipe.utensils.byEntry { it.toEntry() }.keys.toList(),
            steps = recipe.steps.mapIndexed { index, step ->
                FormRow(index, step.instruction, plainStepPicture(step), step.safety, original = step)
            },
            original = recipe,
        )
    }
}

/** Steps with text, trimmed, each with its picture. A picture on a step with no text is dropped too. */
private fun List<FormRow>.filledSteps(): List<RecipeStep> = filter { it.text.isNotBlank() }.map { it.toStep() }

/**
 * The step to save. An edited step keeps what the form doesn't show, as long as it still fits: its items always, its
 * words for reading aloud unless its text changed, and its drawn action unless its text or picture changed. The
 * drawing shows the old words' food, so new words get the plain picture the form showed instead.
 */
private fun FormRow.toStep(): RecipeStep {
    val instruction = text.trim()
    if (original == null) return RecipeStep(instruction, imageId = imageId)
    val sameWords = instruction == original.instruction.trim()
    val sameStep = sameWords && imageId == plainStepPicture(original)
    return original.copy(
        instruction = instruction,
        audioText = original.audioText.takeIf { sameWords },
        imageId = if (sameStep) original.imageId else imageId,
        action = original.action.takeIf { sameStep },
        safety = safety,
    )
}

private fun Ingredient.toEntry() = PickerEntry(imageId.orEmpty(), name, imageId)

private fun Utensil.toEntry() = PickerEntry(imageId.orEmpty(), name, imageId)

/**
 * Saved items by the entry each shows as in the form, in order. Entries are told apart by id, so an item with no
 * sticker, or with one an earlier item has, gets a made-up id; the same recipe always gives the same ones.
 */
private fun <T> List<T>.byEntry(toEntry: (T) -> PickerEntry): Map<PickerEntry, T> {
    val taken = mutableSetOf("")
    return withIndex().associate { (index, item) ->
        val entry = toEntry(item)
        (if (taken.add(entry.id)) entry else entry.copy(id = "saved-$index")) to item
    }
}

/** The ingredients Add Ingredients offers: the Groceries catalog, in its order. */
internal val IngredientChoices: List<PickerEntry> = GroceryCatalog.entries.map { PickerEntry(it.stickerId, it.name) }

/** The pictures a recipe can have: the finished-dish stickers, by name. */
internal val DishPictureChoices: List<PickerEntry> =
    StickerCatalog.dishes.values.map { PickerEntry(it.id, it.name) }.sortedBy { it.name.lowercase() }

/**
 * The pictures a step can have: the step-action stickers, by name, without the catalog's "Step: "
 * prefix ("Spread", "Cut").
 */
internal val StepPictureChoices: List<PickerEntry> =
    StickerCatalog.steps.values
        .map { PickerEntry(it.id, it.name.removePrefix("Step: ")) }
        .sortedBy { it.name.lowercase() }

/** The utensils Add Utensils offers: every utensil sticker, by name. */
internal val UtensilChoices: List<PickerEntry> =
    StickerCatalog.utensils.values.map { PickerEntry(it.id, it.name) }.sortedBy { it.name.lowercase() }

private fun PickerEntry.toIngredient() = Ingredient(
    name = name,
    amount = "",
    imageId = id,
    storeSection = StickerCatalog.ingredients[id]?.storeSection ?: StoreSection.OTHER,
)
