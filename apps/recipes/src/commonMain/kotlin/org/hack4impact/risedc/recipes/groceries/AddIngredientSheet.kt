package org.hack4impact.risedc.recipes.groceries

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.data.model.keyOf
import org.hack4impact.risedc.core.ui.components.CheckRow
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.core.ui.resources.ic_search
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_add_ingredients
import org.hack4impact.risedc.recipes.resources.groceries_add_n_ingredients
import org.hack4impact.risedc.recipes.resources.groceries_clear_search
import org.hack4impact.risedc.recipes.resources.groceries_nothing_found
import org.hack4impact.risedc.recipes.resources.groceries_on_your_list
import org.hack4impact.risedc.recipes.resources.groceries_search
import org.hack4impact.risedc.recipes.resources.ic_add
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

/** Most a sheet grows on a tablet. */
private val SheetMaxWidth = 600.dp

/**
 * Groceries screen 3 (Figma 241:1037): a search field over a flat list of catalog items (checkbox,
 * picture, name). Items already on the draft are ticked and can't be changed ("On your list").
 * Dismissing keeps the ticks; there is no "are you sure" pop-up (design rule 3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddIngredientSheet(viewModel: GroceryDraftViewModel, state: DraftState) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val onList = state.itemKeys
    val query = state.query.trim()
    val rows = remember(viewModel.catalog, query) {
        viewModel.catalog.filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }
    }
    ModalBottomSheet(
        onDismissRequest = viewModel::closeSheet,
        sheetState = sheetState,
        sheetMaxWidth = SheetMaxWidth,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(SHEET_HEIGHT_FRACTION).imePadding().padding(horizontal = 24.dp)) {
            TextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(Res.string.groceries_search)) },
                leadingIcon = { Icon(painterResource(CoreRes.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
            if (rows.isEmpty()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        stringResource(Res.string.groceries_nothing_found),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    RiseButton(
                        text = stringResource(Res.string.groceries_clear_search),
                        onClick = { viewModel.setQuery("") },
                        shape = GroceriesButtonShape,
                    )
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                ) {
                    items(rows, key = { it.stickerId }) { entry ->
                        val already = keyOf(entry.name) in onList
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 16.dp),
                        ) {
                            CheckRow(
                                label = entry.name,
                                checked = already || entry.stickerId in state.sheetSelection,
                                onCheckedChange = { viewModel.toggleInSheet(entry.stickerId) },
                                minHeight = 80.dp,
                                enabled = !already,
                                supportingText = if (already) {
                                    stringResource(
                                        Res.string.groceries_on_your_list,
                                    )
                                } else {
                                    null
                                },
                                leading = {
                                    StickerImage(
                                        imageId = entry.stickerId,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(width = 64.dp, height = 60.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .padding(4.dp),
                                        placeholderSize = 24.dp,
                                    )
                                },
                            )
                        }
                    }
                }
            }
            val count = state.sheetSelection.size
            GroceriesButton(
                text = if (count == 0) {
                    stringResource(Res.string.groceries_add_ingredients)
                } else {
                    pluralStringResource(Res.plurals.groceries_add_n_ingredients, count, count)
                },
                icon = painterResource(Res.drawable.ic_add),
                onClick = viewModel::addSelected,
                enabled = count > 0,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}

private const val SHEET_HEIGHT_FRACTION = 0.85f
