package org.hack4impact.risedc.recipes.cookbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import org.hack4impact.risedc.recipes.ui.PickerEntry

/** The two lists filled from a catalog sheet. */
enum class FormList {
    Ingredients,
    Utensils,
    ;

    /** What this list's sheet offers. */
    val choices: List<PickerEntry>
        get() = when (this) {
            Ingredients -> IngredientChoices
            Utensils -> UtensilChoices
        }
}

/**
 * The recipe being typed on the two Add Recipe screens. It lives in memory only; [save] is the one place
 * it is written, at once, to [RecipeStore] (ticket: "Each save is written to local storage at once").
 * Scoped to the [RecipesRoute.CustomRecipeDraft] graph, so leaving the graph discards it.
 *
 * With a recipe id in [start] it edits that saved recipe: the form starts filled in, and [save] replaces it.
 */
@Suppress("TooManyFunctions") // one small function per user action on two screens
class CustomRecipeViewModel(
    start: RecipesRoute.CustomRecipeDraft,
    private val store: RecipeStore,
    private val progress: CookingProgressStore,
    newId: () -> String,
) : ViewModel() {
    /** Fixed when the draft is created, so a repeated Save overwrites the same recipe instead of adding a second. */
    private val recipeId = start.recipeId ?: newId()
    private var nextRowId = 0

    private val _state = MutableStateFlow(
        CustomRecipeState(
            form = CustomRecipeForm(steps = listOf(newRow())),
            editing = start.recipeId != null,
            loading = start.recipeId != null,
        ),
    )
    val state: StateFlow<CustomRecipeState> = _state.asStateFlow()

    init {
        if (start.recipeId != null) {
            viewModelScope.launch {
                val recipe = runCatching { store.get(start.recipeId) }.getOrNull()
                if (recipe == null) {
                    _state.update { it.copy(loading = false, missing = true) }
                    return@launch
                }
                val form = CustomRecipeForm.from(recipe)
                nextRowId = form.steps.size
                _state.update { s ->
                    s.copy(loading = false, form = form.copy(steps = form.steps.ifEmpty { listOf(newRow()) }))
                }
            }
        }
    }

    fun setTitle(title: String) = edit { it.copy(title = title) }

    fun setMinutes(text: String) = edit { it.copy(minutes = text.digitsOnly()) }

    fun setServings(text: String) = edit { it.copy(servings = text.digitsOnly()) }

    fun setMealType(mealType: MealType?) = edit { it.copy(mealType = mealType) }

    /** Opens [list]'s sheet. Ticks left from closing the same sheet come back; another list's are dropped. */
    fun openPicker(list: FormList) = _state.update {
        if (it.pickerList == list) {
            it.copy(pickerOpen = true)
        } else {
            it.copy(pickerOpen = true, pickerList = list, pickerQuery = "", pickerSelection = emptySet())
        }
    }

    /** Closes the sheet but keeps its search and ticks, so they come back if it is reopened. */
    fun closePicker() = _state.update { it.copy(pickerOpen = false) }

    fun setPickerQuery(query: String) = _state.update { it.copy(pickerQuery = query) }

    /** Ticks or unticks an item in the sheet. Items already in the recipe can't be ticked. */
    fun togglePicked(id: String) = _state.update { s ->
        val list = s.pickerList ?: return@update s
        val selection = when {
            s.form.items(list).any { it.id == id } -> s.pickerSelection
            id in s.pickerSelection -> s.pickerSelection - id
            else -> s.pickerSelection + id
        }
        s.copy(pickerSelection = selection)
    }

    /** Adds the ticked items at the end (in the sheet's order), clears the ticks and search, and closes the sheet. */
    fun addPicked() = _state.update { s ->
        val list = s.pickerList ?: return@update s
        val have = s.form.items(list).map { it.id }.toSet()
        val added = list.choices.filter { it.id in s.pickerSelection && it.id !in have }
        val form = when (list) {
            FormList.Ingredients -> s.form.copy(ingredients = s.form.ingredients + added)
            FormList.Utensils -> s.form.copy(utensils = s.form.utensils + added)
        }
        s.copy(form = form, pickerOpen = false, pickerQuery = "", pickerSelection = emptySet())
    }

    fun removeItem(list: FormList, id: String) = edit { form ->
        when (list) {
            FormList.Ingredients -> form.copy(ingredients = form.ingredients.filterNot { it.id == id })
            FormList.Utensils -> form.copy(utensils = form.utensils.filterNot { it.id == id })
        }
    }

    fun addStep() = editSteps { it + newRow() }

    fun editStep(rowId: Int, text: String) =
        editSteps { rows -> rows.map { if (it.id == rowId) it.copy(text = text) else it } }

    /** Removes a warning from a step. Only the user does this: a reworded step may still be hot or sharp. */
    fun removeWarning(rowId: Int, tag: String) =
        editSteps { rows -> rows.map { if (it.id == rowId) it.copy(safety = it.safety - tag) else it } }

    /** Opens the picture sheet for the recipe or a step, with its current picture ticked. */
    fun openPicture(target: PictureTarget) = _state.update { s ->
        val current = when (target) {
            PictureTarget.Recipe -> s.form.imageId
            is PictureTarget.Step -> (s.form.steps.firstOrNull { it.id == target.rowId } ?: return@update s).imageId
        }
        s.copy(picture = PicturePicker(target, selected = current))
    }

    /** Closes the picture sheet without changing anything. */
    fun closePicture() = _state.update { it.copy(picture = null) }

    fun setPictureQuery(query: String) = _state.update { s -> s.copy(picture = s.picture?.copy(query = query)) }

    /** Ticks a picture (one at a time: it replaces the last tick), or unticks the ticked one. */
    fun togglePicture(id: String) = _state.update { s ->
        val picker = s.picture ?: return@update s
        s.copy(picture = picker.copy(selected = if (picker.selected == id) null else id))
    }

    /** Gives the recipe or step the ticked picture, or removes its picture if nothing is ticked; closes the sheet. */
    fun usePicture() = _state.update { s ->
        val picker = s.picture ?: return@update s
        val form = when (val target = picker.target) {
            PictureTarget.Recipe -> s.form.copy(imageId = picker.selected)
            is PictureTarget.Step -> s.form.copy(
                steps = s.form.steps.map { if (it.id == target.rowId) it.copy(imageId = picker.selected) else it },
            )
        }
        s.copy(form = form, picture = null)
    }

    /** Removes a step. The last step stays (emptied), so there is always a field to type in. */
    fun removeStep(rowId: Int) = editSteps { rows ->
        if (rows.size > 1) rows.filterNot { it.id == rowId } else listOf(FormRow(rows.single().id))
    }

    /** "Add Instructions": true if the first screen is complete; otherwise its problems are shown. */
    fun continueToSteps(): Boolean {
        val ok = _state.value.form.infoProblems().isEmpty()
        _state.update { it.copy(showInfoProblems = !ok) }
        return ok
    }

    /**
     * Saves the recipe. Once started, the write always finishes, even if the user leaves the draft
     * meanwhile (which clears this ViewModel and cancels its scope), so a tapped Save is never lost. When
     * it is saved, [CustomRecipeState.savedId] is set (the screen then closes the draft); if the save
     * fails, [CustomRecipeState.saving] goes back to false and [CustomRecipeState.saveFailed] is set, so
     * Save can be tapped again.
     */
    fun save() {
        val current = _state.value
        if (current.saving || current.savedId != null) return
        val form = current.form
        if (form.infoProblems().isNotEmpty() || form.stepProblems().isNotEmpty()) {
            _state.update { it.copy(showInfoProblems = true, showStepProblems = true) }
            return
        }
        _state.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            runCatching { withContext(NonCancellable) { write(form.toRecipe(recipeId), form.original) } }
                .onSuccess { _state.update { it.copy(saving = false, savedId = recipeId) } }
                .onFailure { _state.update { it.copy(saving = false, saveFailed = true) } }
        }
    }

    /** Keep cooking is a step number, so it is forgotten when an edit changes the steps it counts. */
    private suspend fun write(recipe: Recipe, original: Recipe?) {
        store.save(recipe)
        if (original != null && original.steps != recipe.steps) progress.clearProgressIf(recipe.id)
    }

    private fun newRow() = FormRow(nextRowId++)

    private fun edit(change: (CustomRecipeForm) -> CustomRecipeForm) = _state.update { it.copy(form = change(it.form)) }

    private fun editSteps(change: (List<FormRow>) -> List<FormRow>) = edit { it.copy(steps = change(it.steps)) }

    private fun String.digitsOnly() = filter(Char::isDigit).take(CustomRecipeForm.MAX_DIGITS)
}

