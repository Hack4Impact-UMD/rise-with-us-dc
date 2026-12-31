package org.hack4impact.risedc.recipes.groceries

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.core.data.model.key
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_delete_item
import org.hack4impact.risedc.recipes.resources.groceries_fewer
import org.hack4impact.risedc.recipes.resources.groceries_item_count
import org.hack4impact.risedc.recipes.resources.groceries_list_empty
import org.hack4impact.risedc.recipes.resources.groceries_make_list
import org.hack4impact.risedc.recipes.resources.groceries_more
import org.hack4impact.risedc.recipes.resources.groceries_number_of_ingredients
import org.hack4impact.risedc.recipes.resources.ic_add
import org.hack4impact.risedc.recipes.resources.ic_delete
import org.hack4impact.risedc.recipes.resources.ic_list
import org.hack4impact.risedc.recipes.resources.ic_numbers
import org.hack4impact.risedc.recipes.resources.ic_remove
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Groceries screen 4 (Figma 270:1007), with the delete confirmation (5). */
@Composable
fun QuantitiesScreen(
    viewModel: GroceryDraftViewModel,
    state: DraftState,
    onBack: () -> Unit,
    onMakeList: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    GroceriesScaffold(
        sectionIcon = painterResource(Res.drawable.ic_numbers),
        sectionTitle = stringResource(Res.string.groceries_number_of_ingredients),
        onBack = onBack,
        primaryButton = {
            GroceriesButton(
                text = stringResource(Res.string.groceries_make_list),
                icon = painterResource(Res.drawable.ic_list),
                onClick = onMakeList,
                enabled = state.items.isNotEmpty() && !state.saving && state.savedListId == null,
            )
        },
        navBar = navBar,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(GroceriesContentPadding)) {
            if (!state.loading && state.items.isEmpty()) {
                Text(
                    stringResource(Res.string.groceries_list_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            // One column, or two where both fit (a tablet on its side).
            IngredientTileGrid(state.items, spacing = 20.dp, minTileWidth = QuantityCardMinWidth) {
                    item,
                    cardModifier,
                ->
                QuantityRow(
                    item = item,
                    modifier = cardModifier,
                    onDecrease = { viewModel.decrease(item.key) },
                    onIncrease = { viewModel.increase(item.key) },
                    onDelete = { viewModel.requestDelete(item.key) },
                )
            }
        }
    }

    DeleteItemConfirm(
        item = state.pendingDelete,
        onConfirm = viewModel::confirmDelete,
        onDismiss = viewModel::cancelDelete,
    )
}

/**
 * Figma "Horizontal Card": a 120dp picture, the name, then − / count / + and a trash button.
 * The buttons are drawn at Figma's 28dp but each has a 48dp touch target; when they don't fit beside
 * the stepper (narrow card, big font) the trash button wraps to the next line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuantityRow(
    item: GroceryItem,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = 120.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surfaceContainerLow),
    ) {
        Box(
            Modifier.size(120.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            StickerImage(item.imageId, contentDescription = null, modifier = Modifier.padding(12.dp).size(96.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 8.dp)) {
            Text(
                text = item.name,
                modifier = Modifier.padding(start = 2.dp),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
            FlowRow(verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StepButton(
                        icon = painterResource(Res.drawable.ic_remove),
                        label = stringResource(Res.string.groceries_fewer, item.name),
                        enabled = item.quantity > 1,
                        onClick = onDecrease,
                    )
                    val countLabel = stringResource(Res.string.groceries_item_count, item.name, item.quantity)
                    Text(
                        text = item.quantity.toString(),
                        modifier = Modifier
                            .widthIn(min = 32.dp)
                            .border(1.dp, colors.outlineVariant, RoundedCornerShape(2.dp))
                            .background(colors.surface, RoundedCornerShape(2.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .semantics {
                                contentDescription = countLabel
                                liveRegion = LiveRegionMode.Polite
                            },
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    StepButton(
                        icon = painterResource(Res.drawable.ic_add),
                        label = stringResource(Res.string.groceries_more, item.name),
                        enabled = item.quantity < GroceryItem.MAX_QUANTITY,
                        onClick = onIncrease,
                    )
                }
                StepButton(
                    icon = painterResource(Res.drawable.ic_delete),
                    label = stringResource(Res.string.groceries_delete_item, item.name),
                    enabled = true,
                    onClick = onDelete,
                    background = colors.primary,
                    tint = colors.onPrimary,
                    shape = CircleShape,
                )
            }
        }
    }
}

/** A 28dp visual button in a 48dp touch target. Disabled buttons stay visible, dimmed. */
@Composable
private fun StepButton(
    icon: Painter,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    background: Color = MaterialTheme.colorScheme.outlineVariant,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    shape: Shape = RoundedCornerShape(2.dp),
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) {
        Box(
            Modifier.size(28.dp).alpha(if (enabled) 1f else DISABLED_ALPHA).background(background, shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
        }
    }
}

/** The picture, the stepper and the trash button side by side. */
private val QuantityCardMinWidth = 360.dp

private const val DISABLED_ALPHA = 0.38f
