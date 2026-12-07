package org.hack4impact.risedc.recipes.cooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.CheckTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.components.ScreenHeader
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.ic_fork_knife
import org.hack4impact.risedc.recipes.resources.recipes_back_to_recipes
import org.hack4impact.risedc.recipes.resources.recipes_cooking_instructions
import org.hack4impact.risedc.recipes.resources.recipes_ingredients
import org.hack4impact.risedc.recipes.resources.recipes_item_checked
import org.hack4impact.risedc.recipes.resources.recipes_item_unchecked
import org.hack4impact.risedc.recipes.resources.recipes_missing
import org.hack4impact.risedc.recipes.resources.recipes_title
import org.hack4impact.risedc.recipes.resources.recipes_utensils
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Checklist (`GetReady`) screen matching the middle Figma reference:
 * orange header with overlapping dish illustration, recipe title & metadata,
 * independent ingredient & utensil check tiles, and a "Cooking Instructions" button that turns
 * orange when all items are checked (and is always enabled).
 */
@Composable
fun GetReadyScreen(
    state: GetReadyState,
    onBack: () -> Unit,
    onToggleIngredient: (Int) -> Unit,
    onToggleUtensil: (Int) -> Unit,
    onStartCooking: () -> Unit,
    navBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        GetReadyState.Loading -> Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader(title = stringResource(Res.string.recipes_title), onBack = onBack)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                navBar()
            }
        }
        GetReadyState.Missing -> Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader(title = stringResource(Res.string.recipes_title), onBack = onBack)
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(CookingMargin),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(Res.string.recipes_missing),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    RiseButton(
                        text = stringResource(Res.string.recipes_back_to_recipes),
                        onClick = onBack,
                        shape = CookingButtonShape,
                    )
                }
                navBar()
            }
        }
        is GetReadyState.Loaded -> {
            val recipe = state.recipe
            val gotIt = stringResource(Res.string.recipes_item_checked)
            val stillLooking = stringResource(Res.string.recipes_item_unchecked)

            RecipeHeaderScaffold(
                title = recipe.title,
                imageId = recipe.imageId,
                minutes = recipe.minutes,
                servings = recipe.servings,
                mealTypes = recipe.mealTypes,
                onBack = onBack,
                modifier = modifier,
                bottomBar = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = CookingMaxWidth)
                                .fillMaxWidth()
                                .padding(horizontal = CookingMargin, vertical = 12.dp),
                        ) {
                            RiseButton(
                                text = stringResource(Res.string.recipes_cooking_instructions),
                                onClick = onStartCooking,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = true,
                                shape = CookingButtonShape,
                                style = if (state.allChecked) {
                                    RiseButtonStyle.Primary
                                } else {
                                    RiseButtonStyle.Secondary
                                },
                                leadingIcon = painterResource(Res.drawable.ic_fork_knife),
                            )
                        }
                        navBar()
                    }
                },
            ) {
                if (recipe.ingredients.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.recipes_ingredients),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IngredientTileGrid(
                        items = recipe.ingredients.mapIndexed { index, ingredient -> index to ingredient },
                    ) { (index, ingredient), tileModifier ->
                        val checked = GetReadyViewModel.ingredientKey(index) in state.checkedKeys
                        CheckTile(
                            label = ingredient.name,
                            imageId = ingredient.imageId,
                            checked = checked,
                            onCheckedChange = { onToggleIngredient(index) },
                            stateDescription = if (checked) gotIt else stillLooking,
                            modifier = tileModifier,
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }

                if (recipe.utensils.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.recipes_utensils),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IngredientTileGrid(
                        items = recipe.utensils.mapIndexed { index, utensil -> index to utensil },
                    ) { (index, utensil), tileModifier ->
                        val checked = GetReadyViewModel.utensilKey(index) in state.checkedKeys
                        CheckTile(
                            label = utensil.name,
                            imageId = utensil.imageId,
                            checked = checked,
                            onCheckedChange = { onToggleUtensil(index) },
                            stateDescription = if (checked) gotIt else stillLooking,
                            modifier = tileModifier,
                        )
                    }
                }
            }
        }
    }
}
