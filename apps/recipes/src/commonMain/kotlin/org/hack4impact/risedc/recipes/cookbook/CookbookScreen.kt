package org.hack4impact.risedc.recipes.cookbook

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.ui.components.IngredientTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.theme.AfacadFontFamily
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.cookbook_add_new
import org.hack4impact.risedc.recipes.resources.cookbook_cancel
import org.hack4impact.risedc.recipes.resources.cookbook_current_recipes
import org.hack4impact.risedc.recipes.resources.cookbook_delete
import org.hack4impact.risedc.recipes.resources.cookbook_delete_confirm
import org.hack4impact.risedc.recipes.resources.cookbook_delete_title
import org.hack4impact.risedc.recipes.resources.cookbook_edit
import org.hack4impact.risedc.recipes.resources.cookbook_empty
import org.hack4impact.risedc.recipes.resources.cookbook_options
import org.hack4impact.risedc.recipes.resources.cookbook_preview
import org.hack4impact.risedc.recipes.resources.cookbook_title
import org.hack4impact.risedc.recipes.resources.ic_delete
import org.hack4impact.risedc.recipes.resources.ic_edit
import org.hack4impact.risedc.recipes.resources.ic_edit_box
import org.hack4impact.risedc.recipes.resources.ic_list_box
import org.hack4impact.risedc.recipes.resources.ic_more_vert
import org.hack4impact.risedc.recipes.ui.DeleteConfirm
import org.hack4impact.risedc.recipes.ui.PageScaffold
import org.hack4impact.risedc.recipes.ui.WidePageMaxWidth
import org.hack4impact.risedc.recipes.ui.pageTileWidth
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes
import org.hack4impact.risedc.core.ui.resources.ic_plus_circle as corePlusCircle

/**
 * Edit Cookbook (Figma 496:1870): the 28sp title with the pencil-in-a-box icon, the grey 60dp "Add New
 * Recipe" button (Afacad SemiBold 20, white), "Current Recipes" (no icon), then the custom recipes as
 * Ingredient Box tiles: every saved recipe, handwritten or saved from Snap & Cook. Tapping a tile opens the recipe in
 * the existing recipe flow. Each tile's three dots (designer note 497:2178; Figma has no frame of the menu, gap G10)
 * open a menu with Edit, Preview, and Delete, which asks first.
 */
@Composable
fun CookbookScreen(
    state: CookbookState,
    onBack: () -> Unit,
    onAddNew: () -> Unit,
    onOpen: (recipeId: String) -> Unit,
    onEdit: (recipeId: String) -> Unit,
    onPreview: (recipeId: String) -> Unit,
    onRequestDelete: (Recipe) -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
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
        maxWidth = WidePageMaxWidth,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(AddRecipeContentPadding)) {
            if (!state.loading && state.recipes.isEmpty()) {
                Text(
                    stringResource(Res.string.cookbook_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IngredientTileGrid(state.recipes, minTileWidth = pageTileWidth()) { recipe, tileModifier ->
                // The tile and its three dots are siblings, not one button inside another, so a screen reader
                // reaches both.
                Box(tileModifier) {
                    IngredientTile(
                        label = recipe.title,
                        imageId = recipe.imageId,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { onOpen(recipe.id) },
                    )
                    Box(Modifier.align(Alignment.TopEnd)) {
                        RecipeOptions(
                            title = recipe.title,
                            onEdit = { onEdit(recipe.id) },
                            onPreview = { onPreview(recipe.id) },
                            onDelete = { onRequestDelete(recipe) },
                        )
                    }
                }
            }
        }
    }

    state.pendingDelete?.let { recipe ->
        DeleteConfirm(
            title = stringResource(Res.string.cookbook_delete_title),
            message = stringResource(Res.string.cookbook_delete_confirm, recipe.title),
            imageId = recipe.imageId,
            confirmLabel = stringResource(Res.string.cookbook_delete),
            cancelLabel = stringResource(Res.string.cookbook_cancel),
            onConfirm = onConfirmDelete,
            onDismiss = onCancelDelete,
        )
    }
}

/** A tile's three dots: a 48dp button read as "Options for <title>", opening a menu with Edit, Preview and Delete. */
@Composable
private fun RecipeOptions(title: String, onEdit: () -> Unit, onPreview: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.cookbook_options, title)
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.size(48.dp).semantics { contentDescription = label },
        ) {
            Box(
                Modifier.size(28.dp).background(MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(Res.drawable.ic_more_vert),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun Option(label: StringResource, icon: DrawableResource, onClick: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(label), style = MaterialTheme.typography.bodyLarge) },
                onClick = {
                    open = false
                    onClick()
                },
                leadingIcon = {
                    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            Option(Res.string.cookbook_edit, Res.drawable.ic_edit, onEdit)
            Option(Res.string.cookbook_preview, Res.drawable.ic_list_box, onPreview)
            Option(Res.string.cookbook_delete, Res.drawable.ic_delete, onDelete)
        }
    }
}
