package org.hack4impact.risedc.recipes

import androidx.compose.runtime.Composable
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.recipes.CustomRecipeSource
import org.hack4impact.risedc.core.data.recipes.MealSource
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.customRecipes
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.core.data.recipes.publishedMeals
import org.hack4impact.risedc.core.ui.theme.RiseTheme
import org.hack4impact.risedc.recipes.cookbook.CookbookViewModel
import org.hack4impact.risedc.recipes.cookbook.CustomRecipeViewModel
import org.hack4impact.risedc.recipes.groceries.GroceriesHomeViewModel
import org.hack4impact.risedc.recipes.groceries.GroceryDraftViewModel
import org.hack4impact.risedc.recipes.groceries.ShoppingListViewModel
import org.hack4impact.risedc.recipes.library.LibraryViewModel
import org.hack4impact.risedc.recipes.navigation.RecipesNavHost
import org.hack4impact.risedc.recipes.recipe.RecipeViewModel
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

/** Recipes-only bindings (ViewModels, repositories). Register them here. */
@OptIn(ExperimentalUuidApi::class)
val recipesModule = module {
    // Bundled cookbook recipes (placeholders until task 17) plus the saved ones.
    single<MealSource> { get<RecipeStore>().publishedMeals() }
    single<RecipeLookup> { get<RecipeStore>().lookup() }
    single<Clock> { Clock.System }
    viewModel { GroceriesHomeViewModel(get(), get()) }
    viewModel { p -> GroceryDraftViewModel(p.get(), get(), get(), get(), newId = { Uuid.random().toString() }) }
    viewModel { p -> ShoppingListViewModel(p.get(), get()) }
    // Custom recipes (decision 0012).
    single<CustomRecipeSource> { get<RecipeStore>().customRecipes() }
    viewModel { CookbookViewModel(get()) }
    viewModel { CustomRecipeViewModel(get(), newId = { Uuid.random().toString() }) }
    // The Recipes list, and a recipe's checklist and steps (task 17).
    viewModel { LibraryViewModel(get()) }
    viewModel { p -> RecipeViewModel(p.get(), get(), get(), get(), get(), get()) }
    single { RecipesStartup(get(), get()) }
}

fun initRecipesKoin(config: KoinAppDeclaration = {}) = initKoin(dataModule, recipesModule, config = config)
