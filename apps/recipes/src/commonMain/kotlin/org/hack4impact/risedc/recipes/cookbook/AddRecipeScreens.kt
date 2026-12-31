package org.hack4impact.risedc.recipes.cookbook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.recipes.recipe.safetyLabel
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.add_recipe_add_ingredient
import org.hack4impact.risedc.recipes.resources.add_recipe_add_instructions
import org.hack4impact.risedc.recipes.resources.add_recipe_add_step
import org.hack4impact.risedc.recipes.resources.add_recipe_add_utensil
import org.hack4impact.risedc.recipes.resources.add_recipe_add_utensils
import org.hack4impact.risedc.recipes.resources.add_recipe_in_recipe
import org.hack4impact.risedc.recipes.resources.add_recipe_information
import org.hack4impact.risedc.recipes.resources.add_recipe_ingredients
import org.hack4impact.risedc.recipes.resources.add_recipe_ingredients_problem
import org.hack4impact.risedc.recipes.resources.add_recipe_instructions
import org.hack4impact.risedc.recipes.resources.add_recipe_minutes
import org.hack4impact.risedc.recipes.resources.add_recipe_minutes_placeholder
import org.hack4impact.risedc.recipes.resources.add_recipe_minutes_problem
import org.hack4impact.risedc.recipes.resources.add_recipe_name
import org.hack4impact.risedc.recipes.resources.add_recipe_name_problem
import org.hack4impact.risedc.recipes.resources.add_recipe_necessary_items
import org.hack4impact.risedc.recipes.resources.add_recipe_picture
import org.hack4impact.risedc.recipes.resources.add_recipe_picture_hint
import org.hack4impact.risedc.recipes.resources.add_recipe_remove_picture
import org.hack4impact.risedc.recipes.resources.add_recipe_remove_step
import org.hack4impact.risedc.recipes.resources.add_recipe_remove_warning
import org.hack4impact.risedc.recipes.resources.add_recipe_save
import org.hack4impact.risedc.recipes.resources.add_recipe_save_failed
import org.hack4impact.risedc.recipes.resources.add_recipe_servings
import org.hack4impact.risedc.recipes.resources.add_recipe_servings_problem
import org.hack4impact.risedc.recipes.resources.add_recipe_step
import org.hack4impact.risedc.recipes.resources.add_recipe_step_hint
import org.hack4impact.risedc.recipes.resources.add_recipe_step_picture
import org.hack4impact.risedc.recipes.resources.add_recipe_step_picture_hint
import org.hack4impact.risedc.recipes.resources.add_recipe_steps_problem
import org.hack4impact.risedc.recipes.resources.add_recipe_title
import org.hack4impact.risedc.recipes.resources.add_recipe_use_picture
import org.hack4impact.risedc.recipes.resources.add_recipe_utensils
import org.hack4impact.risedc.recipes.resources.back
import org.hack4impact.risedc.recipes.resources.edit_recipe_title
import org.hack4impact.risedc.recipes.resources.groceries_add_ingredients
import org.hack4impact.risedc.recipes.resources.groceries_add_n_ingredients
import org.hack4impact.risedc.recipes.resources.ic_arrow_left
import org.hack4impact.risedc.recipes.resources.ic_edit_box
import org.hack4impact.risedc.recipes.resources.ic_list_box
import org.hack4impact.risedc.recipes.resources.recipe_loading
import org.hack4impact.risedc.recipes.resources.recipe_missing
import org.hack4impact.risedc.recipes.ui.CatalogPickerSheet
import org.hack4impact.risedc.recipes.ui.FlowButton
import org.hack4impact.risedc.recipes.ui.HeadingSpacing
import org.hack4impact.risedc.recipes.ui.PageMargin
import org.hack4impact.risedc.recipes.ui.PageScaffold
import org.hack4impact.risedc.recipes.ui.WidePageMaxWidth
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes
import org.hack4impact.risedc.core.ui.resources.ic_check as coreCheck
import org.hack4impact.risedc.core.ui.resources.ic_plus_circle as corePlusCircle

