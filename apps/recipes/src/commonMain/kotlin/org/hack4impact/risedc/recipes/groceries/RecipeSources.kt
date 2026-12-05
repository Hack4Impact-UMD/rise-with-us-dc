package org.hack4impact.risedc.recipes.groceries

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.data.recipes.RecipeStore

/**
 * The meals offered under "Meals to Make": published recipes, in display order.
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
 * [RecipeStatus.PUBLISHED] ones are meals (not drafts or pending Snap & Cook). A saved recipe with a
 * bundled recipe's id is left out: the bundled one wins.
 */
fun RecipeStore.publishedMeals(bundled: List<Recipe> = BundledRecipes.all): MealSource {
    val bundledIds = bundled.map { it.id }.toSet()
    return MealSource {
        observeAll().map { saved ->
            (bundled + saved.filterNot { it.id in bundledIds }).filter { it.status == RecipeStatus.PUBLISHED }
        }
    }
}

/** [RecipeLookup] over [bundled] and the saved recipes; a bundled recipe wins over a saved one with its id. */
fun RecipeStore.lookup(bundled: List<Recipe> = BundledRecipes.all): RecipeLookup {
    val byId = bundled.associateBy { it.id }
    return RecipeLookup { ids -> ids.mapNotNull { id -> byId[id] ?: get(id) } }
}
