package org.hack4impact.risedc.recipes.groceries

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import kotlinx.coroutines.launch
import org.hack4impact.risedc.recipes.navigation.RecipesNavBar
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import org.hack4impact.risedc.recipes.navigation.RecipesTab
import org.hack4impact.risedc.recipes.navigation.onRecipesTab
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The Groceries screens. Back-stack rules:
 * - Edit List / Use Last-Made List open the [RecipesRoute.GroceryDraft] graph (screens 2 and 4).
 * - Make List replaces the whole draft graph with the Shopping List, so Back from it lands on
 *   Groceries Home and a saved draft can't be saved twice.
 * - Finish and Back from the Shopping List both return to Groceries Home.
 */
fun NavGraphBuilder.groceriesGraph(navController: NavController) {
    val back: () -> Unit = { navController.popBackStack() }
    val navBar: @Composable () -> Unit = {
        RecipesNavBar(selected = RecipesTab.Groceries, onTab = navController::onRecipesTab)
    }

    composable<RecipesRoute.GroceriesHome> {
        val viewModel = koinViewModel<GroceriesHomeViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()
        GroceriesHomeScreen(
            state = state,
            onBack = back,
            onUseLastMade = { listId -> navController.navigate(RecipesRoute.GroceryDraft(fromListId = listId)) },
            onToggleMeal = viewModel::toggle,
            onEditList = {
                navController.navigate(RecipesRoute.GroceryDraft(recipeIds = viewModel.selectedInGridOrder()))
            },
            navBar = navBar,
        )
    }

    navigation<RecipesRoute.GroceryDraft>(startDestination = RecipesRoute.GroceryEdit) {
        composable<RecipesRoute.GroceryEdit> { entry ->
            val viewModel = draftViewModel(navController, entry)
            val state by viewModel.state.collectAsStateWithLifecycle()
            EditListScreen(
                viewModel = viewModel,
                state = state,
                onBack = back,
                onAddNumbers = { navController.navigate(RecipesRoute.GroceryQuantities) },
                navBar = navBar,
            )
        }
        composable<RecipesRoute.GroceryQuantities> { entry ->
            val viewModel = draftViewModel(navController, entry)
            val state by viewModel.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            QuantitiesScreen(
                viewModel = viewModel,
                state = state,
                onBack = back,
                onMakeList = { scope.launch { navController.openSavedList(viewModel.makeList()) } },
                navBar = navBar,
            )
        }
    }

    composable<RecipesRoute.ShoppingList> { entry ->
        val listId = entry.toRoute<RecipesRoute.ShoppingList>().listId
        val viewModel = koinViewModel<ShoppingListViewModel> { parametersOf(listId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        ShoppingListScreen(
            state = state,
            onBack = back,
            onToggle = viewModel::toggle,
            onFinish = navController::finishShopping,
            navBar = navBar,
        )
    }
}

/**
 * After Make List: replaces the draft graph with the saved list. Only from screen 4, so a second tap
 * that slipped through can't navigate twice.
 */
private fun NavController.openSavedList(listId: String) {
    if (currentBackStackEntry?.destination?.hasRoute<RecipesRoute.GroceryQuantities>() != true) return
    navigate(RecipesRoute.ShoppingList(listId)) {
        popUpTo<RecipesRoute.GroceryDraft> { inclusive = true }
    }
}

/** Finish: back to Groceries Home (it is normally right below the Shopping List). */
private fun NavController.finishShopping() {
    if (!popBackStack<RecipesRoute.GroceriesHome>(inclusive = false)) {
        navigate(RecipesRoute.GroceriesHome) { popUpTo<RecipesRoute.Home> { inclusive = false } }
    }
}

/** Screens 2 and 4 share one ViewModel, owned by the draft graph's back-stack entry. */
@Composable
private fun draftViewModel(navController: NavController, entry: NavBackStackEntry): GroceryDraftViewModel {
    val graphEntry = remember(entry) { navController.getBackStackEntry<RecipesRoute.GroceryDraft>() }
    val start = remember(graphEntry) { graphEntry.toRoute<RecipesRoute.GroceryDraft>() }
    return koinViewModel(viewModelStoreOwner = graphEntry) { parametersOf(start) }
}
