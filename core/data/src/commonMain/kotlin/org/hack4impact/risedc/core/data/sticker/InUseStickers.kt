package org.hack4impact.risedc.core.data.sticker

/**
 * Pictures of food (and containers) as they look while a step uses them, for a step's inputs (StepAction): a
 * bread slice for the bread being spread on, not the bagged loaf the ingredient list shows. Keyed by the sticker
 * the recipe lists; the values are the wiki's 18-prepared stickers (P = prepared, Q = squeeze bottle).
 *
 * Only stickers with a clear in-use form are here. A jam jar stays a jar, since the jar says which jam it is.
 * A step that acts on the package itself (opening it, pouring from it) keeps the store picture.
 */
object InUseStickers {
    private const val BREAD_SLICE = "P01"
    private const val BUTTER_PAT = "P09"
    private const val COOKED_RICE = "P10"
    private const val BANANA_SLICES = "P17"

    /** Toast, for a step after the bread was toasted (there's no store sticker to map from). */
    const val TOAST_SLICE = "P02"

    /** A handful of mixed berries, for a recipe's "berries". */
    const val BERRIES = "P11"

    private val byStoreSticker: Map<String, String> = mapOf(
        "R01" to BREAD_SLICE, // Sandwich bread
        "R07" to "P03", // American cheese slices -> one slice
        "R25" to "P04", // Saltine crackers -> one cracker
        "370" to "P06", // Spaghetti -> cooked
        "R20" to "P07", // Granola -> a pile
        "R18" to "P08", // Breakfast cereal -> a pile
        "141" to BANANA_SLICES, // Banana (bunch) -> slices
        "108" to BANANA_SLICES, // Banana (retired drawing) -> slices
        "316" to BUTTER_PAT, // Unsalted butter
        "317" to BUTTER_PAT, // Salted butter
        "351" to COOKED_RICE, // Long-grain white rice
        "352" to COOKED_RICE, // Jasmine rice
        "353" to COOKED_RICE, // Basmati rice
        "476" to "Q01", // Ketchup -> upright squeeze bottle
        "475" to "Q03", // Mayonnaise (a jar) -> squeeze bottle
        // Containers, drawn empty and open, so a step can put food in or take the lid off.
        "K49" to "P15", // Food storage container (closed, full) -> open and empty, blue like the step tiles' lid
        "K43" to "P14", // Drinking cup (with water) -> empty
    )

    /**
     * Spoonfuls, for a SCOOP step: the spoon is part of the picture. Kept apart from [byStoreSticker] because
     * yogurt dipped into or sprinkled onto is the tub, not a spoonful.
     */
    private val spoonfuls: Map<String, String> = mapOf(
        "321" to "P05", // Plain Greek yogurt
        "322" to "P05", // Plain regular yogurt
        "R29" to "P36", // Pizza sauce
        "479" to "P37", // Peanut butter
    )

    /**
     * One whole piece, for a step that cuts or peels it: one banana, not the bunch (and not the slices it becomes).
     */
    private val wholes: Map<String, String> = mapOf(
        "141" to "P16",
        "108" to "P16",
    )

    /** Fruit part way through being peeled by hand, for PEEL_BY_HAND: the half-peeled banana. */
    private val peeledByHand: Map<String, String> = mapOf(
        "141" to "P18",
        "108" to "P18",
    )

    /**
     * Food part way through a bundled recipe (its JSON names these): the bagel's halves, the blender filling up, the
     * open sandwich. Snap & Cook doesn't know what a step's earlier ones made, so it doesn't use them.
     */
    private val inCookbookSteps: Set<String> = setOf(
        "P19", "P20", "P21", // Bagel: whole, halves, halves with sauce
        "P22", "P23", "P40", // Hot dog on a plate, black beans in a bowl, hot dog
        "P24", "P25", "P26", "P27", // Flat bread slice; open sandwiches: jelly, meat, veggie
        "P28", "P29", "P30", // Taco shells: on a plate, without one, with beans
        "P31", "P32", "P33", "P34", "P35", // Blender: empty, strawberries, and banana, and berries, and yogurt
        "P38", "P39", // Apple juice opened, peeled banana
    )

    /** Every in-use sticker id, so they can be bundled. */
    val ids: Set<String> =
        byStoreSticker.values.toSet() + spoonfuls.values + wholes.values + peeledByHand.values + TOAST_SLICE +
            BERRIES + inCookbookSteps

    /** The in-use picture for an ingredient's [storeStickerId], or the same id when it has none. */
    fun forStep(storeStickerId: String?): String? = storeStickerId?.let { byStoreSticker[it] ?: it }

    /** One whole piece of the ingredient with [storeStickerId], or null when its store picture is already one. */
    fun whole(storeStickerId: String?): String? = storeStickerId?.let { wholes[it] }

    /** The ingredient with [storeStickerId] half peeled by hand, or null when there's no picture of it. */
    fun peeledByHand(storeStickerId: String?): String? = storeStickerId?.let { peeledByHand[it] }

    /** A spoonful of the ingredient with [storeStickerId], or null when there's no picture of one. */
    fun spoonful(storeStickerId: String?): String? = storeStickerId?.let { spoonfuls[it] }
}
