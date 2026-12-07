package org.hack4impact.risedc.recipes.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.hack4impact.risedc.core.data.locations.SavedLocationStore
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.ui.placeholder.PlaceholderScreen
import org.hack4impact.risedc.recipes.cookbook.cookbookGraph
import org.hack4impact.risedc.recipes.groceries.groceriesGraph
import org.hack4impact.risedc.recipes.home.HomeScreen
import org.hack4impact.risedc.recipes.settings.AddLocationScreen
import org.hack4impact.risedc.recipes.settings.SettingsScreen
import org.koin.compose.koinInject
import org.hack4impact.risedc.recipes.recipe.recipeGraph

// The placeholder Library and Pick a Meal open the first bundled recipe until they are built.
private val SAMPLE_RECIPE_ID = BundledRecipes.all.first().id

/** The Recipes nav graph. Placeholders remain for screens not built yet; swap in real screens as they land. */
@Composable
fun RecipesNavHost(navController: NavHostController = rememberNavController()) {
    val back: () -> Unit = { navController.popBackStack() }
    val locationStore = koinInject<SavedLocationStore>()
    val locationsFlow = remember(locationStore) { locationStore.observeAll() }
    val savedLocations by locationsFlow.collectAsState(emptyList())

    NavHost(navController = navController, startDestination = RecipesRoute.Home) {
        composable<RecipesRoute.Home> {
            HomeScreen(
                onCreateRecipeClick = { navController.navigate(RecipesRoute.Snap) },
                onRecipesClick = { navController.navigate(RecipesRoute.Library) },
                onGroceriesClick = { navController.navigate(RecipesRoute.GroceryList) },
                onAddRecipeClick = { navController.navigate(RecipesRoute.AddRecipe) },
                onSettingsClick = { navController.navigate(RecipesRoute.Settings) },
                savedLocations = savedLocations,
            )
        }
        composable<RecipesRoute.Settings> {
            SettingsScreen(
                savedLocations = savedLocations,
                onBack = back,
                onAddLocation = { navController.navigate(RecipesRoute.AddLocation()) },
                onEditLocation = { locationId ->
                    navController.navigate(RecipesRoute.AddLocation(locationId))
                },
            )
        }
        composable<RecipesRoute.AddLocation> { entry ->
            val route = entry.toRoute<RecipesRoute.AddLocation>()
            AddLocationScreen(
                locationStore = locationStore,
                locationId = route.locationId,
                onBack = back,
                onSaved = back,
                onGroceriesClick = { navController.navigate(RecipesRoute.GroceriesHome) },
                onAddRecipeClick = { navController.navigate(RecipesRoute.Cookbook) },
                onSettingsClick = { navController.navigate(RecipesRoute.StaffSettings) },
            )
        }
        cookbookGraph(navController)
        composable<RecipesRoute.Library> {
            PlaceholderScreen(
                title = "Library",
                onBack = back,
                links = listOf(
                    "Get Ready" to { navController.navigate(RecipesRoute.GetReady(SAMPLE_RECIPE_ID)) },
                    "Snap & Cook" to { navController.navigate(RecipesRoute.Snap) },
                    "Groceries" to { navController.navigate(RecipesRoute.GroceriesHome) },
                    "Staff" to { navController.navigate(RecipesRoute.StaffHome) },
                ),
            )
        }
        recipeGraph(navController)

        composable<RecipesRoute.Snap> {
            PlaceholderScreen(
                title = "Snap",
                onBack = back,
                links = listOf("What I See" to { navController.navigate(RecipesRoute.WhatISee) }),
            )
        }
        composable<RecipesRoute.WhatISee> {
            PlaceholderScreen(
                title = "What I See",
                onBack = back,
                links = listOf("Pick a Meal" to { navController.navigate(RecipesRoute.PickAMeal) }),
            )
        }
        composable<RecipesRoute.PickAMeal> {
            PlaceholderScreen(
                title = "Pick a Meal",
                onBack = back,
                links = listOf("Get Ready" to { navController.navigate(RecipesRoute.GetReady(SAMPLE_RECIPE_ID)) }),
            )
        }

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
