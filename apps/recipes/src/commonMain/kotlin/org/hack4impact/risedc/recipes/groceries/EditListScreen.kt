package org.hack4impact.risedc.recipes.groceries

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.data.model.key
import org.hack4impact.risedc.core.ui.components.AddTile
import org.hack4impact.risedc.core.ui.components.IngredientTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_add_an_item
import org.hack4impact.risedc.recipes.resources.groceries_add_numbers
import org.hack4impact.risedc.recipes.resources.groceries_delete_item
import org.hack4impact.risedc.recipes.resources.groceries_edit_shopping_list
import org.hack4impact.risedc.recipes.resources.groceries_loading
import org.hack4impact.risedc.recipes.resources.ic_delete
import org.hack4impact.risedc.recipes.resources.ic_edit
import org.hack4impact.risedc.recipes.resources.ic_numbers
import org.hack4impact.risedc.recipes.ui.pageTileWidth
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Groceries screen 2 (Figma 241:1007), with the Add Ingredient sheet (3) and the delete confirmation (5). */
@Composable
fun EditListScreen(
    viewModel: GroceryDraftViewModel,
    state: DraftState,
    onBack: () -> Unit,
    onAddNumbers: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    GroceriesScaffold(
        sectionIcon = painterResource(Res.drawable.ic_edit),
        sectionTitle = stringResource(Res.string.groceries_edit_shopping_list),
        onBack = onBack,
        primaryButton = {
            GroceriesButton(
                text = stringResource(Res.string.groceries_add_numbers),
                icon = painterResource(Res.drawable.ic_numbers),
                onClick = {
                    viewModel.onAddNumbers()
                    onAddNumbers()
                },
                enabled = state.items.isNotEmpty(),
            )
        },
        navBar = navBar,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(GroceriesContentPadding)) {
            if (state.loading) {
                val loading = stringResource(Res.string.groceries_loading)
                CircularProgressIndicator(
                    Modifier.align(Alignment.CenterHorizontally).padding(16.dp).semantics {
                        contentDescription = loading
                    },
                )
            } else {
                IngredientTileGrid(
                    items = state.items,
                    minTileWidth = pageTileWidth(),
                    trailing = { tileModifier ->
                        AddTile(
                            contentDescription = stringResource(Res.string.groceries_add_an_item),
                            onClick = viewModel::openSheet,
                            modifier = tileModifier,
                        )
                    },
                ) { item, tileModifier ->
                    IngredientTile(
                        label = item.name,
                        imageId = item.imageId,
                        modifier = tileModifier,
                        topEnd = {
                            DeleteBadge(stringResource(Res.string.groceries_delete_item, item.name)) {
                                viewModel.requestDelete(item.key)
                            }
                        },
                    )
                }
            }
        }
    }

    if (state.sheetOpen) AddIngredientSheet(viewModel, state)
    DeleteItemConfirm(
        item = state.pendingDelete,
        onConfirm = viewModel::confirmDelete,
        onDismiss = viewModel::cancelDelete,
    )
}

/** Figma's ~20dp orange trash badge, inside a 48dp touch target. */
@Composable
private fun DeleteBadge(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        Box(
            Modifier.size(22.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(Res.drawable.ic_delete),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}