/**
 * Add Recipe, screen 1 (Figma 383:1143): title, time, servings, meal type, Recipe Picture,
 * ingredients and utensils. Meal type, Recipe Picture and utensils are optional. "Add Instructions"
 * moves on only when the required fields are filled; otherwise each problem is shown under its field.
 * On a tablet the information and the items are side by side ([FormColumns]). Edit Recipe is the same screen.
 */
@Composable
fun RecipeInfoScreen(
    viewModel: CustomRecipeViewModel,
    state: CustomRecipeState,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    val form = state.form
    val problems = state.visibleProblems
    AddRecipeScaffold(
        state = state,
        sectionTitle = stringResource(Res.string.add_recipe_information),
        onBack = onBack,
        primaryButton = {
            FlowButton(
                text = stringResource(Res.string.add_recipe_add_instructions),
                leadingIcon = painterResource(Res.drawable.ic_list_box),
                iconSize = 16.dp,
                onClick = { if (viewModel.continueToSteps()) onContinue() },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        navBar = navBar,
    ) {
        FormColumns(
            first = {
                LabeledTextField(
                    label = stringResource(Res.string.add_recipe_name),
                    value = form.title,
                    current = { viewModel.state.value.form.title },
                    onValueChange = viewModel::setTitle,
                    required = true,
                    problem = problemText(FormProblem.Title in problems, Res.string.add_recipe_name_problem),
                )
                LabeledTextField(
                    label = stringResource(Res.string.add_recipe_minutes),
                    placeholder = stringResource(Res.string.add_recipe_minutes_placeholder),
                    value = form.minutes,
                    current = { viewModel.state.value.form.minutes },
                    onValueChange = viewModel::setMinutes,
                    required = true,
                    problem = problemText(FormProblem.Minutes in problems, Res.string.add_recipe_minutes_problem),
                    numeric = true,
                )
                LabeledTextField(
                    label = stringResource(Res.string.add_recipe_servings),
                    value = form.servings,
                    current = { viewModel.state.value.form.servings },
                    onValueChange = viewModel::setServings,
                    required = true,
                    problem = problemText(FormProblem.Servings in problems, Res.string.add_recipe_servings_problem),
                    numeric = true,
                )
                MealTypeField(form.mealType, viewModel::setMealType)
                RecipePictureField(form.imageId) { viewModel.openPicture(PictureTarget.Recipe) }
            },
            second = {
                FormSectionTitle(stringResource(Res.string.add_recipe_necessary_items))
                PickedListField(
                    title = stringResource(Res.string.add_recipe_ingredients),
                    addLabel = stringResource(Res.string.add_recipe_add_ingredient),
                    items = form.ingredients,
                    required = true,
                    problem = problemText(
                        FormProblem.Ingredients in problems,
                        Res.string.add_recipe_ingredients_problem,
                    ),
                    onAdd = { viewModel.openPicker(FormList.Ingredients) },
                    onRemove = { viewModel.removeItem(FormList.Ingredients, it) },
                )
                PickedListField(
                    title = stringResource(Res.string.add_recipe_utensils),
                    addLabel = stringResource(Res.string.add_recipe_add_utensil),
                    items = form.utensils,
                    // Optional, though Figma marks it required: plenty of recipes need no utensils.
                    required = false,
                    problem = null,
                    onAdd = { viewModel.openPicker(FormList.Utensils) },
                    onRemove = { viewModel.removeItem(FormList.Utensils, it) },
                )
            },
        )
        // The header Back and system back still work while Save writes, so a failed save can land here.
        if (state.saveFailed) ProblemText(stringResource(Res.string.add_recipe_save_failed))
    }
    val pickerList = state.pickerList
    if (state.pickerOpen && pickerList != null) PickerSheet(viewModel, state, pickerList)
    state.picture?.let { PictureSheet(viewModel, form, it) }
}

/**
 * Recipe Picture: the finished dish, shown on the recipe's tile and at the top of the recipe (Figma
 * Preview 405:1280). Figma's Add Recipe has no slot for it; it uses the step picture box. Optional.
 */
@Composable
private fun RecipePictureField(imageId: String?, onChoose: () -> Unit) {
    val label = stringResource(Res.string.add_recipe_picture)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label, required = false)
        PictureBox(
            label = label,
            imageId = imageId,
            pictureName = DishPictureChoices.firstOrNull { it.id == imageId }?.name,
            emptyHint = stringResource(Res.string.add_recipe_picture_hint),
            onChoose = onChoose,
        )
    }
}

