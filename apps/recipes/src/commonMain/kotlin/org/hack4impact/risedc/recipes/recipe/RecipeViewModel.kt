package org.hack4impact.risedc.recipes.recipe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.common.speech.Speaker
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.recipes.snap.GeneratedRecipes
import kotlin.time.Clock

/**
 * One recipe's pages (task 17): the checklist and its steps. Owned by the checklist's back-stack entry
 * and shared by the steps above it, so the recipe loads once, a recipe opened fresh starts with nothing
 * ticked, and the ticks are still there when Back on the first step returns to the checklist.
 *
 * It also saves the step on screen so cooking can carry on later (Keep cooking), and reads each step
 * aloud when it appears unless that is turned off (decision 0011). The steps share this ViewModel, so
 * speech is keyed by step index: only the step that started it can stop it.
 */
class RecipeViewModel(
    private val recipeId: String,
    private val lookup: RecipeLookup,
    private val progress: CookingProgressStore,
    private val preferences: RecipePreferencesStore,
    private val speaker: Speaker,
    private val clock: Clock,
    private val generated: GeneratedRecipes,
) : ViewModel() {
    private val _state = MutableStateFlow<RecipePageState>(RecipePageState.Loading)
    val state: StateFlow<RecipePageState> = _state.asStateFlow()

    /** The step being read aloud, and its speech. */
    private var speakingStep: Int? = null
    private var speech: Job? = null

    /**
     * The step last read, so coming back to the same screen (after rotation, say) doesn't read it again.
     * Cleared when that step's speech is cut off, so it is read again in full.
     */
    private var readStep: Int? = null

    init {
        viewModelScope.launch {
            val recipe = runCatching { lookup.recipes(listOf(recipeId)).firstOrNull() }.getOrNull()
            _state.value = recipe?.let {
                // Fixed for this visit: Finish doesn't make the banner vanish under the participant.
                RecipePageState.Ready(it, showCookWithStaff = it.needsStaffTheFirstTime())
            } ?: RecipePageState.Missing
            if (recipe != null) {
                // Live, so it follows the steps; a recipe left on its first step just starts again.
                val laterSteps = 1..recipe.steps.lastIndex
                progress.observeProgress().collect { saved ->
                    val step = saved?.stepIndex?.takeIf { saved.recipeId == recipeId && it in laterSteps }
                    updateReady { it.copy(keepCookingStep = step) }
                }
            }
        }
    }

    /** Ticks or unticks one ingredient or utensil. */
    fun toggle(item: ChecklistItem) = updateReady { it.copy(ticked = it.ticked.toggle(item), earlyTap = false) }

    /**
     * Cooking Instructions. Never a dead end: with everything ticked, or on a second tap, it goes on
     * (returns true); the first early tap only shows the reminder under the button.
     */
    fun startCooking(): Boolean {
        val ready = _state.value as? RecipePageState.Ready ?: return false
        val goOn = ready.allTicked || ready.earlyTap
        if (!goOn) _state.value = ready.copy(earlyTap = true)
        if (goOn) readStep = null // the first step is read again, even if it was the last one read
        return goOn
    }

    /**
     * Step [step] is on screen: saves it for Keep cooking and reads it aloud, [warnings] first, unless
     * read-aloud is off or it was the last step read. Speech that isn't available is skipped silently.
     */
    fun showStep(step: Int, warnings: List<String>) {
        val current = (_state.value as? RecipePageState.Ready)?.recipe?.steps?.getOrNull(step) ?: return
        persist { progress.saveProgress(recipeId, step, clock.now().toEpochMilliseconds()) }
        if (step == readStep) return
        readStep = step
        speech?.cancel()
        speakingStep = step
        speech = viewModelScope.launch {
            if (preferences.getPreferences().readStepsAloud) {
                val sentence = current.audioText?.takeIf { it.isNotBlank() } ?: current.instruction
                speaker.speak((warnings + sentence).joinToString(". "))
            }
        }
    }

    /**
     * Step [step] left the screen: stops its speech (cancelling stops only that request), not another step's.
     * Speech cut off part-way is forgotten, so the step is read again from the start when it comes back.
     */
    fun hideStep(step: Int) {
        if (speakingStep != step) return
        if (speech?.isActive == true && readStep == step) readStep = null
        speech?.cancel()
        speech = null
        speakingStep = null
    }

    /**
     * Finish: the recipe is done, so there is nothing to keep cooking. An unsaved Snap & Cook recipe is marked
     * finished, which takes its cook-with-staff banner away and lets Snap ask whether to save it; other recipes
     * aren't affected.
     */
    fun finish() {
        generated.markFinished(recipeId)
        persist { progress.clearProgress() }
    }

    /** Saving outlives this ViewModel: Finish closes the recipe (and clears it) straight away. */
    private fun persist(save: suspend () -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { save() } }
    }

    private fun updateReady(change: (RecipePageState.Ready) -> RecipePageState.Ready) =
        _state.update { if (it is RecipePageState.Ready) change(it) else it }

    private fun Set<ChecklistItem>.toggle(item: ChecklistItem) = if (item in this) this - item else this + item
}

/**
 * A Snap & Cook recipe not yet cooked to the end on this device: the guardrail banner says to cook it with staff
 * ([RecipeStatus.PUBLISHED] on a generated recipe means "finished once"; proposed decision 0016).
 */
internal fun Recipe.needsStaffTheFirstTime() = source == RecipeSource.GENERATED && status != RecipeStatus.PUBLISHED

/** An ingredient or utensil on the checklist, by its place in the recipe (two can share a name). */
data class ChecklistItem(val kind: Kind, val index: Int) {
    enum class Kind { Ingredient, Utensil }
}

sealed interface RecipePageState {
    data object Loading : RecipePageState

    /** No recipe has this id (for example a saved one that was deleted). */
    data object Missing : RecipePageState

    /**
     * [earlyTap]: Cooking Instructions was tapped before everything was ticked. [keepCookingStep]: the
     * step this recipe was left on, if it was left past the first one. [showCookWithStaff]: the "cook this with
     * staff the first time" banner, decided when the recipe loads.
     */
    data class Ready(
        val recipe: Recipe,
        val ticked: Set<ChecklistItem> = emptySet(),
        val earlyTap: Boolean = false,
        val keepCookingStep: Int? = null,
        val showCookWithStaff: Boolean = false,
    ) : RecipePageState {
        val items: List<ChecklistItem>
            get() = recipe.ingredients.indices.map { ChecklistItem(ChecklistItem.Kind.Ingredient, it) } +
                recipe.utensils.indices.map { ChecklistItem(ChecklistItem.Kind.Utensil, it) }

        val allTicked: Boolean get() = ticked.containsAll(items)
    }
}
