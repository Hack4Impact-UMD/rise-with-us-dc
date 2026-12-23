package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A recipe in the participant's saved library.
 * [imageId] is the closest finished-dish sticker id from the catalog, or null when no sticker fits.
 */
@Serializable
data class Recipe(
    val id: String,
    val title: String,
    val mealTypes: List<MealType> = emptyList(),
    val minutes: Int,
    val servings: Int,
    val imageId: String? = null,
    val ingredients: List<Ingredient> = emptyList(),
    val utensils: List<Utensil> = emptyList(),
    val steps: List<RecipeStep> = emptyList(),
    val source: RecipeSource,
    val status: RecipeStatus = RecipeStatus.DRAFT,
)

/**
 * [name] is the simple ingredient name shown on screen, not the catalog name.
 * [amount] is how much a user would need to buy at the store for this recipe,
 * not how much the recipe uses (for example "1 bag" of flour instead of "2 cups" of flour).
 * [imageId] is the closest sticker id from the catalog, or null if there's no good fit.
 */
@Serializable
data class Ingredient(
    val name: String,
    val amount: String,
    val imageId: String? = null,
    val storeSection: StoreSection = StoreSection.OTHER,
)

/**
 * A utensil the recipe needs. [name] is the simple name shown on screen, not the catalog name.
 * [imageId] is the closest sticker id from the catalog, or null when no sticker fits.
 */
@Serializable
data class Utensil(val name: String, val imageId: String? = null)

/**
 * [imageId] is the closest step-action sticker id, or null. It's the step's picture when [action] is null or
 * can't be drawn (an input without a bundled sticker), so set it to [StepVerb.stickerId] alongside an action.
 * Where no tile fits, a cookbook step without an action may show the recipe's dish or one of the step's items.
 * [action] says what the step does as a call, such as spread(food = jelly, onto = bread), so the screen can
 * draw the recipe's own food in the action's picture.
 * [ingredients] and [utensils] are the recipe's items this step uses, with their names
 * and sticker ids so each step carries everything the screen needs to display.
 * [audioText] is optional spoken text for this step when it should differ from [instruction].
 */
@Serializable
data class RecipeStep(
    val instruction: String,
    val imageId: String? = null,
    val action: StepAction? = null,
    val ingredients: List<StepItem> = emptyList(),
    val utensils: List<StepItem> = emptyList(),
    val safety: List<String> = emptyList(),
    val audioText: String? = null,
)

/** Saved cooking position so a participant can resume an in-progress recipe after reopening the app. */
@Serializable
data class CookingProgress(val recipeId: String, val stepIndex: Int = 0, val updatedAtMillis: Long = 0L)

/**
 * The Recipes settings saved on this device. [snapAndCook] only turns Snap & Cook off: it can't turn it on in a build
 * where it isn't available (`SnapAndCook.isAvailable`).
 */
@Serializable
data class CookingPreferences(val readStepsAloud: Boolean = true, val snapAndCook: Boolean = true)

/** An ingredient or utensil used in a step: its on-screen name and its sticker id, or null. */
@Serializable
data class StepItem(val name: String, val imageId: String? = null)

/**
 * A step as a call to a step function: the [verb] and an item for each of its [StepVerb.params]. An input the
 * verb doesn't take is ignored, and a missing one leaves the step on its plain [RecipeStep.imageId] picture.
 *
 * Saved as plain strings ([verbName], and [inputsByName] keyed by [StepParam] name), like the sticker ids, so a
 * recipe saved by a build with a verb or parameter this one doesn't know still loads: that step just shows its
 * plain picture. Build one with the typed constructor.
 */
@Serializable
data class StepAction(
    @SerialName("verb") val verbName: String,
    @SerialName("inputs") val inputsByName: Map<String, StepItem> = emptyMap(),
) {
    constructor(verb: StepVerb, inputs: Map<StepParam, StepItem> = emptyMap()) :
        this(verb.name, inputs.mapKeys { it.key.name })

    /** The verb, or null when this build doesn't know it. */
    val verb: StepVerb? get() = StepVerb.entries.find { it.name == verbName }

    /** Each of the verb's inputs in parameter order, or null when the verb is unknown or an input is missing. */
    fun inputsInOrder(): List<Pair<StepParam, StepItem>>? = verb?.params
        ?.takeIf { params -> params.all { it.name in inputsByName } }
        ?.map { it to inputsByName.getValue(it.name) }
}

/**
 * A step function's parameters. [FOOD] is what the step moves or works on (the jelly being spread, the bread
 * going in the toaster); [ONTO] is what it goes on and [INTO] what it goes in.
 */
enum class StepParam { FOOD, ONTO, INTO }

/**
 * The step functions: one per step-action tile ([stickerId], the picture with generic food), with the inputs
 * its template draws. A tool or appliance the tile already shows, such as the knife or the toaster, isn't an
 * input. Each has a template in core/ui (scripts/step-templates.py) with a slot per param.
 */
