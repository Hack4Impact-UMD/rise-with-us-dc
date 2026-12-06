package org.hack4impact.risedc.recipes.groceries

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.CheckTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_edit_list
import org.hack4impact.risedc.recipes.resources.groceries_meal_chosen
import org.hack4impact.risedc.recipes.resources.groceries_meal_not_chosen
import org.hack4impact.risedc.recipes.resources.groceries_meals_to_make
import org.hack4impact.risedc.recipes.resources.groceries_no_meals
import org.hack4impact.risedc.recipes.resources.groceries_use_last_made
import org.hack4impact.risedc.recipes.resources.ic_chef_hat
import org.hack4impact.risedc.recipes.resources.ic_edit
import org.hack4impact.risedc.recipes.resources.ic_list
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Groceries screen 1 (Figma 241:982). */
@Composable
fun GroceriesHomeScreen(
    state: GroceriesHomeState,
    onBack: () -> Unit,
    onUseLastMade: (listId: String) -> Unit,
    onToggleMeal: (recipeId: String) -> Unit,
    onEditList: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    GroceriesScaffold(
        sectionIcon = painterResource(Res.drawable.ic_chef_hat),
        sectionTitle = stringResource(Res.string.groceries_meals_to_make),
        onBack = onBack,
        top = {
            // Shown only when a list has been made before. Figma: 60dp, grey, white label.
            state.lastMadeListId?.let { listId ->
                RiseButton(
                    text = stringResource(Res.string.groceries_use_last_made),
                    onClick = { onUseLastMade(listId) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    style = RiseButtonStyle.Secondary,
                    leadingIcon = painterResource(Res.drawable.ic_list),
                    minHeight = 60.dp,
                )
            }
        },
        primaryButton = {
            // Always enabled: with no meals ticked it starts an empty list to fill by hand.
            GroceriesButton(
                text = stringResource(Res.string.groceries_edit_list),
                icon = painterResource(Res.drawable.ic_edit),
                onClick = onEditList,
            )
        },
        navBar = navBar,
    ) {
        Box(Modifier.verticalScroll(rememberScrollState()).padding(GroceriesContentPadding)) {
            if (!state.loading && state.meals.isEmpty()) {
                Text(
                    stringResource(Res.string.groceries_no_meals),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            val chosen = stringResource(Res.string.groceries_meal_chosen)
            val notChosen = stringResource(Res.string.groceries_meal_not_chosen)
            IngredientTileGrid(state.meals) { meal, tileModifier ->
                val checked = meal.id in state.checked
                CheckTile(
                    label = meal.title,
                    imageId = meal.imageId,
                    checked = checked,
                    onCheckedChange = { onToggleMeal(meal.id) },
                    stateDescription = if (checked) chosen else notChosen,
                    modifier = tileModifier,
                )
            }
        }
    }
}
