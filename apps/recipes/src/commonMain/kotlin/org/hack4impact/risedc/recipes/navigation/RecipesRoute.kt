package org.hack4impact.risedc.recipes.navigation

import kotlinx.serialization.Serializable

/**
 * Every screen in the Recipes app (spec: Screens). Participant flow:
 *   Home → Library → GetReady → Cook(step 0..n); Finish on the last step closes the recipe
 *   Home → Snap → WhatISee → PickAMeal → GetReady
 *   Home → GroceriesHome → GroceryDraft[GroceryEdit → GroceryQuantities] → ShoppingList
 *   Home → Cookbook → CustomRecipeDraft[CustomRecipeInfo → CustomRecipeSteps]; Cookbook → GetReady
 * Staff: StaffHome → StaffEditor / ApprovalQueue / StaffSettings
 */
sealed interface RecipesRoute {
    @Serializable
    data object Home : RecipesRoute

    /**
     * Edit Cookbook (Figma 496:1870): the custom recipes saved on this device, and Add New Recipe.
     * Opened by Home's Add Recipe button.
     */
    @Serializable
    data object Cookbook : RecipesRoute

    /** Nested graph for the two Add Recipe screens, which share one draft. Popping the graph discards it. */
    @Serializable
    data object CustomRecipeDraft : RecipesRoute

    /** Add Recipe, screen 1 (Figma 383:1143): information, ingredients and utensils. */
    @Serializable
    data object CustomRecipeInfo : RecipesRoute

    /** Add Recipe, screen 2 (Figma 386:1910): the steps, and Save. */
    @Serializable
    data object CustomRecipeSteps : RecipesRoute

    @Serializable
    data object Settings : RecipesRoute

    @Serializable
    data class AddLocation(val locationId: String? = null) : RecipesRoute

    @Serializable
    data object Library : RecipesRoute

    @Serializable
    data class GetReady(val recipeId: String) : RecipesRoute

    /**
     * One destination per step, so system Back goes to the previous step. [step] is zero-based. There is
     * no Done screen (the design has none): Finish on the last step closes the recipe.
     */
    @Serializable
    data class Cook(val recipeId: String, val step: Int) : RecipesRoute

    @Serializable
    data object Snap : RecipesRoute

    @Serializable
    data object WhatISee : RecipesRoute

    @Serializable
    data object PickAMeal : RecipesRoute

    /** Groceries screen 1: Use Last-Made List, or tick Meals to Make and Edit List. */
    @Serializable
    data object GroceriesHome : RecipesRoute

    /**
     * Nested graph for Groceries screens 2 and 4, which share one draft. If [fromListId] is set, the
     * draft starts as a copy of that list with every tick cleared; otherwise it is built from
     * [recipeIds] (in grid order, possibly empty). Popping the graph discards the draft.
     */
    @Serializable
    data class GroceryDraft(val recipeIds: List<String> = emptyList(), val fromListId: String? = null) : RecipesRoute

    /** Groceries screen 2: Edit Shopping List (with the Add Ingredient sheet). */
    @Serializable
    data object GroceryEdit : RecipesRoute

    /** Groceries screen 4: Number of Ingredients. */
    @Serializable
    data object GroceryQuantities : RecipesRoute

    /** Groceries screen 6: a saved list, ticked off in the store. */
    @Serializable
    data class ShoppingList(val listId: String) : RecipesRoute

    @Serializable
    data object StaffHome : RecipesRoute

    /** [recipeId] null = new recipe. */
    @Serializable
    data class StaffEditor(val recipeId: String? = null) : RecipesRoute

    @Serializable
    data object ApprovalQueue : RecipesRoute

    @Serializable
    data object StaffSettings : RecipesRoute
}
