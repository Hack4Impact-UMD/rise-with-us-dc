package org.hack4impact.risedc.recipes.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.hack4impact.risedc.core.ui.placeholder.PlaceholderScreen
import org.hack4impact.risedc.recipes.RecipesStartup
import org.hack4impact.risedc.recipes.cookbook.cookbookGraph
import org.hack4impact.risedc.recipes.groceries.groceriesGraph
import org.hack4impact.risedc.recipes.home.HomeScreen
import org.hack4impact.risedc.recipes.library.libraryScreen
import org.hack4impact.risedc.recipes.recipe.recipeGraph
import org.hack4impact.risedc.recipes.snap.snapScreen
import org.koin.compose.koinInject

/**
 * The Recipes nav graph. Placeholders remain for screens not built yet; swap in real screens as they land.
 *
 * Once per app start, a recipe left part way through opens on its checklist, above Home, with Keep cooking.
 */
@Composable
fun RecipesNavHost(navController: NavHostController = rememberNavController()) {
    val back: () -> Unit = { navController.popBackStack() }
    val startup = koinInject<RecipesStartup>()
    LaunchedEffect(Unit) {
        startup.onAppStart()
        val recipeId = startup.recipeToResume() ?: return@LaunchedEffect
        // Only from Home: a back stack restored after the system closed the app is left as it was.
        if (navController.currentDestination?.hasRoute<RecipesRoute.Home>() == true) {
            navController.navigate(RecipesRoute.GetReady(recipeId))
        }
    }

    NavHost(navController = navController, startDestination = RecipesRoute.Home) {
        composable<RecipesRoute.Home> { entry ->
            HomeScreen(
                onCreateRecipeClick = { entry.ifResumed { navController.navigate(RecipesRoute.Snap) } },
                onRecipesClick = { navController.navigate(RecipesRoute.Library) },
                onGroceriesClick = { navController.navigate(RecipesRoute.GroceriesHome) },
                onAddRecipeClick = { navController.navigate(RecipesRoute.Cookbook) },
                onSettingsClick = { navController.navigate(RecipesRoute.StaffSettings) },
            )
        }
        cookbookGraph(navController)
        libraryScreen(navController)
        recipeGraph(navController)

        snapScreen(navController)

        groceriesGraph(navController)

        composable<RecipesRoute.StaffHome> {
            PlaceholderScreen(
                title = "Staff",
                onBack = back,
                links = listOf(
                    "Editor" to { navController.navigate(RecipesRoute.StaffEditor()) },
                    "Approval Queue" to { navController.navigate(RecipesRoute.ApprovalQueue) },
                    "Settings" to { navController.navigate(RecipesRoute.StaffSettings) },
                ),
            )
        }
        composable<RecipesRoute.StaffEditor> { entry ->
            val recipeId = entry.toRoute<RecipesRoute.StaffEditor>().recipeId
            PlaceholderScreen(title = "Editor (${recipeId ?: "new"})", onBack = back)
        }
        composable<RecipesRoute.ApprovalQueue> {
            PlaceholderScreen(title = "Approval Queue", onBack = back)
        }
        composable<RecipesRoute.StaffSettings> {
            PlaceholderScreen(title = "Settings", onBack = back)
        }
    }
}
