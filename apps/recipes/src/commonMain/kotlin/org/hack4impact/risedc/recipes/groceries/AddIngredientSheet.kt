package org.hack4impact.risedc.recipes.groceries

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.hack4impact.risedc.core.data.model.keyOf
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_add_ingredients
import org.hack4impact.risedc.recipes.resources.groceries_add_n_ingredients
import org.hack4impact.risedc.recipes.resources.groceries_on_your_list
import org.hack4impact.risedc.recipes.ui.CatalogPickerSheet
import org.hack4impact.risedc.recipes.ui.PickerEntry
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Groceries screen 3 (Figma 241:1037): the shared [CatalogPickerSheet] over the grocery catalog. Items
 * already on the draft are ticked and can't be changed ("On your list").
 */
@Composable
fun AddIngredientSheet(viewModel: GroceryDraftViewModel, state: DraftState) {
    val onList = state.itemKeys
    val entries = remember(viewModel.catalog) { viewModel.catalog.map { PickerEntry(it.stickerId, it.name) } }
    val count = state.sheetSelection.size
    CatalogPickerSheet(
        entries = entries,
        query = state.query,
        currentQuery = { viewModel.state.value.query },
        onQueryChange = viewModel::setQuery,
        selection = state.sheetSelection,
        onToggle = viewModel::toggleInSheet,
        onDismiss = viewModel::closeSheet,
        addLabel = if (count == 0) {
            stringResource(Res.string.groceries_add_ingredients)
        } else {
            pluralStringResource(Res.plurals.groceries_add_n_ingredients, count, count)
        },
        onAdd = viewModel::addSelected,
        isAlreadyAdded = { keyOf(it.name) in onList },
        alreadyAddedLabel = stringResource(Res.string.groceries_on_your_list),
    )
}
