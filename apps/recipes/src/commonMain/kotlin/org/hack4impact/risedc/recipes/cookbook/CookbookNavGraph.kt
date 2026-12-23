package org.hack4impact.risedc.recipes.cookbook

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import org.hack4impact.risedc.recipes.navigation.RecipesTab
import org.hack4impact.risedc.recipes.navigation.backFrom
import org.hack4impact.risedc.recipes.navigation.ifResumed
import org.hack4impact.risedc.recipes.navigation.navBarFor
import org.hack4impact.risedc.recipes.recipe.RecipePreviewScreen
import org.hack4impact.risedc.recipes.recipe.RecipeViewModel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Custom recipes (decision 0012). Back-stack rules:
 * - Edit Cookbook's Add New Recipe opens the [RecipesRoute.CustomRecipeDraft] graph (both Add Recipe screens).
 * - Save pops the whole draft graph, so Back from Edit Cookbook can't return into a saved draft, and the
 *   draft can't be saved twice. Both draft screens watch for the save, so the draft still closes if the
 *   user went back to the first screen while it was writing. Back from the first screen discards the draft.
 * - Tapping a recipe opens it in the existing recipe flow ([RecipesRoute.GetReady]); no Gemini call.
 * - A recipe's three dots offer Edit (the same draft graph, filled in from the recipe), Preview
 *   ([RecipesRoute.RecipePreview]) and Delete, which asks first, then removes it everywhere; the screen stays.
 * - Every tap goes through [ifResumed], so a double tap can't navigate twice.
 */
fun NavGraphBuilder.cookbookGraph(navController: NavController) {
    fun back(entry: NavBackStackEntry) = navController.backFrom(entry)
    val navBar = navController.navBarFor(RecipesTab.Recipes)

    composable<RecipesRoute.Cookbook> { entry ->
        val viewModel = koinViewModel<CookbookViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()
        CookbookScreen(
            state = state,
            onBack = back(entry),
            onAddNew = { entry.ifResumed { navController.navigate(RecipesRoute.CustomRecipeDraft()) } },
            onOpen = { recipeId -> entry.ifResumed { navController.navigate(RecipesRoute.GetReady(recipeId)) } },
            onEdit = { recipeId ->
                entry.ifResumed { navController.navigate(RecipesRoute.CustomRecipeDraft(recipeId)) }
            },
            onPreview = { recipeId ->
                entry.ifResumed { navController.navigate(RecipesRoute.RecipePreview(recipeId)) }
            },
            onRequestDelete = viewModel::requestDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onCancelDelete = viewModel::cancelDelete,
            navBar = navBar,
        )
    }

    composable<RecipesRoute.RecipePreview> { entry ->
        val recipeId = entry.toRoute<RecipesRoute.RecipePreview>().recipeId
        val viewModel = koinViewModel<RecipeViewModel> { parametersOf(recipeId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        RecipePreviewScreen(state = state, onBack = back(entry), navBar = navBar)
    }

    navigation<RecipesRoute.CustomRecipeDraft>(startDestination = RecipesRoute.CustomRecipeInfo) {
        composable<RecipesRoute.CustomRecipeInfo> { entry ->
            val viewModel = draftViewModel(navController, entry)
            val state by viewModel.state.collectAsStateWithLifecycle()
            CloseDraftWhenSaved(navController, state.savedId)
            RecipeInfoScreen(
                viewModel = viewModel,
                state = state,
                onBack = back(entry),
                onContinue = { entry.ifResumed { navController.navigate(RecipesRoute.CustomRecipeSteps) } },
                navBar = navBar,
            )
        }
        composable<RecipesRoute.CustomRecipeSteps> { entry ->
            val viewModel = draftViewModel(navController, entry)
            val state by viewModel.state.collectAsStateWithLifecycle()
            CloseDraftWhenSaved(navController, state.savedId)
            RecipeStepsScreen(viewModel = viewModel, state = state, onBack = back(entry), navBar = navBar)
        }
    }
}

/**
 * Once Save has written the recipe ([savedId] is set; the save itself runs in the ViewModel), drops the
 * draft graph, back to Edit Cookbook. Only while a draft screen is on top, so it runs once even if both
 * draft screens are composed during a transition.
 */
@Composable
private fun CloseDraftWhenSaved(navController: NavController, savedId: String?) {
    LaunchedEffect(savedId) {
        if (savedId == null) return@LaunchedEffect
        val top = navController.currentBackStackEntry?.destination ?: return@LaunchedEffect
        if (top.parent?.hasRoute<RecipesRoute.CustomRecipeDraft>() == true) {
            navController.popBackStack<RecipesRoute.CustomRecipeDraft>(inclusive = true)
        }
    }
}

/** Both Add Recipe screens share one ViewModel, owned by the draft graph's back-stack entry. */
@Composable
private fun draftViewModel(navController: NavController, entry: NavBackStackEntry): CustomRecipeViewModel {
    val graphEntry = remember(entry) { navController.getBackStackEntry<RecipesRoute.CustomRecipeDraft>() }
    val start = remember(graphEntry) { graphEntry.toRoute<RecipesRoute.CustomRecipeDraft>() }
    return koinViewModel(viewModelStoreOwner = graphEntry) { parametersOf(start) }
}
