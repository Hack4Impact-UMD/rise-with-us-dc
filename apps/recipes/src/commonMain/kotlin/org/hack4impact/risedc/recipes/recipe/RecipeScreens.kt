package org.hack4impact.risedc.recipes.recipe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hack4impact.risedc.core.ui.components.CheckTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.core.ui.theme.SecondaryButtonColor
import org.hack4impact.risedc.recipes.recipe.ChecklistItem.Kind
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.back
import org.hack4impact.risedc.recipes.resources.ic_arrow_left
import org.hack4impact.risedc.recipes.resources.ic_arrow_right
import org.hack4impact.risedc.recipes.resources.ic_utensils
import org.hack4impact.risedc.recipes.resources.recipe_cooking_instructions
import org.hack4impact.risedc.recipes.resources.recipe_finish
import org.hack4impact.risedc.recipes.resources.recipe_have_it
import org.hack4impact.risedc.recipes.resources.recipe_ingredients
import org.hack4impact.risedc.recipes.resources.recipe_instructions
import org.hack4impact.risedc.recipes.resources.recipe_next
import org.hack4impact.risedc.recipes.resources.recipe_not_yet
import org.hack4impact.risedc.recipes.resources.recipe_step_of
import org.hack4impact.risedc.recipes.resources.recipe_tick_first
import org.hack4impact.risedc.recipes.resources.recipe_utensils
import org.hack4impact.risedc.recipes.ui.FlowButton
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes
import org.hack4impact.risedc.core.ui.resources.ic_check as coreCheck

/**
 * The recipe's checklist (Figma Checklist 15:434, route GetReady): picture tiles for the ingredients,
 * then the kitchenware, each ticked off with one tap. Cooking Instructions is grey until everything is
 * ticked, then orange. It is never a dead end: tapped early it says to tick everything first, and a
 * second tap goes on anyway (someone missing an item can carry on with staff).
 */
@Composable
fun RecipeChecklistScreen(
    state: RecipePageState,
    onToggle: (ChecklistItem) -> Unit,
    onStartCooking: () -> Unit,
    onBack: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    if (state !is RecipePageState.Ready) return RecipePageStatus(state, onBack, navBar)
    val recipe = state.recipe
    RecipePage(recipe, onBack, navBar) {
        val haveIt = stringResource(Res.string.recipe_have_it)
        val notYet = stringResource(Res.string.recipe_not_yet)

        @Composable
        fun Section(title: String, kind: Kind, names: List<Pair<String, String?>>) {
            if (names.isEmpty()) return
            RecipeSectionTitle(title)
            Spacer(Modifier.height(16.dp))
            IngredientTileGrid(items = names.indices.toList()) { index, modifier ->
                val item = ChecklistItem(kind, index)
                val ticked = item in state.ticked
                CheckTile(
                    label = names[index].first,
                    imageId = names[index].second,
                    checked = ticked,
                    onCheckedChange = { onToggle(item) },
                    stateDescription = if (ticked) haveIt else notYet,
                    modifier = modifier,
                )
            }
            Spacer(Modifier.height(20.dp))
        }
        Section(
            stringResource(Res.string.recipe_ingredients),
            Kind.Ingredient,
            recipe.ingredients.map { it.name to it.imageId },
        )
        Section(stringResource(Res.string.recipe_utensils), Kind.Utensil, recipe.utensils.map { it.name to it.imageId })
        FlowButton(
            text = stringResource(Res.string.recipe_cooking_instructions),
            onClick = onStartCooking,
            style = if (state.allTicked) RiseButtonStyle.Primary else RiseButtonStyle.Secondary,
            leadingIcon = painterResource(Res.drawable.ic_utensils),
            iconSize = 16.dp, // the 9x16 fork and knife, kept in proportion
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.earlyTap && !state.allTicked) {
            Text(
                stringResource(Res.string.recipe_tick_first),
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * One step (Figma Recipe 138:397, route Cook): "Instructions", the step dots, the instruction, the
 * step's picture, then Back and Next, in the same place on every step. Back on the first step returns
 * to the checklist; on the last step Next reads Finish, which closes the recipe.
 */
@Composable
fun RecipeStepScreen(
    state: RecipePageState,
    step: Int,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    val recipe = (state as? RecipePageState.Ready)?.recipe
    val current = recipe?.steps?.getOrNull(step)
    if (recipe == null || current == null) {
        return RecipePageStatus(if (recipe == null) state else RecipePageState.Missing, onBack, navBar)
    }
    val last = step == recipe.steps.lastIndex
    RecipePage(recipe, onBack, navBar) {
        RecipeSectionTitle(stringResource(Res.string.recipe_instructions))
        Spacer(Modifier.height(8.dp))
        StepDots(count = recipe.steps.size, current = step)
        Spacer(Modifier.height(8.dp))
        Text(
            current.instruction,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 28.sp),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (current.imageId != null) {
            Spacer(Modifier.height(24.dp))
            StickerImage(
                imageId = current.imageId,
                contentDescription = null, // the instruction says it
                modifier = Modifier.align(Alignment.CenterHorizontally).size(StepPictureWidth, StepPictureHeight),
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            FlowButton(
                text = stringResource(Res.string.back),
                onClick = onBack,
                style = RiseButtonStyle.Secondary,
                leadingIcon = painterResource(Res.drawable.ic_arrow_left),
                modifier = Modifier.weight(1f),
            )
            FlowButton(
                text = stringResource(if (last) Res.string.recipe_finish else Res.string.recipe_next),
                onClick = if (last) onFinish else onNext,
                trailingIcon = painterResource(if (last) CoreRes.drawable.coreCheck else Res.drawable.ic_arrow_right),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Figma "image 14" on the step page. */
private val StepPictureWidth = 190.dp
private val StepPictureHeight = 149.dp

/** Above this many steps the dots also say "Step 3 of 9". */
private const val MAX_DOTS_WITHOUT_TEXT = 6

/**
 * Figma "Stepper" (105:629): a 24dp numbered disc per step, the current one primary and the rest grey,
 * in 40dp cells. Not buttons: read as one "Step 1 of 3".
 */
@Composable
private fun StepDots(count: Int, current: Int) {
    val label = stringResource(Res.string.recipe_step_of, current + 1, count)
    FlowRow(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label }) {
        repeat(count) { index ->
            Box(Modifier.size(40.dp), Alignment.Center) {
                val color = if (index == current) MaterialTheme.colorScheme.primary else SecondaryButtonColor
                Box(Modifier.size(24.dp).background(color, CircleShape), Alignment.Center) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, letterSpacing = 0.6.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
        if (count > MAX_DOTS_WITHOUT_TEXT) {
            Text(
                label,
                modifier = Modifier.align(Alignment.CenterVertically).padding(start = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
