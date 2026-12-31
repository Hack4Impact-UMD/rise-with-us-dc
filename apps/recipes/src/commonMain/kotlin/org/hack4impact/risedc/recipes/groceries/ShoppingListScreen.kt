package org.hack4impact.risedc.recipes.groceries

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.data.model.key
import org.hack4impact.risedc.core.ui.components.BandSheetScaffold
import org.hack4impact.risedc.core.ui.components.CheckTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_back_to_groceries
import org.hack4impact.risedc.recipes.resources.groceries_basket
import org.hack4impact.risedc.recipes.resources.groceries_finish
import org.hack4impact.risedc.recipes.resources.groceries_got_it
import org.hack4impact.risedc.recipes.resources.groceries_list_missing
import org.hack4impact.risedc.recipes.resources.groceries_quantity_name
import org.hack4impact.risedc.recipes.resources.groceries_shopping_list
import org.hack4impact.risedc.recipes.resources.groceries_still_looking
import org.hack4impact.risedc.recipes.resources.ic_cart
import org.hack4impact.risedc.recipes.ui.NavBarLayout
import org.hack4impact.risedc.recipes.ui.pageTileWidth
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Groceries screen 6 (Figma 241:1071): the orange band with the basket, "Shopping List", and a flat
 * grid of tick tiles labelled "2 Bread". Ticks are saved at once and tiles never move. Finish
 * returns to Groceries Home; it doesn't ask, even with items unticked. Until then Groceries Home has Keep Shopping.
 */
@Composable
fun ShoppingListScreen(
    state: ShoppingListState,
    onBack: () -> Unit,
    onToggle: (key: String) -> Unit,
    onFinish: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    NavBarLayout(navBar) {
        BandSheetScaffold(
            title = stringResource(Res.string.groceries_shopping_list),
            onBack = onBack,
            bandHeight = 220.dp,
            centerTitle = true,
            bandContent = {
                // Figma lets the basket overlap the sheet's edge; the scaffold draws the band under the
                // sheet, so the basket sits just above the sheet instead.
                Image(
                    painter = painterResource(Res.drawable.groceries_basket),
                    contentDescription = null,
                    modifier = Modifier.align(
                        Alignment.BottomCenter,
                    ).padding(bottom = 28.dp).size(width = 192.dp, height = 150.dp),
                )
            },
            contentMaxWidth = GroceriesMaxWidth,
            bottomBar = {
                if (state is ShoppingListState.Loaded) {
                    GroceriesButton(
                        text = stringResource(Res.string.groceries_finish),
                        icon = painterResource(Res.drawable.ic_cart),
                        onClick = onFinish,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .widthIn(max = GroceriesMaxWidth)
                            .padding(horizontal = GroceriesMargin, vertical = 16.dp),
                    )
                }
            },
        ) {
            HorizontalDivider(
                Modifier.padding(top = 8.dp, bottom = 20.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            when (state) {
                ShoppingListState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                ShoppingListState.Missing -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        stringResource(Res.string.groceries_list_missing),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    GroceriesButton(
                        text = stringResource(Res.string.groceries_back_to_groceries),
                        icon = painterResource(Res.drawable.ic_cart),
                        onClick = onFinish,
                    )
                }
                is ShoppingListState.Loaded -> {
                    val gotIt = stringResource(Res.string.groceries_got_it)
                    val stillLooking = stringResource(Res.string.groceries_still_looking)
                    IngredientTileGrid(
                        items = state.list.items,
                        modifier = Modifier.padding(bottom = 16.dp),
                        minTileWidth = pageTileWidth(),
                    ) { item, tileModifier ->
                        CheckTile(
                            label = stringResource(Res.string.groceries_quantity_name, item.quantity, item.name),
                            imageId = item.imageId,
                            checked = item.gotIt,
                            onCheckedChange = { onToggle(item.key) },
                            stateDescription = if (item.gotIt) gotIt else stillLooking,
                            modifier = tileModifier,
                        )
                    }
                }
            }
        }
    }
}
