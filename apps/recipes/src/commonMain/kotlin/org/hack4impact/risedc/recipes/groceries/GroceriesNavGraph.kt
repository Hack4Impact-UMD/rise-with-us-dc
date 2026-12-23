package org.hack4impact.risedc.recipes.groceries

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
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The Groceries screens. Back-stack rules:
 * - Edit List / Use Last-Made List open the [RecipesRoute.GroceryDraft] graph (screens 2 and 4).
 * - Make List replaces the whole draft graph with the Shopping List, so Back from it lands on
 *   Groceries Home and a saved draft can't be saved twice.
 * - Finish and Back from the Shopping List both return to Groceries Home. After Back (or after the app was
 *   closed), Groceries Home offers Keep Shopping, which opens that same list with its ticks; after Finish it doesn't.
 * - Every Back and forward tap goes through [ifResumed], so a double tap can't navigate twice (a second
 *   draft graph left on the stack would bring back a stale Edit screen after Make List).
 */
fun NavGraphBuilder.groceriesGraph(navController: NavController) {
    fun back(entry: NavBackStackEntry) = navController.backFrom(entry)
    val navBar = navController.navBarFor(RecipesTab.Groceries)

    composable<RecipesRoute.GroceriesHome> { entry ->
        val viewModel = koinViewModel<GroceriesHomeViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()
        GroceriesHomeScreen(
            state = state,
            onBack = back(entry),
            onKeepShopping = { listId ->
                entry.ifResumed { navController.navigate(RecipesRoute.ShoppingList(listId)) }
            },
            onUseLastMade = { listId ->
                entry.ifResumed { navController.navigate(RecipesRoute.GroceryDraft(fromListId = listId)) }
            },
            onToggleMeal = viewModel::toggle,
            onEditList = {
                entry.ifResumed {
                    navController.navigate(RecipesRoute.GroceryDraft(recipeIds = viewModel.selectedInGridOrder()))
                }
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
                onBack = back(entry),
                onAddNumbers = { entry.ifResumed { navController.navigate(RecipesRoute.GroceryQuantities) } },
                navBar = navBar,
            )
        }
        composable<RecipesRoute.GroceryQuantities> { entry ->
            val viewModel = draftViewModel(navController, entry)
            val state by viewModel.state.collectAsStateWithLifecycle()
            // Set once Make List has saved (the save itself runs in the ViewModel).
            LaunchedEffect(state.savedListId) { state.savedListId?.let { navController.openSavedList(it) } }
            QuantitiesScreen(
                viewModel = viewModel,
                state = state,
                onBack = back(entry),
                onMakeList = viewModel::makeList,
                navBar = navBar,
            )
        }
    }

    shoppingListScreen(navController, navBar)
}

private fun NavGraphBuilder.shoppingListScreen(navController: NavController, navBar: @Composable () -> Unit) {
    composable<RecipesRoute.ShoppingList> { entry ->
        val listId = entry.toRoute<RecipesRoute.ShoppingList>().listId
        val viewModel = koinViewModel<ShoppingListViewModel> { parametersOf(listId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        ShoppingListScreen(
            state = state,
            onBack = navController.backFrom(entry),
            onToggle = viewModel::toggle,
            onFinish = {
                entry.ifResumed {
                    viewModel.finish()
                    navController.finishShopping()
                }
            },
            navBar = navBar,
        )
    }
}

/** After Make List: replaces the draft graph with the saved list. Only from screen 4, so it can't navigate twice. */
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
