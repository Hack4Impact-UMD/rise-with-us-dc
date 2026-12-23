package org.hack4impact.risedc.recipes.recipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.ui.components.IngredientTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.add_recipe_step
import org.hack4impact.risedc.recipes.resources.recipe_ingredients
import org.hack4impact.risedc.recipes.resources.recipe_instructions
import org.hack4impact.risedc.recipes.resources.recipe_utensils
import org.hack4impact.risedc.recipes.ui.pageTileWidth
import org.jetbrains.compose.resources.stringResource

/**
 * Preview, from a recipe's three dots in Edit Cookbook: the whole recipe on one page, to check what was written. It
 * shows what the checklist and the steps show, with nothing to tick; it doesn't read aloud and doesn't count as cooking
 * (no Keep cooking). Its look follows those pages (Figma's Preview, 405:1280, belongs to Add Recipe).
 */
@Composable
fun RecipePreviewScreen(state: RecipePageState, onBack: () -> Unit, navBar: @Composable () -> Unit) {
    if (state !is RecipePageState.Ready) return RecipePageStatus(state, onBack, navBar)
    val recipe = state.recipe
    RecipePage(recipe, onBack, navBar) {
        PreviewItems(stringResource(Res.string.recipe_ingredients), recipe.ingredients.map { it.name to it.imageId })
        PreviewItems(stringResource(Res.string.recipe_utensils), recipe.utensils.map { it.name to it.imageId })
        RecipeSectionTitle(stringResource(Res.string.recipe_instructions))
        recipe.steps.forEachIndexed { index, step -> PreviewStep(index + 1, step) }
    }
}

@Composable
private fun PreviewItems(title: String, items: List<Pair<String, String?>>) {
    if (items.isEmpty()) return
    RecipeSectionTitle(title)
    Spacer(Modifier.height(16.dp))
    IngredientTileGrid(items, minTileWidth = pageTileWidth()) { (name, imageId), tileModifier ->
        IngredientTile(label = name, imageId = imageId, modifier = tileModifier)
    }
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun PreviewStep(number: Int, step: RecipeStep) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(Res.string.add_recipe_step, number),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        if (step.safety.isNotEmpty()) SafetyBadges(step.safety.map { safetyLabel(it) })
        Text(
            step.instruction,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 28.sp),
            color = MaterialTheme.colorScheme.onSurface,
        )
        StepPicture(step, Modifier.align(Alignment.CenterHorizontally))
    }
}
