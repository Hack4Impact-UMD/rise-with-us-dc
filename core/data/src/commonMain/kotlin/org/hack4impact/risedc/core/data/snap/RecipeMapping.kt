package org.hack4impact.risedc.core.data.snap

import org.hack4impact.risedc.core.data.model.Ingredient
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
import org.hack4impact.risedc.core.data.sticker.StickerCatalog

/**
 * Turns a Gemini recipe the server validated into the app model. An image id that isn't in the matching catalog
 * list (including NO_IMAGE) becomes null: a missing picture shouldn't reject a safe recipe.
 */
internal fun GeneratedRecipe.toRecipe(id: String): Recipe {
    val ingredients = ingredients.map { generated ->
        val sticker = StickerCatalog.ingredients[generated.imageId.trim()]
        Ingredient(
            name = generated.name.trim(),
            amount = generated.amount.trim(),
            imageId = sticker?.id,
            storeSection = sticker?.storeSection?.takeIf { it != StoreSection.OTHER } ?: generated.storeSection,
        )
    }
    val utensils = utensils.map { Utensil(it.name.trim(), StickerCatalog.utensils[it.imageId.trim()]?.id) }
    val ingredientsByName = ingredients.associate { it.name.key() to StepItem(it.name, it.imageId) }
    val utensilsByName = utensils.associate { it.name.key() to StepItem(it.name, it.imageId) }
    return Recipe(
        id = id,
        title = title.trim(),
        mealTypes = listOf(mealType),
        minutes = minutes,
        servings = servings,
        imageId = StickerCatalog.dishes[imageId.trim()]?.id,
        ingredients = ingredients,
        utensils = utensils,
        steps = steps.map { step ->
            val verb = step.pictureVerb()
            RecipeStep(
                instruction = step.instruction.trim(),
                imageId = verb?.stickerId,
                action = verb?.let { step.action(it, ingredientsByName, utensilsByName) },
                ingredients = step.ingredients.mapNotNull { ingredientsByName[it.key()] }.distinct(),
                utensils = step.utensils.mapNotNull { utensilsByName[it.key()] }.distinct(),
                safety = step.safety,
            )
        },
        source = RecipeSource.GENERATED,
        status = RecipeStatus.PENDING,
    )
}

/** Verbs whose picture shows heat or a blade: their step must carry that safety tag to get the picture. */
private val heatVerbs = setOf(
    StepVerb.MICROWAVE,
    StepVerb.TOAST,
    StepVerb.COOK_IN_PAN,
    StepVerb.BOIL,
    StepVerb.BAKE,
    StepVerb.FLIP,
)
private val sharpVerbs = setOf(StepVerb.CUT, StepVerb.PEEL)

/** Verbs that act on a container, so their food input may be a utensil (the container). */
private val containerVerbs = setOf(StepVerb.OPEN, StepVerb.LID_OFF, StepVerb.LID_ON, StepVerb.RIP_OPEN)

/** Verbs that work on one whole piece of their food, before it's cut up: InUseStickers.whole. */
private val wholeFoodVerbs = setOf(StepVerb.CUT, StepVerb.PEEL)

/**
 * Verbs whose food is the package as bought (the jar being opened, the box poured or sprinkled from): no in-use
 * picture. POUR_DRY and SPRINKLE draw their food tipped, which only reads for something with an opening, not a pile.
 */
private val packageVerbs = setOf(StepVerb.OPEN, StepVerb.RIP_OPEN, StepVerb.POUR_DRY, StepVerb.SPRINKLE)

/**
 * The step's verb, or null for none, an unknown one, or one whose picture shows heat or a blade on a step not
 * tagged HOT or SHARP: a picture mustn't show a hazard the step's warnings don't.
 */
private fun GeneratedStep.pictureVerb(): StepVerb? {
    val verb = SnapCatalog.VERBS.find { it.name.equals(this.verb.trim(), ignoreCase = true) } ?: return null
    val unflagged = (verb in heatVerbs && "HOT" !in safety) || (verb in sharpVerbs && "SHARP" !in safety)
    return verb.takeUnless { unflagged }
}

/**
 * The step's [verb] call, with each input's in-use picture (InUseStickers), or null when an input it takes doesn't
 * name an item in the recipe's lists, or has no picture for this verb (a SCOOP's food with no spoonful).
 * Food is an ingredient, or for [containerVerbs] a utensil too; onto and into may be either. So a tool the verb's
 * picture already shows, like the toaster, is never drawn inside it.
 */
private fun GeneratedStep.action(
    verb: StepVerb,
    ingredientsByName: Map<String, StepItem>,
    utensilsByName: Map<String, StepItem>,
): StepAction? {
    // An ingredient and a utensil with one name is unlikely; the ingredient wins.
    val anyItem = utensilsByName + ingredientsByName
    val foodItems = if (verb in containerVerbs) anyItem else ingredientsByName
    val inputs = verb.params.mapNotNull { param ->
        val (name, items) = when (param) {
            StepParam.FOOD -> food to foodItems
            StepParam.ONTO -> onto to anyItem
            StepParam.INTO -> into to anyItem
        }
        items[name.key()]?.asInput(verb, param)?.let { param to it }
    }
    return if (inputs.size == verb.params.size) StepAction(verb, inputs.toMap()) else null
}

/**
 * This item as drawn in [verb]'s [param] slot: the package as bought for [packageVerbs]' food, a spoonful for
 * SCOOP's food (null if there's no picture of one), one whole piece for a cut or peel (half peeled when peeled by
 * hand, where there's a picture), else its in-use picture.
 */
private fun StepItem.asInput(verb: StepVerb, param: StepParam): StepItem? = when {
    param == StepParam.FOOD && verb in packageVerbs -> this
    param == StepParam.FOOD && verb == StepVerb.SCOOP -> InUseStickers.spoonful(imageId)?.let { copy(imageId = it) }
    // Peeled or cut: one whole piece (one banana, not the bunch); peeled by hand, half peeled where there's a picture.
    param == StepParam.FOOD && verb == StepVerb.PEEL_BY_HAND ->
        copy(imageId = InUseStickers.peeledByHand(imageId) ?: InUseStickers.whole(imageId) ?: imageId)
    param == StepParam.FOOD && verb in wholeFoodVerbs ->
        copy(imageId = InUseStickers.whole(imageId) ?: InUseStickers.forStep(imageId))
    else -> copy(imageId = InUseStickers.forStep(imageId))
}

/** How item names are compared: ignoring case and outer spaces. */
internal fun String.key(): String = trim().lowercase()
