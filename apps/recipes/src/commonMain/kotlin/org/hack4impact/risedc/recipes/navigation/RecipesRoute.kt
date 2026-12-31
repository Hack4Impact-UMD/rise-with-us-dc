package org.hack4impact.risedc.recipes.navigation

import kotlinx.serialization.Serializable

/**
 * Every screen in the Recipes app (spec: Screens). All of them are open to everyone; there is no staff mode:
 *   Home → Library → GetReady → Cook(step 0..n); Finish on the last step closes the recipe
 *   Home → Snap → GetReady → Cook → Snap (Snap & Cook: Finish returns to Snap, which asks to save the recipe)
 *   Home → GroceriesHome → GroceryDraft[GroceryEdit → GroceryQuantities] → ShoppingList
 *   Home → Cookbook → CustomRecipeDraft[CustomRecipeInfo → CustomRecipeSteps]; Cookbook → GetReady
 *   Cookbook → RecipePreview
 *   Home → Settings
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

    /**
     * Nested graph for the two Add Recipe screens, which share one draft. If [recipeId] is set, they edit that saved
     * recipe; otherwise they add a new one. Popping the graph discards the draft.
     */
    @Serializable
    data class CustomRecipeDraft(val recipeId: String? = null) : RecipesRoute

    /** Add Recipe, screen 1 (Figma 383:1143): information, ingredients and utensils. */
    @Serializable
    data object CustomRecipeInfo : RecipesRoute

    /** Add Recipe, screen 2 (Figma 386:1910): the steps, and Save. */
    @Serializable
    data object CustomRecipeSteps : RecipesRoute

    /** A saved recipe on one page, to check it: nothing to tick, no steps to go through, nothing read aloud. */
    @Serializable
    data class RecipePreview(val recipeId: String) : RecipesRoute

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

    /**
     * Snap & Cook ("Create Recipe"): take a photo, pick one of Gemini's recipes, and after cooking it, save it or
     * not. One route; its states live in its ViewModel.
     */
    @Serializable
    data object Snap : RecipesRoute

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

    /** Read steps aloud, and Snap & Cook, on or off for this device. */
    @Serializable
    data object Settings : RecipesRoute
}
