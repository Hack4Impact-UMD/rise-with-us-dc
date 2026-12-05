package org.hack4impact.risedc.core.data.grocery

import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.model.key

fun Recipe.ingredientList(): List<GroceryItem> = ingredients.map {
    GroceryItem(
        name = it.name.trim(),
        amount = it.amount,
        storeSection = it.storeSection,
        fromRecipeIds = setOf(id),
        imageId = it.imageId,
    )
}

/**
 * Adds [recipe]'s ingredients. A new item starts at quantity 1. When this recipe merges into an item
 * already on the list (put there by another recipe or by hand), its quantity goes up by 1 from
 * whatever it is now, stepper changes included, at most [GroceryItem.MAX_QUANTITY]. For a list built
 * only from recipes, quantity is the number of distinct recipes that use the item.
 */
fun GroceryList.addRecipe(recipe: Recipe): GroceryList {
    // Ingredients this recipe already put on the list are skipped, so adding it twice changes nothing,
    // but ingredients added to the recipe since then still come through.
    val alreadyAdded = items.filter { recipe.id in it.fromRecipeIds }.map { it.key }.toSet()

    val result = items.toMutableList()
    for (newItem in recipe.ingredientList()) {
        if (newItem.key in alreadyAdded) continue
        val index = result.indexOfFirst { it.key == newItem.key }
        if (index < 0) {
            result += newItem
        } else {
            val old = result[index]
            // The same recipe listing an ingredient twice still counts once.
            val newRecipe = recipe.id !in old.fromRecipeIds
            result[index] =
                old.copy(
                    amount = listOf(old.amount, newItem.amount).filter { it.isNotBlank() }.joinToString(" + "),
                    storeSection = old.storeSection.takeUnless { it == StoreSection.OTHER } ?: newItem.storeSection,
                    // Only something more to buy puts a checked item back to Still looking.
                    gotIt = old.gotIt && newItem.amount.isBlank(),
                    fromRecipeIds = old.fromRecipeIds + recipe.id,
                    quantity = if (newRecipe) {
                        (old.quantity + 1).coerceAtMost(
                            GroceryItem.MAX_QUANTITY,
                        )
                    } else {
                        old.quantity
                    },
                    imageId = old.imageId ?: newItem.imageId,
                )
        }
    }
    return copy(items = result)
}
