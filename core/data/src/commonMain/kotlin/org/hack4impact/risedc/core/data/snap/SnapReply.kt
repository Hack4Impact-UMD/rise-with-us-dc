package org.hack4impact.risedc.core.data.snap

import kotlinx.serialization.Serializable
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.StoreSection

/** What `POST /snap` answers (SnapResponse in functions/src/snap/types.ts). The recipes already passed its checks. */
@Serializable
internal data class SnapReply(
    val result: Outcome,
    val recipes: List<GeneratedRecipe> = emptyList(),
    val reason: FailureReason = FailureReason.INVALID_REPLY,
) {
    enum class Outcome { RECIPES, BAD_PHOTO, LIMIT_REACHED, TIMED_OUT, FAILED }
}

/*
 * Gemini's own shapes, kept apart from the app models so a new model field can't be filled by Gemini
 * unchecked. Image ids are Gemini's pick from the sticker lists, or NO_IMAGE; toRecipe() turns
 * anything that isn't a real catalog id into null.
 */
@Serializable
internal data class GeneratedRecipe(
    val title: String,
    val mealType: MealType,
    val minutes: Int,
    val servings: Int,
    val imageId: String = SnapCatalog.NO_IMAGE,
    val ingredients: List<GeneratedIngredient>,
    val utensils: List<GeneratedUtensil>,
    val steps: List<GeneratedStep>,
)

@Serializable
internal data class GeneratedIngredient(
    val name: String,
    val amount: String,
    val storeSection: StoreSection = StoreSection.OTHER,
    val imageId: String = SnapCatalog.NO_IMAGE,
)

/** A utensil: its simple name and sticker id. */
@Serializable
internal data class GeneratedUtensil(val name: String, val imageId: String = SnapCatalog.NO_IMAGE)

/**
 * [ingredients] and [utensils] name items from the recipe's own lists. [verb] is a StepVerb name, or NO_IMAGE;
 * [food], [onto] and [into] are its inputs, named as in the recipe's lists, or empty when the verb doesn't take one.
 */
@Serializable
internal data class GeneratedStep(
    val instruction: String,
    val verb: String = SnapCatalog.NO_IMAGE,
    val food: String = "",
    val onto: String = "",
    val into: String = "",
    val ingredients: List<String> = emptyList(),
    val utensils: List<String> = emptyList(),
    val safety: List<String> = emptyList(),
)
