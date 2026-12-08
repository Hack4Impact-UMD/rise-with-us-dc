package org.hack4impact.risedc.recipes.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.recipes.MealSource
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.recipe
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibraryViewModelTest : MainDispatcherTest() {
    @Test
    fun startsLoading() {
        val vm = LibraryViewModel { flow { } }
        assertTrue(vm.state.value.loading)
    }

    @Test
    fun recipesKeepTheSourceOrder() = runTest {
        val meals = GroceriesTestData.FakeMeals(listOf(recipe("c"), recipe("a"), recipe("b")))
        val state = LibraryViewModel(meals).state.first { !it.loading }
        assertEquals(listOf("c", "a", "b"), state.recipes.map { it.id })
        assertFalse(state.failed)
    }

    @Test
    fun followsNewlySavedRecipes() = runTest {
        val meals = GroceriesTestData.FakeMeals(listOf(recipe("a")))
        val vm = LibraryViewModel(meals)
        vm.state.first { !it.loading }
        meals.meals.value = listOf(recipe("a"), recipe("b"))
        assertEquals(listOf("a", "b"), vm.state.first { it.recipes.size == 2 }.recipes.map { it.id })
    }

    @Test
    fun noRecipesIsEmptyNotLoading() = runTest {
        val state = LibraryViewModel(GroceriesTestData.FakeMeals(emptyList())).state.first { !it.loading }
        assertTrue(state.recipes.isEmpty())
        assertFalse(state.failed)
    }

    @Test
    fun aFailedLoadIsReported() = runTest {
        val failing = MealSource { flow { error("storage broke") } }
        val state = LibraryViewModel(failing).state.first { !it.loading }
        assertTrue(state.failed)
        assertTrue(state.recipes.isEmpty())
    }
}
