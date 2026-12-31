package org.hack4impact.risedc.recipes.recipe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.ui.components.CheckTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.components.StepTemplateImage
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.core.ui.components.canDrawStepTemplate
import org.hack4impact.risedc.core.ui.theme.SecondaryButtonColor
import org.hack4impact.risedc.recipes.recipe.ChecklistItem.Kind
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.back
import org.hack4impact.risedc.recipes.resources.ic_arrow_left
import org.hack4impact.risedc.recipes.resources.ic_arrow_right
import org.hack4impact.risedc.recipes.resources.ic_utensils
import org.hack4impact.risedc.recipes.resources.ic_warning
import org.hack4impact.risedc.recipes.resources.recipe_cook_with_staff
import org.hack4impact.risedc.recipes.resources.recipe_cooking_instructions
import org.hack4impact.risedc.recipes.resources.recipe_finish
import org.hack4impact.risedc.recipes.resources.recipe_have_it
import org.hack4impact.risedc.recipes.resources.recipe_ingredients
import org.hack4impact.risedc.recipes.resources.recipe_instructions
import org.hack4impact.risedc.recipes.resources.recipe_keep_cooking
import org.hack4impact.risedc.recipes.resources.recipe_next
import org.hack4impact.risedc.recipes.resources.recipe_not_yet
import org.hack4impact.risedc.recipes.resources.recipe_safety_hot
import org.hack4impact.risedc.recipes.resources.recipe_safety_sharp
import org.hack4impact.risedc.recipes.resources.recipe_step_of
import org.hack4impact.risedc.recipes.resources.recipe_tick_first
import org.hack4impact.risedc.recipes.resources.recipe_utensils
import org.hack4impact.risedc.recipes.ui.FlowButton
import org.hack4impact.risedc.recipes.ui.pageTileWidth
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes
import org.hack4impact.risedc.core.ui.resources.ic_check as coreCheck

/**
 * The recipe's checklist (Figma Checklist 15:434, route GetReady): picture tiles for the ingredients,
 * then the kitchenware, each ticked off with one tap. Cooking Instructions is grey until everything is
 * ticked, then orange. It is never a dead end: tapped early it says to tick everything first, and a
 * second tap goes on anyway (someone missing an item can carry on with staff). A recipe left part way
 * through offers Keep cooking above the tiles, so Cooking Instructions stays where it always is. An unfinished
 * Snap & Cook recipe shows the cook-with-staff banner first.
 */
