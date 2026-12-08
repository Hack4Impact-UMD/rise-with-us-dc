package org.hack4impact.risedc.core.data.recipes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus

/**
 * The meals offered under Groceries "Meals to Make" (and, in task 17, the Recipes list): published
 * recipes, in display order.
 * Bound to [publishedMeals]: the bundled cookbook recipes, then the saved ones.
 */
fun interface MealSource {
    fun observeMeals(): Flow<List<Recipe>>
}

/** Finds recipes by id, in the order asked for; unknown ids are skipped. Bound to [lookup]. */
fun interface RecipeLookup {
    suspend fun recipes(ids: List<String>): List<Recipe>
}

/**
 * [MealSource] over [bundled] (in cookbook order) followed by the saved recipes. Only
 * [RecipeStatus.PUBLISHED] ones are meals (not drafts or pending Snap & Cook). A saved Snap & Cook recipe is
 * always published (finished once, then saved by the participant: proposed decision 0016), so it is a meal too. A
 * saved recipe with a bundled recipe's id is left out: the bundled one wins.
 */
fun RecipeStore.publishedMeals(bundled: List<Recipe> = BundledRecipes.all): MealSource {
    val bundledIds = bundled.map { it.id }.toSet()
    return MealSource {
        observeAll().map { saved ->
            (bundled + saved.filterNot { it.id in bundledIds }).filter { it.status == RecipeStatus.PUBLISHED }
        }
    }
}

/**
 * The recipes saved on this device, in the order they were added: handwritten ones (decision 0012) and Snap & Cook
 * recipes the participant chose to save. Edit Cookbook lists them, and anyone can delete them there (D9).
 */
fun interface SavedRecipeSource {
    fun observeSaved(): Flow<List<Recipe>>
}

/**
 * [SavedRecipeSource] over the saved recipes that aren't [bundled]: [RecipeSource.COOKBOOK] (handwritten) and
 * [RecipeSource.GENERATED] (saved from Snap & Cook) alike.
 */
fun RecipeStore.savedRecipes(bundled: List<Recipe> = BundledRecipes.all): SavedRecipeSource {
    val bundledIds = bundled.map { it.id }.toSet()
    return SavedRecipeSource {
        observeAll().map { saved -> saved.filter { it.id !in bundledIds } }
    }
}

/** [RecipeLookup] over [bundled] and the saved recipes; a bundled recipe wins over a saved one with its id. */
fun RecipeStore.lookup(bundled: List<Recipe> = BundledRecipes.all): RecipeLookup {
    val byId = bundled.associateBy { it.id }
    return RecipeLookup { ids -> ids.mapNotNull { id -> byId[id] ?: get(id) } }
}
