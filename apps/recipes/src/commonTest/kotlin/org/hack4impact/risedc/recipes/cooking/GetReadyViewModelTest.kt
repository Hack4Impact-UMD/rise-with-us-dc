package org.hack4impact.risedc.recipes.cooking

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GetReadyViewModelTest : MainDispatcherTest() {
    private val lookup = RecipeStore(MapSettings(), RiseJson).lookup()

    @Test
    fun checkingAllIngredientsAndUtensilsTurnsAllCheckedTrue() = runTest {
        val recipe = BundledRecipes.toastJelly
        val vm = GetReadyViewModel(recipe.id, lookup)
        val initial = assertIs<GetReadyState.Loaded>(vm.state.first { it !is GetReadyState.Loading })

        assertFalse(initial.allChecked)

        recipe.ingredients.indices.forEach { vm.toggleIngredient(it) }
        val partial = assertIs<GetReadyState.Loaded>(vm.state.value)
        assertFalse(partial.allChecked)

        recipe.utensils.indices.forEach { vm.toggleUtensil(it) }
        val allChecked = assertIs<GetReadyState.Loaded>(vm.state.value)
        assertTrue(allChecked.allChecked)

        // Unchecking one item independently restores allChecked to false.
        vm.toggleIngredient(0)
        val unchecked = assertIs<GetReadyState.Loaded>(vm.state.value)
        assertFalse(unchecked.allChecked)
        assertEquals(recipe.ingredients.size + recipe.utensils.size - 1, unchecked.checkedKeys.size)
    }

    @Test
    fun missingRecipeReportsMissingState() = runTest {
        val vm = GetReadyViewModel("does-not-exist", lookup)
        assertEquals(GetReadyState.Missing, vm.state.first { it !is GetReadyState.Loading })
    }
}