@Composable
fun RecipeChecklistScreen(
    state: RecipePageState,
    onToggle: (ChecklistItem) -> Unit,
    onStartCooking: () -> Unit,
    onKeepCooking: (step: Int) -> Unit,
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
            IngredientTileGrid(items = names.indices.toList(), minTileWidth = pageTileWidth()) { index, modifier ->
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
        if (state.showCookWithStaff) {
            CookWithStaffBanner()
            Spacer(Modifier.height(20.dp))
        }
        state.keepCookingStep?.let { step ->
            FlowButton(
                text = stringResource(Res.string.recipe_keep_cooking, step + 1),
                onClick = { onKeepCooking(step) },
                trailingIcon = painterResource(Res.drawable.ic_arrow_right),
                modifier = Modifier.fillMaxWidth(),
            )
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
 * to the checklist; on the last step Next reads Finish, which closes the recipe. Safety badges go above
 * the instruction. [onShown] runs each time the step is on screen (with its warnings, to read first) and
 * [onHidden] when it leaves or the app is paused. Back and Next are pinned above the nav bar, and each step
 * opens scrolled to its instructions, so Next doesn't send the reader back to the recipe's header.
 */
@Composable
fun RecipeStepScreen(
    state: RecipePageState,
    step: Int,
    onShown: (warnings: List<String>) -> Unit,
    onHidden: () -> Unit,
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
    val warnings = current.safety.map { safetyLabel(it) }
    LifecycleResumeEffect(step) {
        onShown(warnings)
        onPauseOrDispose { onHidden() }
    }
    // Back and Next are pinned above the nav bar, so they're in the same spot on every step (design rule 1).
    val buttons: @Composable () -> Unit = {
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
    // Every step opens on its own dots, warnings and instruction, not on the recipe's header.
    RecipePage(recipe, onBack, navBar, openAtContent = true, bottomBar = buttons) {
        RecipeSectionTitle(stringResource(Res.string.recipe_instructions))
        Spacer(Modifier.height(8.dp))
        StepDots(count = recipe.steps.size, current = step)
        Spacer(Modifier.height(8.dp))
        if (warnings.isNotEmpty()) {
            SafetyBadges(warnings)
            Spacer(Modifier.height(12.dp))
        }
        Text(
            current.instruction,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 28.sp),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (hasStepPicture(current)) {
            Spacer(Modifier.height(24.dp))
            StepPicture(current, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

internal fun hasStepPicture(step: RecipeStep) = stepTemplate(step) != null || plainStepPicture(step) != null

/**
 * The step's picture, if it has one: as wide as the page (up to [StepPictureMaxSize]) and square, as the tiles are: at
 * Figma's 149dp the food in a tile was too small to make out. In landscape, no taller than half the window, so it fits
 * on screen with the instruction.
 */
@Composable
internal fun StepPicture(step: RecipeStep, modifier: Modifier = Modifier) {
    val template = stepTemplate(step)
    val plainPicture = plainStepPicture(step)
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val pictureModifier = modifier
        .widthIn(max = minOf(StepPictureMaxSize, windowHeight / 2))
        .fillMaxWidth()
        .aspectRatio(1f)
    if (template != null) {
        StepTemplateImage(
            verb = template.first,
            inputs = template.second,
            fallbackImageId = plainPicture,
            contentDescription = null, // the instruction says it
            modifier = pictureModifier,
        )
    } else if (plainPicture != null) {
        StickerImage(
            imageId = plainPicture,
            contentDescription = null, // the instruction says it
            modifier = pictureModifier,
        )
    }
}

/**
 * The step's action as a step template to draw (its verb and a sticker id per input slot), or null when it has
 * no action or the template can't draw it, such as an unknown verb or an input with no bundled sticker; then the
 * step shows [plainStepPicture].
 */
internal fun stepTemplate(step: RecipeStep): Pair<String, Map<String, String>>? {
    val action = step.action ?: return null
    val ids = action.inputsInOrder()
        ?.mapNotNull { (param, item) -> item.imageId?.let { param.name.lowercase() to it } }
        ?.toMap()
    return ids?.takeIf { canDrawStepTemplate(action.verbName, it) }?.let { action.verbName to it }
}

/** The step's single picture: its own [RecipeStep.imageId], else its verb's plain tile, or null for none. */
internal fun plainStepPicture(step: RecipeStep): String? = step.imageId ?: step.action?.verb?.stickerId

/** A step's safety tag as shown and read aloud: "HOT" and "SHARP" are known; anything else as written. */
@Composable
internal fun safetyLabel(tag: String): String = when (tag.uppercase()) {
    "HOT" -> stringResource(Res.string.recipe_safety_hot)
    "SHARP" -> stringResource(Res.string.recipe_safety_sharp)
    else -> tag
}

/**
 * The step's warnings, one white-on-orange badge each (5.56:1) with a warning sign, read as its label.
 * The spec's SAFE stickers aren't bundled yet, so the sign is a plain icon. Wraps at large font sizes.
 */
@Composable
internal fun SafetyBadges(labels: List<String>) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEach { label ->
            Row(
                Modifier
                    .background(colors.primary, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(Res.drawable.ic_warning),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.onPrimary,
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onPrimary,
                )
            }
        }
    }
}

/**
 * The Snap & Cook guardrail on a generated recipe until it's been finished once: "Cook this with staff the first
 * time.", in the safety badges' white on orange with their warning sign. It can't be dismissed and isn't read aloud
 * by the app; screen readers reach it right after the title. Figma has no frame for it (gap G3).
 */
@Composable
private fun CookWithStaffBanner() {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.primary, RoundedCornerShape(4.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(Res.drawable.ic_warning),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = colors.onPrimary,
        )
        Spacer(Modifier.size(12.dp))
        Text(
            stringResource(Res.string.recipe_cook_with_staff),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.onPrimary,
        )
    }
}

/**
 * The step picture's largest side. Figma's "image 14" is 190 x 149; it's drawn larger so the food reads, and capped
 * so a tablet doesn't push Back and Next off the screen.
 */
private val StepPictureMaxSize = 360.dp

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