/**
 * Add Ingredients / Add Kitchenware: the Groceries Add Ingredient sheet (Figma 241:1037) over that list's
 * catalog. Items already in the recipe are ticked and say "In this recipe".
 */
@Composable
private fun PickerSheet(viewModel: CustomRecipeViewModel, state: CustomRecipeState, list: FormList) {
    val count = state.pickerSelection.size
    val inRecipe = state.form.items(list).map { it.id }.toSet()
    CatalogPickerSheet(
        entries = list.choices,
        query = state.pickerQuery,
        currentQuery = { viewModel.state.value.pickerQuery },
        onQueryChange = viewModel::setPickerQuery,
        selection = state.pickerSelection,
        onToggle = viewModel::togglePicked,
        onDismiss = viewModel::closePicker,
        addLabel = when (list) {
            FormList.Ingredients if count == 0 -> stringResource(Res.string.groceries_add_ingredients)
            FormList.Ingredients -> pluralStringResource(Res.plurals.groceries_add_n_ingredients, count, count)
            // No count: "Add 2 Kitchenware" reads oddly.
            FormList.Utensils -> stringResource(Res.string.add_recipe_add_utensils)
        },
        onAdd = viewModel::addPicked,
        isAlreadyAdded = { it.id in inRecipe },
        alreadyAddedLabel = stringResource(Res.string.add_recipe_in_recipe),
    )
}

/**
 * Add Recipe, screen 2 (Figma 386:1910): a 94dp text area per step and "+" for another, then Back and
 * Save, 150dp-wide halves 20dp apart. Save writes the recipe to the device at once. The design's
 * per-step photo upload and Preview button aren't built: `Recipe` has no photo field, and Save (with the
 * check from the Preview screen's Finish) takes Preview's place. A saved recipe has Preview in Edit Cookbook.
 */
@Composable
fun RecipeStepsScreen(
    viewModel: CustomRecipeViewModel,
    state: CustomRecipeState,
    onBack: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    AddRecipeScaffold(
        state = state,
        sectionTitle = stringResource(Res.string.add_recipe_instructions),
        onBack = onBack,
        primaryButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                FlowButton(
                    text = stringResource(Res.string.back),
                    leadingIcon = painterResource(Res.drawable.ic_arrow_left),
                    onClick = onBack,
                    modifier = Modifier.weight(1f),
                    style = RiseButtonStyle.Secondary,
                    // Not while Save writes: the draft closes itself once the recipe is saved.
                    enabled = !state.saving,
                )
                FlowButton(
                    text = stringResource(Res.string.add_recipe_save),
                    leadingIcon = painterResource(CoreRes.drawable.coreCheck),
                    onClick = viewModel::save,
                    modifier = Modifier.weight(1f),
                    enabled = !state.saving,
                )
            }
        },
        navBar = navBar,
    ) {
        // Figma 386:1910: label 8 box, box 16 picture, picture 20 next step, last picture 16 "+".
        Column(Modifier.fillMaxWidth()) {
            state.form.steps.forEachIndexed { index, row ->
                // Keyed by the row, so removing a step doesn't hand its focus and cursor to the next one.
                key(row.id) {
                    if (index > 0) Spacer(Modifier.height(20.dp))
                    StepFields(viewModel, state, index, row)
                }
            }
            problemText(FormProblem.Steps in state.visibleProblems, Res.string.add_recipe_steps_problem)?.let {
                Spacer(Modifier.height(8.dp))
                ProblemText(it)
            }
            Spacer(Modifier.height(16.dp))
            AddRowButton(stringResource(Res.string.add_recipe_add_step), onClick = viewModel::addStep)
        }
        if (state.saveFailed) ProblemText(stringResource(Res.string.add_recipe_save_failed))
    }
    state.picture?.let { PictureSheet(viewModel, state.form, it) }
}

