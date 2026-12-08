package org.hack4impact.risedc.recipes.recipe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import org.hack4impact.risedc.recipes.navigation.RecipesTab
import org.hack4impact.risedc.recipes.navigation.backFrom
import org.hack4impact.risedc.recipes.navigation.ifResumed
import org.hack4impact.risedc.recipes.navigation.navBarFor
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * A recipe's pages (task 17). Back-stack rules:
 * - [RecipesRoute.GetReady] is the checklist; its ViewModel holds the recipe and the ticks, so they are
 *   still there when Back on the first step comes back to it, and a recipe opened again starts fresh.
 *   The steps share that ViewModel, so the recipe is loaded once, not again (with a spinner) per step.
 * - Each step is its own [RecipesRoute.Cook] entry, so the system back gesture goes to the previous
 *   step, like the Back button (which pops; it never pushes a step).
 * - Finish, on the last step, closes the whole recipe (checklist and steps), back to wherever it was
 *   opened from, and forgets the saved step. There is no Done screen: the design has none.
 * - Keep cooking, on the checklist of a recipe left part way through, pushes every step up to the saved
 *   one, so Back and system back still step backward through them to the checklist.
 * - Every tap goes through [ifResumed], so a double tap can't navigate twice.
 */
fun NavGraphBuilder.recipeGraph(navController: NavController) {
    fun back(entry: NavBackStackEntry) = navController.backFrom(entry)
    val navBar = navController.navBarFor(RecipesTab.Recipes)

    composable<RecipesRoute.GetReady> { entry ->
        val recipeId = entry.toRoute<RecipesRoute.GetReady>().recipeId
        val viewModel = koinViewModel<RecipeViewModel> { parametersOf(recipeId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        RecipeChecklistScreen(
            state = state,
            onToggle = viewModel::toggle,
            onStartCooking = {
                entry.ifResumed {
                    if (viewModel.startCooking()) navController.navigate(RecipesRoute.Cook(recipeId, step = 0))
                }
            },
            onKeepCooking = { step ->
                entry.ifResumed {
                    for (each in 0..step) navController.navigate(RecipesRoute.Cook(recipeId, each))
                }
            },
            onBack = back(entry),
            navBar = navBar,
        )
    }
    composable<RecipesRoute.Cook> { entry ->
        val route = entry.toRoute<RecipesRoute.Cook>()
        // The checklist's entry, under these steps (or this step's own, if it was opened some other way).
        val owner = remember(entry) {
            runCatching { navController.getBackStackEntry<RecipesRoute.GetReady>() }
                .getOrNull()
                ?.takeIf { it.toRoute<RecipesRoute.GetReady>().recipeId == route.recipeId }
                ?: entry
        }
        val viewModel = koinViewModel<RecipeViewModel>(viewModelStoreOwner = owner) { parametersOf(route.recipeId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        RecipeStepScreen(
            state = state,
            step = route.step,
            onShown = { warnings -> viewModel.showStep(route.step, warnings) },
            onHidden = { viewModel.hideStep(route.step) },
            onBack = back(entry),
            onNext = { entry.ifResumed { navController.navigate(RecipesRoute.Cook(route.recipeId, route.step + 1)) } },
            onFinish = {
                entry.ifResumed {
                    viewModel.finish()
                    navController.closeRecipe()
                }
            },
            navBar = navBar,
        )
    }
}

/** Finish: pops the recipe's checklist and steps; if the checklist isn't on the stack, goes Home. */
private fun NavController.closeRecipe() {
    if (!popBackStack<RecipesRoute.GetReady>(inclusive = true)) popBackStack<RecipesRoute.Home>(inclusive = false)
}
