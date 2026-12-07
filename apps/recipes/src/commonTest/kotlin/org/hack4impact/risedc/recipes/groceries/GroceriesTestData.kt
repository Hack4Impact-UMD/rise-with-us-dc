package org.hack4impact.risedc.recipes.groceries

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.hack4impact.risedc.core.data.grocery.GroceryListStore
import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.MealSource
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.time.Clock
import kotlin.time.Instant

/** Made-up recipes and a fixed clock for the groceries ViewModel tests. */
internal object GroceriesTestData {
    const val NOW = 1_700_000_000_000L

    val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(NOW)
    }

    fun ids(): () -> String {
        var n = 0
        return { "list-${++n}" }
    }

    fun store() = GroceryListStore(MapSettings(), RiseJson)

    fun recipe(id: String, vararg ingredients: String, status: RecipeStatus = RecipeStatus.PUBLISHED) = Recipe(
        id = id,
        title = "Meal $id",
        minutes = 10,
        servings = 2,
        ingredients = ingredients.map { Ingredient(it, "1", imageId = "R01", storeSection = StoreSection.PANTRY) },
        source = RecipeSource.COOKBOOK,
        status = status,
    )

    fun lookupOf(vararg recipes: Recipe) = RecipeLookup { ids -> ids.mapNotNull { id -> recipes.find { it.id == id } } }

    class FakeMeals(initial: List<Recipe>) : MealSource {
        val meals = MutableStateFlow(initial)

        override fun observeMeals(): Flow<List<Recipe>> = meals
    }
}

/** ViewModels launch on Dispatchers.Main; tests run it on a test dispatcher. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class MainDispatcherTest {
    @BeforeTest
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMainDispatcher() = Dispatchers.resetMain()
}
