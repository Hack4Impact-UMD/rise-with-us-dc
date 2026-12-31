package org.hack4impact.risedc.recipes

import androidx.compose.runtime.Composable
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.di.debugSnapAndCook
import org.hack4impact.risedc.core.data.di.keyApiModule
import org.hack4impact.risedc.core.data.network.RiseApp
import org.hack4impact.risedc.core.data.recipes.BundledRecipeSource
import org.hack4impact.risedc.core.data.recipes.MealSource
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.SavedRecipeSource
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.core.data.recipes.publishedMeals
import org.hack4impact.risedc.core.data.recipes.savedRecipes
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.core.data.snap.SnapDebugLog
import org.hack4impact.risedc.core.ui.camera.hasCamera
import org.hack4impact.risedc.core.ui.theme.RiseTheme
import org.hack4impact.risedc.recipes.cookbook.CookbookViewModel
import org.hack4impact.risedc.recipes.cookbook.CustomRecipeViewModel
import org.hack4impact.risedc.recipes.cookbook.bundledCookbook
import org.hack4impact.risedc.recipes.groceries.GroceriesHomeViewModel
import org.hack4impact.risedc.recipes.groceries.GroceryDraftViewModel
import org.hack4impact.risedc.recipes.groceries.ShoppingListViewModel
import org.hack4impact.risedc.recipes.library.LibraryViewModel
import org.hack4impact.risedc.recipes.navigation.RecipesNavHost
import org.hack4impact.risedc.recipes.recipe.RecipeViewModel
import org.hack4impact.risedc.recipes.settings.SettingsViewModel
import org.hack4impact.risedc.recipes.snap.FakeSnapAndCook
import org.hack4impact.risedc.recipes.snap.GeneratedRecipes
import org.hack4impact.risedc.recipes.snap.SnapAccess
import org.hack4impact.risedc.recipes.snap.SnapViewModel
import org.hack4impact.risedc.recipes.snap.withGenerated
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Root composable for Android, iOS and web. Call [initRecipesKoin] first. */
@Composable
fun RecipesApp() {
    RiseTheme {
        RecipesNavHost()
    }
}

/**
 * Recipes-only bindings (ViewModels, repositories). Register them here.
 *
 * @param debugBuild replaces the data layer's Snap & Cook, so its screens can be tried before the safety policy is
 *   confirmed. Release builds keep the data layer's (switched off until then).
 * @param useKeyApi in a debug build: true sends photos to the dev key API, which has a made-up test policy
 *   ([debugSnapAndCook]); false binds [FakeSnapAndCook].
 */
@OptIn(ExperimentalUuidApi::class)
fun recipesModule(debugBuild: Boolean, useKeyApi: Boolean) = module {
    // The bundled cookbook recipes (JSON files, read once), then the saved ones.
    single<BundledRecipeSource> { bundledCookbook() }
    single<MealSource> { get<RecipeStore>().publishedMeals(get()) }
    // Snap & Cook's unsaved recipes, in memory; the recipe pages find them by id before the bundled and saved ones.
    single { GeneratedRecipes() }
    single<RecipeLookup> { get<RecipeStore>().lookup(get()).withGenerated(get()) }
    single<Clock> { Clock.System }
    viewModel { GroceriesHomeViewModel(get(), get()) }
    viewModel { p -> GroceryDraftViewModel(p.get(), get(), get(), get(), newId = { Uuid.random().toString() }) }
    viewModel { p -> ShoppingListViewModel(p.get(), get()) }
    // Custom recipes (decision 0012) and saved Snap & Cook recipes: Edit Cookbook lists, edits and deletes them.
    single<SavedRecipeSource> { get<RecipeStore>().savedRecipes(get()) }
    viewModel { CookbookViewModel(get(), get(), get()) }
    viewModel { p -> CustomRecipeViewModel(p.get(), get(), get(), newId = { Uuid.random().toString() }) }
    // The Recipes list, and a recipe's checklist and steps (task 17).
    viewModel { LibraryViewModel(get()) }
    viewModel { p -> RecipeViewModel(p.get(), get(), get(), get(), get(), get(), get()) }
    single { RecipesStartup(get(), get()) }
    // Snap & Cook (task 22): one Snap screen per session; its unsaved recipes live in GeneratedRecipes.
    if (debugBuild && useKeyApi) {
        // Debug only: the real Snap & Cook on rise-dc-dev, and its full output on the error screen.
        single { SnapDebugLog() }
        single<SnapAndCook> { debugSnapAndCook(get()) }
    } else if (debugBuild) {
        single<SnapAndCook> { FakeSnapAndCook(get()) }
    }
    single { SnapAccess(get(), hasCamera) }
    viewModel { (hasCamera: Boolean) -> SnapViewModel(get(), get(), get(), get(), hasCamera, debugLog = getOrNull()) }
    viewModel { SettingsViewModel(get(), get()) }
}

/**
 * @param debugBuild see [recipesModule]; entry points pass true for debug builds only.
 * @param debugToken debug builds only: an App Check debug token for the dev key API. Without one, Snap & Cook is fake.
 */
fun initRecipesKoin(debugBuild: Boolean = false, debugToken: String = "", config: KoinAppDeclaration = {}) = initKoin(
    dataModule,
    keyApiModule(RiseApp.RECIPES, debugBuild, debugToken),
    recipesModule(debugBuild, useKeyApi = debugToken.isNotBlank()),
    config = config,
)
