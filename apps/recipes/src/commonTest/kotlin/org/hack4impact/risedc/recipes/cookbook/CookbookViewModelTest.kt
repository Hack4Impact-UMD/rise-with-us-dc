package org.hack4impact.risedc.recipes.cookbook

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.recipes.CustomRecipeSource
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.recipe
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CookbookViewModelTest : MainDispatcherTest() {
    @Test
    fun listsTheCustomRecipesAndFollowsNewOnes() = runTest {
        val custom = MutableStateFlow(listOf(recipe("a")))
        val vm = CookbookViewModel(CustomRecipeSource { custom })

        assertEquals(listOf("a"), vm.state.first { !it.loading }.recipes.map(Recipe::id))

        custom.value = listOf(recipe("a"), recipe("b"))
        assertEquals(listOf("a", "b"), vm.state.first { it.recipes.size == 2 }.recipes.map(Recipe::id))
    }
}
