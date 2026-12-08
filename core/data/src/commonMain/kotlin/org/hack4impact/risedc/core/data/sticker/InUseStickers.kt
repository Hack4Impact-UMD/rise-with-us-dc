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
    private const val YOGURT_SCOOP = "P05"
    private const val BUTTER_PAT = "P09"
    private const val COOKED_RICE = "P10"

    /** Toast, for a step after the bread was toasted (there's no store sticker to map from). */
    const val TOAST_SLICE = "P02"

    /** A handful of mixed berries, for a recipe's "berries". */
    const val BERRIES = "P11"

    private val byStoreSticker: Map<String, String> = mapOf(
        "R01" to BREAD_SLICE, // Sandwich bread
        "R07" to "P03", // American cheese slices -> one slice
        "R25" to "P04", // Saltine crackers -> one cracker
        "321" to YOGURT_SCOOP, // Plain Greek yogurt
        "322" to YOGURT_SCOOP, // Plain regular yogurt
        "370" to "P06", // Spaghetti -> cooked
        "R20" to "P07", // Granola -> a pile
        "R18" to "P08", // Breakfast cereal -> a pile
        "316" to BUTTER_PAT, // Unsalted butter
        "317" to BUTTER_PAT, // Salted butter
        "351" to COOKED_RICE, // Long-grain white rice
        "352" to COOKED_RICE, // Jasmine rice
        "353" to COOKED_RICE, // Basmati rice
        "476" to "Q01", // Ketchup -> upright squeeze bottle
        "475" to "Q03", // Mayonnaise (a jar) -> squeeze bottle
        // Containers, drawn empty and open, so a step can put food in or take the lid off.
        "K49" to "P13", // Food storage container (closed, full) -> open and empty
        "K43" to "P14", // Drinking cup (with water) -> empty
    )

    /** Every in-use sticker id, so they can be bundled. */
    val ids: Set<String> = byStoreSticker.values.toSet() + TOAST_SLICE + BERRIES

    /** The in-use picture for an ingredient's [storeStickerId], or the same id when it has none. */
    fun forStep(storeStickerId: String?): String? = storeStickerId?.let { byStoreSticker[it] ?: it }
}