/**
 * One step: its label (with the remove badge once there are two or more steps), the 94dp text area,
 * the step's warnings if it was saved with any, then the picture box (beside them on a tablet).
 */
@Composable
private fun StepFields(viewModel: CustomRecipeViewModel, state: CustomRecipeState, index: Int, row: FormRow) {
    val number = index + 1
    val label = stringResource(Res.string.add_recipe_step, number)
    Box(Modifier.fillMaxWidth().height(StepLabelHeight)) {
        FieldLabel(label, required = index == 0, modifier = Modifier.align(Alignment.CenterStart))
        if (state.form.steps.size > 1) {
            // Figma's label row is 18dp; the 48dp touch target hangs over the space around it
            // instead of pushing the text box down.
            Box(Modifier.align(Alignment.CenterEnd).wrapContentSize(unbounded = true)) {
                RemoveButton(stringResource(Res.string.add_recipe_remove_step, number)) {
                    viewModel.removeStep(row.id)
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    FormColumns(
        first = {
            OutlinedInput(
                value = row.text,
                current = { viewModel.state.value.form.steps.firstOrNull { it.id == row.id }?.text.orEmpty() },
                onValueChange = { viewModel.editStep(row.id, it) },
                placeholder = stringResource(Res.string.add_recipe_step_hint, number),
                description = fieldDescription(label, required = index == 0),
                isError = index == 0 && FormProblem.Steps in state.visibleProblems,
                minHeight = TextAreaHeight,
                singleLine = false,
            )
            row.safety.forEach { tag ->
                val warning = safetyLabel(tag)
                WarningCard(
                    text = warning,
                    removeLabel = stringResource(Res.string.add_recipe_remove_warning, warning, number),
                    onRemove = { viewModel.removeWarning(row.id, tag) },
                )
            }
        },
        second = {
            PictureBox(
                label = stringResource(Res.string.add_recipe_step_picture, number),
                imageId = row.imageId,
                pictureName = StepPictureChoices.firstOrNull { it.id == row.imageId }?.name,
                emptyHint = stringResource(Res.string.add_recipe_step_picture_hint),
                onChoose = { viewModel.openPicture(PictureTarget.Step(row.id)) },
            )
        },
        gap = 16.dp,
    )
}

/** Figma's step label row: 18dp (Lexend Medium 14). */
private val StepLabelHeight = 18.dp

/**
 * The recipe's or a step's picture: the same search sheet as Add Ingredients (Figma 241:1037) over the
 * dish or step stickers, one pick at a time. "Use Picture" gives it the ticked one; unticking its
 * current picture turns the button into "Remove Picture" (the box has no delete badge of its own, so a
 * step never shows two trash badges, one for the step and one for its picture).
 */
@Composable
private fun PictureSheet(viewModel: CustomRecipeViewModel, form: CustomRecipeForm, picker: PicturePicker) {
    val had = when (val target = picker.target) {
        PictureTarget.Recipe -> form.imageId
        is PictureTarget.Step -> form.steps.firstOrNull { it.id == target.rowId }?.imageId
    }
    val removing = picker.selected == null && had != null
    CatalogPickerSheet(
        entries = picker.choices,
        query = picker.query,
        currentQuery = { viewModel.state.value.picture?.query.orEmpty() },
        onQueryChange = viewModel::setPictureQuery,
        selection = setOfNotNull(picker.selected),
        onToggle = viewModel::togglePicture,
        onDismiss = viewModel::closePicture,
        addLabel = stringResource(
            if (removing) Res.string.add_recipe_remove_picture else Res.string.add_recipe_use_picture,
        ),
        onAdd = viewModel::usePicture,
        addIcon = painterResource(CoreRes.drawable.coreCheck),
        addEnabled = picker.selected != null || removing,
    )
}

/**
 * The shared page layout ([PageScaffold]) with the 32sp "Add Recipe" (or "Edit Recipe") title and its orange
 * icon, and a section heading with no icon. The content scrolls, fields 20dp apart, and the whole screen sits above the
 * on-screen keyboard so the field being typed in stays visible.
 */
@Composable
private fun AddRecipeScaffold(
    state: CustomRecipeState,
    sectionTitle: String,
    onBack: () -> Unit,
    primaryButton: @Composable () -> Unit,
    navBar: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    PageScaffold(
        title = stringResource(if (state.editing) Res.string.edit_recipe_title else Res.string.add_recipe_title),
        titleIcon = painterResource(
            if (state.editing) Res.drawable.ic_edit_box else CoreRes.drawable.corePlusCircle,
        ),
        sectionIcon = null,
        sectionTitle = sectionTitle,
        onBack = onBack,
        primaryButton = primaryButton.takeUnless { state.loading || state.missing },
        navBar = navBar,
        modifier = Modifier.imePadding(),
        spacing = AddRecipeHeadingSpacing,
        maxWidth = WidePageMaxWidth,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(AddRecipeContentPadding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when {
                state.loading -> {
                    val loading = stringResource(Res.string.recipe_loading)
                    CircularProgressIndicator(
                        Modifier.align(Alignment.CenterHorizontally).semantics { contentDescription = loading },
                    )
                }
                state.missing -> Text(
                    stringResource(Res.string.recipe_missing),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                else -> content()
            }
        }
    }
}

/**
 * Two halves of the form: one under the other on a phone, [gap] apart, and side by side where each is still about as
 * wide as a phone's field (any tablet, either way up). Bigger text needs more room, so it goes back to one column.
 * The designers haven't drawn these screens for tablets yet.
 *
 * One layout for both, so turning or resizing the window moves the fields without rebuilding them (which would take the
 * focus, cursor and keyboard from the one being typed in).
 */
@Composable
internal fun FormColumns(
    first: @Composable ColumnScope.() -> Unit,
    second: @Composable ColumnScope.() -> Unit,
    gap: Dp = 20.dp,
) {
    Layout(
        contents = listOf(
            { Column(verticalArrangement = Arrangement.spacedBy(gap), content = first) },
            { Column(verticalArrangement = Arrangement.spacedBy(gap), content = second) },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) { (firstMeasurables, secondMeasurables), constraints ->
        val width = constraints.maxWidth
        val between = ColumnGap.roundToPx()
        val sideBySide = width >= (TwoColumnMinWidth * fontScale.coerceAtLeast(1f)).roundToPx()
        val columnWidth = if (sideBySide) (width - between) / 2 else width
        val column = Constraints.fixedWidth(columnWidth)
        val start = firstMeasurables.single().measure(column)
        val end = secondMeasurables.single().measure(column)
        val below = start.height + gap.roundToPx()
        layout(width, if (sideBySide) maxOf(start.height, end.height) else below + end.height) {
            start.placeRelative(0, 0)
            if (sideBySide) end.placeRelative(width - columnWidth, 0) else end.placeRelative(0, below)
        }
    }
}

private val ColumnGap = 32.dp

/** Two 280dp fields and the [ColumnGap] between them. */
private val TwoColumnMinWidth = 592.dp

/**
 * Figma (Edit Cookbook and Add Recipe): the title row's 40dp disc sits 28dp below the status bar and the
 * next thing ([top], or else the section heading) 28dp below the disc; the section heading has 20dp
 * above (after [top]) and below. The back button's 48dp touch target is 4dp taller than the disc on
 * each side, hence the 24s. The 20dp below is [AddRecipeContentPadding]'s top, inside the scrolling
 * content, so what scrolls (and a remove badge's touch target at the top) isn't cut off 20dp early.
 */
internal val AddRecipeHeadingSpacing = HeadingSpacing(
    aboveTitle = 24.dp,
    afterBack = 20.dp,
    afterTitleIcon = 12.dp,
    aboveTop = 24.dp,
    aboveSection = 24.dp,
    aboveSectionAfterTop = 20.dp,
    belowSection = 0.dp,
)

/** Padding for the scrolling content of Edit Cookbook and Add Recipe: Figma's 20dp under the heading. */
internal val AddRecipeContentPadding =
    PaddingValues(start = PageMargin, end = PageMargin, top = 20.dp, bottom = 8.dp)

@Composable
private fun problemText(show: Boolean, text: StringResource): String? = if (show) stringResource(text) else null
