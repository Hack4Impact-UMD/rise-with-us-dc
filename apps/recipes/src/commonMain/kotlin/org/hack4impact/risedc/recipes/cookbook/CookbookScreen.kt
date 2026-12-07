package org.hack4impact.risedc.recipes.cookbook

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hack4impact.risedc.core.ui.components.IngredientTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.theme.AfacadFontFamily
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.cookbook_add_new
import org.hack4impact.risedc.recipes.resources.cookbook_current_recipes
import org.hack4impact.risedc.recipes.resources.cookbook_empty
import org.hack4impact.risedc.recipes.resources.cookbook_title
import org.hack4impact.risedc.recipes.resources.ic_edit_box
import org.hack4impact.risedc.recipes.ui.PageScaffold
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes
import org.hack4impact.risedc.core.ui.resources.ic_plus_circle as corePlusCircle

/**
 * Edit Cookbook (Figma 496:1870): the 28sp title with the pencil-in-a-box icon, the grey 60dp "Add New
 * Recipe" button (Afacad SemiBold 20, white), "Current Recipes" (no icon), then the custom recipes as
 * Ingredient Box tiles. Tapping a tile opens the recipe in the existing recipe flow. The design's ⋮
 * edit / delete badge isn't built yet (the ticket asks only for adding).
 */
@Composable
fun CookbookScreen(
    state: CookbookState,
    onBack: () -> Unit,
    onAddNew: () -> Unit,
    onOpen: (recipeId: String) -> Unit,
    navBar: @Composable () -> Unit,
) {
    PageScaffold(
        title = stringResource(Res.string.cookbook_title),
        titleIcon = painterResource(Res.drawable.ic_edit_box),
        titleStyle = MaterialTheme.typography.headlineMedium,
        sectionIcon = null,
        sectionTitle = stringResource(Res.string.cookbook_current_recipes),
        onBack = onBack,
        top = {
            RiseButton(
                text = stringResource(Res.string.cookbook_add_new),
                onClick = onAddNew,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                style = RiseButtonStyle.Secondary,
                leadingIcon = painterResource(CoreRes.drawable.corePlusCircle),
                minHeight = 60.dp,
                textStyle = TextStyle(
                    fontFamily = AfacadFontFamily(),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                ),
                iconSize = 20.dp,
            )
        },
        primaryButton = null,
        navBar = navBar,
        spacing = AddRecipeHeadingSpacing,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(AddRecipeContentPadding)) {
            if (!state.loading && state.recipes.isEmpty()) {
                Text(
                    stringResource(Res.string.cookbook_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IngredientTileGrid(state.recipes) { recipe, tileModifier ->
                IngredientTile(
                    label = recipe.title,
                    imageId = recipe.imageId,
                    modifier = tileModifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onOpen(recipe.id) },
                )
            }
        }
    }
}