data class CustomRecipeState(
    val form: CustomRecipeForm = CustomRecipeForm(),
    /** Editing a saved recipe, not adding one: only the title says so. */
    val editing: Boolean = false,
    /** The recipe to edit is still being read. */
    val loading: Boolean = false,
    /** The recipe to edit isn't there any more. */
    val missing: Boolean = false,
    /** Set once "Add Instructions" was tapped with something missing; problems stay shown until fixed. */
    val showInfoProblems: Boolean = false,
    /** Set once Save was tapped with something missing. */
    val showStepProblems: Boolean = false,
    /** True while Save is writing, so it can't be tapped twice. */
    val saving: Boolean = false,
    /** The last Save failed; Save can be tapped again. */
    val saveFailed: Boolean = false,
    /** The saved recipe's id once Save has written it; the draft is done. */
    val savedId: String? = null,
    /** True while an Add Ingredients / Add Utensils sheet is showing. */
    val pickerOpen: Boolean = false,
    /** The list the sheet adds to (kept after closing, with its ticks, until another list's sheet opens). */
    val pickerList: FormList? = null,
    val pickerQuery: String = "",
    /** Sticker ids ticked in the sheet. */
    val pickerSelection: Set<String> = emptySet(),
    /** The picture sheet (Recipe Picture or a step's), while it is showing. */
    val picture: PicturePicker? = null,
) {
    /** The problems to show now: only after the user has tried to move on. */
    val visibleProblems: Set<FormProblem>
        get() = (if (showInfoProblems) form.infoProblems() else emptySet()) +
            (if (showStepProblems) form.stepProblems() else emptySet())
}

/** What a picture sheet is choosing for: the whole recipe (Recipe Picture) or one step. */
sealed interface PictureTarget {
    data object Recipe : PictureTarget

    data class Step(val rowId: Int) : PictureTarget
}

/** A picture sheet: what it is for, its search and the one ticked picture. */
data class PicturePicker(val target: PictureTarget, val query: String = "", val selected: String? = null) {
    /** The pictures this sheet offers: dishes for the recipe, step actions for a step. */
    val choices: List<PickerEntry>
        get() = when (target) {
            PictureTarget.Recipe -> DishPictureChoices
            is PictureTarget.Step -> StepPictureChoices
        }
}

internal fun CustomRecipeForm.items(list: FormList): List<PickerEntry> = when (list) {
    FormList.Ingredients -> ingredients
    FormList.Utensils -> utensils
}