enum class StepVerb(
    val stickerId: String,
    val params: List<StepParam>,
    /** Its picture only fits certain stickers (the flat bread slice, the open blender), so Snap can't use it. */
    val cookbookOnly: Boolean = false,
) {
    PUT_ON_PLATE("STEP01", listOf(StepParam.FOOD)),
    SPREAD("STEP02", listOf(StepParam.FOOD, StepParam.ONTO)),
    SQUEEZE("STEP03", listOf(StepParam.FOOD, StepParam.ONTO)),
    SCOOP("STEP04", listOf(StepParam.FOOD, StepParam.INTO)),
    POUR("STEP05", listOf(StepParam.FOOD, StepParam.INTO)),
    SPRINKLE("STEP06", listOf(StepParam.FOOD, StepParam.ONTO)),
    CUT("STEP07", listOf(StepParam.FOOD)),
    PEEL("STEP08", listOf(StepParam.FOOD)),
    MIX("STEP09", listOf(StepParam.FOOD)),
    BLEND("STEP10", listOf(StepParam.FOOD)),
    MICROWAVE("STEP36", listOf(StepParam.FOOD)),
    TOAST("STEP12", listOf(StepParam.FOOD)),
    OPEN("STEP13", listOf(StepParam.FOOD)),
    LID_OFF("STEP14", listOf(StepParam.FOOD)),
    LID_ON("STEP15", listOf(StepParam.FOOD)),
    RIP_OPEN("STEP16", listOf(StepParam.FOOD)),
    DIP("STEP17", listOf(StepParam.FOOD, StepParam.INTO)),
    PUT_ON_TOP("STEP18", listOf(StepParam.FOOD, StepParam.ONTO)),
    COOK_IN_PAN("STEP19", listOf(StepParam.FOOD)),
    BOIL("STEP20", listOf(StepParam.FOOD)),
    BAKE("STEP21", listOf(StepParam.FOOD)),
    FLIP("STEP22", listOf(StepParam.FOOD)),
    DRAIN("STEP23", listOf(StepParam.FOOD)),
    STIR("STEP24", listOf(StepParam.FOOD)),
    WASH("STEP25", listOf(StepParam.FOOD)),
    WAIT("STEP26", listOf(StepParam.FOOD)),
    WRAP("STEP27", listOf(StepParam.FOOD)),
    ROLL_UP("STEP28", listOf(StepParam.FOOD)),
    MEASURE("STEP29", listOf(StepParam.FOOD)),
    PUT_IN("STEP30", listOf(StepParam.FOOD)),

    /** Pouring dry food, like cereal from its box; [POUR]'s picture shows a liquid. */
    POUR_DRY("STEP31", listOf(StepParam.FOOD, StepParam.INTO)),

    /** Peeling fruit with the fingers, like a banana or an orange; [PEEL]'s picture shows a peeler. */
    PEEL_BY_HAND("STEP32", listOf(StepParam.FOOD)),

    /** Food going into the open microwave; [MICROWAVE]'s picture has the door shut. */
    MICROWAVE_PUT_IN("STEP35", listOf(StepParam.FOOD), cookbookOnly = true),
    MICROWAVE_TAKE_OUT("STEP37", listOf(StepParam.FOOD), cookbookOnly = true),

    /** The second bread slice going on an open sandwich. */
    PUT_TOP_SLICE("STEP38", listOf(StepParam.FOOD, StepParam.ONTO), cookbookOnly = true),
    POUR_INTO_BLENDER("STEP39", listOf(StepParam.FOOD, StepParam.INTO), cookbookOnly = true),

    /** Loose pieces falling from their bag; [ADD_TO_BLENDER] is one whole item. */
    DROP_INTO_BLENDER("STEP40", listOf(StepParam.FOOD, StepParam.INTO), cookbookOnly = true),
    ADD_TO_BLENDER("STEP41", listOf(StepParam.FOOD, StepParam.INTO), cookbookOnly = true),
    SCOOP_INTO_BLENDER("STEP42", listOf(StepParam.FOOD, StepParam.INTO), cookbookOnly = true),
}

@Serializable
enum class MealType { BREAKFAST, LUNCH, DINNER, SNACK, DESSERT }

/** Where a recipe came from. */
@Serializable
enum class RecipeSource { COOKBOOK, GENERATED }

/**
 * Review state of a recipe. On a [RecipeSource.GENERATED] (Snap & Cook) recipe, [PUBLISHED] means "finished once on
 * this device": Finish sets it, which takes the cook-with-staff banner away, and only a finished generated recipe can
 * be saved. There is no staff approval step (proposed decision 0016).
 */
@Serializable
enum class RecipeStatus { DRAFT, PENDING, PUBLISHED }
