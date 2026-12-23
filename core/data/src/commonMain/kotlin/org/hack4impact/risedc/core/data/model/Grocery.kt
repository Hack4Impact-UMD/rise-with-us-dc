package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.Serializable

/**
 * A grocery list. Items are shown grouped by [StoreSection], see [groupedBySection].
 * [createdAtMillis] is when Make List saved it; 0 means it was saved before the field existed.
 * [finished] is set by Finish on the Shopping List. Until then Groceries Home offers Keep Shopping.
 */
@Serializable
data class GroceryList(
    val id: String,
    val items: List<GroceryItem> = emptyList(),
    val createdAtMillis: Long = 0,
    val finished: Boolean = false,
)

@Serializable
data class GroceryItem(
    val name: String,
    /**
     * Free text such as "2 cups"; may combine several recipes, such as "1 cup + 2 cups".
     * "" for items added by hand. Kept, not shown.
     */
    val amount: String,
    val storeSection: StoreSection = StoreSection.OTHER,
    /** true = "Got it!", false = "Still looking". */
    val gotIt: Boolean = false,
    /** Ids of the recipes this item was added for. Empty for items added by hand. */
    val fromRecipeIds: Set<String> = emptySet(),
    /** How many to pick up, 1..[MAX_QUANTITY]. */
    val quantity: Int = 1,
    /** Sticker id of the item's picture, or null when there is none. */
    val imageId: String? = null,
) {
    companion object {
        /** The stepper and recipe merges stop here, so runaway taps can't build a silly list. */
        const val MAX_QUANTITY = 20
    }
}

/**
 * An item's identity inside one list: its trimmed, lower-cased name.
 * A list never holds two items with the same key.
 */
val GroceryItem.key: String get() = keyOf(name)

/** The [key] an item named [name] would have. */
fun keyOf(name: String): String = name.trim().lowercase()

/** Flips Got it! / Still looking on the item with [key]. Order is unchanged. */
fun GroceryList.toggled(key: String): GroceryList =
    copy(items = items.map { if (it.key == key) it.copy(gotIt = !it.gotIt) else it })

/** The newest list. On a tie (for example several old lists at 0), the one saved last wins. */
fun List<GroceryList>.newest(): GroceryList? = withIndex()
    .maxWithOrNull(compareBy<IndexedValue<GroceryList>>({ it.value.createdAtMillis }, { it.index }))
    ?.value

fun GroceryList.groupedBySection(): Map<StoreSection, List<GroceryItem>> {
    val bySection = items.groupBy { it.storeSection }
    return StoreSection.entries
        .filter { it in bySection }
        .associateWith { bySection.getValue(it) }
}
