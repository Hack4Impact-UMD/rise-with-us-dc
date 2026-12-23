package org.hack4impact.risedc.recipes.snap

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.hack4impact.risedc.core.ui.camera.hasCamera
import org.hack4impact.risedc.core.ui.camera.rememberPhotoCapture
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import org.hack4impact.risedc.recipes.navigation.RecipesTab
import org.hack4impact.risedc.recipes.navigation.ifResumed
import org.hack4impact.risedc.recipes.navigation.navBarFor
import org.hack4impact.risedc.recipes.navigation.navigateToTab
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Snap & Cook ([RecipesRoute.Snap]): one route with five states (plan §3). Back-stack rules:
 * - Back (the button and the system's) goes through [SnapViewModel.back]: from Working, an error or Results it
 *   stays on Snap; from Loading, Ready or a final error with no earlier recipes it leaves.
 * - A card opens the recipe ([RecipesRoute.GetReady]) above Snap; Finish pops back to Snap, which then asks
 *   whether to save it.
 * - The Recipes and Groceries tabs drop Snap, unless it has unsaved recipes: then they open above it, and the camera
 *   tab or Back returns to those recipes. Go to Recipes does the same as the Recipes tab.
 * - Every tap that navigates goes through [ifResumed], so a double tap can't navigate twice.
 */
fun NavGraphBuilder.snapScreen(navController: NavController) {
    val navBar = navController.navBarFor(RecipesTab.Snap)
    composable<RecipesRoute.Snap> { entry ->
        val viewModel = koinViewModel<SnapViewModel> { parametersOf(hasCamera) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        val capture = rememberPhotoCapture(onPhoto = viewModel::onPhoto, onError = viewModel::onCameraFailed)
        val generated = koinInject<GeneratedRecipes>()
        val back = { entry.ifResumed { if (!viewModel.back()) navController.popBackStack() } }
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None)) { back() }
        SnapScreen(
            state = state,
            actions = SnapActions(
                onTakePhoto = { capture?.invoke() ?: viewModel.onCameraFailed() },
                onTryAgain = viewModel::tryAgain,
                onOpen = { recipeId -> entry.ifResumed { navController.navigate(RecipesRoute.GetReady(recipeId)) } },
                onSave = viewModel::save,
                onDontSave = viewModel::dontSave,
                onGoToRecipes = {
                    entry.ifResumed {
                        navController.navigateToTab(RecipesRoute.Library, keepSnap = generated.hasUnsaved)
                        // The message is done with: coming back shows the earlier recipes, if there are any.
                        viewModel.back()
                    }
                },
                onBack = back,
            ),
            navBar = navBar,
        )
    }
}
