package org.hack4impact.risedc.recipes.groceries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import org.hack4impact.risedc.core.data.grocery.GroceryListStore
import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipeSource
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

    val noBundledRecipes = BundledRecipeSource { emptyList() }

    fun lookupOf(vararg recipes: Recipe) = RecipeLookup { ids -> ids.mapNotNull { id -> recipes.find { it.id == id } } }

    class FakeMeals(initial: List<Recipe>) : MealSource {
        val meals = MutableStateFlow(initial)

        override fun observeMeals(): Flow<List<Recipe>> = meals
    }
}

/** ViewModels launch on Dispatchers.Main; tests run it on a test dispatcher. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class MainDispatcherTest {
    /** ViewModels made by a test; cleared after it, before Main is reset, so none of their work outlives the test. */
    private val testViewModels = ViewModelStore()
    private var testViewModelCount = 0

    /** Clears this ViewModel after the test (see [testViewModels]). */
    protected fun <V : ViewModel> V.clearedAfterTest(): V = also { testViewModels.put("vm${testViewModelCount++}", it) }

    @BeforeTest
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /**
     * Clears the test's ViewModels, then leaves a fresh test dispatcher as Main instead of resetting it: work a
     * cleared ViewModel already started (a store write that hops to `Dispatchers.Default` and back) can still
     * resume on Main a moment later, and with no Main at all it would crash whichever test runs next.
     */
    @AfterTest
    fun resetMainDispatcher() {
        testViewModels.clear()
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }
}
