package org.hack4impact.risedc.recipes.recipe

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.Utensil
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import org.hack4impact.risedc.recipes.recipe.ChecklistItem.Kind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecipeViewModelTest : MainDispatcherTest() {
    private val toast = Recipe(
        id = "toast",
        title = "Toast",
        minutes = 5,
        servings = 1,
        ingredients = listOf(Ingredient("Bread", ""), Ingredient("Bread", "")),
        utensils = listOf(Utensil("Plate")),
        source = RecipeSource.COOKBOOK,
    )
    private val lookup = RecipeLookup { ids -> listOf(toast).filter { it.id in ids } }

    private suspend fun ready(vm: RecipeViewModel) = vm.state.first {
        it is RecipePageState.Ready
    } as RecipePageState.Ready

    @Test
    fun itemsWithTheSameNameAreTickedSeparately() = runTest {
        val vm = RecipeViewModel("toast", lookup)
        ready(vm)
        vm.toggle(ChecklistItem(Kind.Ingredient, 0))
        vm.toggle(ChecklistItem(Kind.Utensil, 0))
        assertFalse(ready(vm).allTicked)

        vm.toggle(ChecklistItem(Kind.Ingredient, 1))
        assertTrue(ready(vm).allTicked)

        vm.toggle(ChecklistItem(Kind.Utensil, 0)) // unticks
        assertFalse(ready(vm).allTicked)
    }

    @Test
    fun cookingInstructionsIsNeverADeadEnd() = runTest {
        val vm = RecipeViewModel("toast", lookup)
        ready(vm)
        assertFalse(vm.startCooking()) // first early tap: the reminder
        assertTrue(ready(vm).earlyTap)
        assertTrue(vm.startCooking()) // second tap goes on

        val ticked = RecipeViewModel("toast", lookup)
        ready(ticked).items.forEach(ticked::toggle)
        assertTrue(ticked.startCooking()) // everything ticked: straight on
    }

    @Test
    fun tickingClearsTheReminder() = runTest {
        val vm = RecipeViewModel("toast", lookup)
        ready(vm)
        vm.startCooking()
        vm.toggle(ChecklistItem(Kind.Ingredient, 0))
        assertFalse(ready(vm).earlyTap)
    }

    @Test
    fun aMissingRecipeSaysSo() = runTest {
        val vm = RecipeViewModel("gone", lookup)
        assertEquals(RecipePageState.Missing, vm.state.first { it != RecipePageState.Loading })
    }
}
