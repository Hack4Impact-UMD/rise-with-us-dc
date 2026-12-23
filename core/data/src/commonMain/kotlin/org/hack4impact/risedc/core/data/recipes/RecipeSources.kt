package org.hack4impact.risedc.core.data.recipes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus

/**
 * The meals offered under Groceries "Meals to Make" and on the Recipes list: published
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
fun RecipeStore.publishedMeals(bundled: BundledRecipeSource): MealSource = MealSource {
    flow {
        val cookbook = bundled.recipes()
        val bundledIds = cookbook.map { it.id }.toSet()
        emitAll(
            observeAll().map { saved ->
                (cookbook + saved.filterNot { it.id in bundledIds }).filter { it.status == RecipeStatus.PUBLISHED }
            },
        )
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
fun RecipeStore.savedRecipes(bundled: BundledRecipeSource): SavedRecipeSource = SavedRecipeSource {
    flow {
        val bundledIds = bundled.recipes().map { it.id }.toSet()
        emitAll(observeAll().map { saved -> saved.filter { it.id !in bundledIds } })
    }
}

/** [RecipeLookup] over [bundled] and the saved recipes; a bundled recipe wins over a saved one with its id. */
fun RecipeStore.lookup(bundled: BundledRecipeSource): RecipeLookup = RecipeLookup { ids ->
    val byId = bundled.recipes().associateBy { it.id }
    ids.mapNotNull { id -> byId[id] ?: get(id) }
}
