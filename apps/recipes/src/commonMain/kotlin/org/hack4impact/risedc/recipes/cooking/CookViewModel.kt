package org.hack4impact.risedc.recipes.cooking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.common.speech.Speaker
import org.hack4impact.risedc.core.data.model.CookingPreferences
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import kotlin.time.Clock

/**
 * ViewModel for a single cooking step (`Cook(recipeId, step)`):
 * - Persists the active recipe & step in [CookingProgressStore]
 * - Autoplays step audio once per step visit when Settings autoplay is enabled (without restarting
 *   on recomposition or rotation)
 * - Supports reading the current step aloud via [Speaker]
 * - Clears saved cooking progress when finishing the recipe or exiting back to the checklist.
 */
@Suppress("TooManyFunctions")
class CookViewModel(
    private val recipeId: String,
    private val requestedStep: Int,
    private val recipeLookup: RecipeLookup,
    private val progressStore: CookingProgressStore,
    private val preferencesStore: RecipePreferencesStore,
    private val speaker: Speaker,
    private val clock: Clock,
) : ViewModel() {
    private val loadedRecipe = MutableStateFlow<RecipeLoad>(RecipeLoad.Loading)
    private val loadedPrefs = MutableStateFlow<CookingPreferences?>(null)

    private var isResumed = false
    private var hasAutoplayed = false
    private var speechJob: Job? = null
    private var requestSequence = 0L
    private var activeRequestId = 0L

    val state: StateFlow<CookState> = loadedRecipe
        .map { load ->
            when (load) {
                RecipeLoad.Loading -> CookState.Loading
                RecipeLoad.Missing -> CookState.Missing
                is RecipeLoad.Ready -> {
                    val recipe = load.recipe
                    val stepIndex = requestedStep.coerceIn(0, recipe.steps.lastIndex)
                    CookState.Loaded(
                        recipe = recipe,
                        stepIndex = stepIndex,
                        step = recipe.steps[stepIndex],
                    )
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CookState.Loading)

    init {
        viewModelScope.launch {
            val prefs = preferencesStore.observePreferences().first()
            loadedPrefs.value = prefs
            maybeAutoplay()
        }
        viewModelScope.launch {
            val recipe = recipeLookup.recipes(listOf(recipeId)).firstOrNull()
            if (recipe == null || recipe.steps.isEmpty()) {
                loadedRecipe.value = RecipeLoad.Missing
            } else {
                val stepIndex = requestedStep.coerceIn(0, recipe.steps.lastIndex)
                progressStore.saveProgress(
                    recipeId = recipe.id,
                    stepIndex = stepIndex,
                    updatedAtMillis = clock.now().toEpochMilliseconds(),
                )
                loadedRecipe.value = RecipeLoad.Ready(recipe)
                maybeAutoplay()
            }
        }
    }

    fun onScreenResumed() {
        isResumed = true
        maybeAutoplay()
    }

    fun onScreenPaused() {
        isResumed = false
        stopActiveSpeech()
    }

    fun navigateToNextStep(onNextStep: (nextStep: Int) -> Unit) {
        val ready = loadedRecipe.value as? RecipeLoad.Ready ?: return
        val currentStep = requestedStep.coerceIn(0, ready.recipe.steps.lastIndex)
        if (currentStep < ready.recipe.steps.lastIndex) {
            stopActiveSpeech()
            onNextStep(currentStep + 1)
        }
    }

    fun navigateToPreviousStep(onPreviousStep: (prevStep: Int) -> Unit, onExitToChecklist: () -> Unit) {
        val ready = loadedRecipe.value as? RecipeLoad.Ready
        val currentStep = if (ready != null) requestedStep.coerceIn(0, ready.recipe.steps.lastIndex) else requestedStep
        if (currentStep > 0) {
            stopActiveSpeech()
            onPreviousStep(currentStep - 1)
        } else {
            exitToChecklist(onExitToChecklist)
        }
    }

    fun finishCooking(onFinished: () -> Unit) {
        stopActiveSpeech()
        viewModelScope.launch {
            withContext(NonCancellable) {
                progressStore.clearProgress()
            }
            onFinished()
        }
    }

    fun exitToChecklist(onExit: () -> Unit) {
        stopActiveSpeech()
        viewModelScope.launch {
            withContext(NonCancellable) {
                progressStore.clearProgress()
            }
            onExit()
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (activeRequestId != 0L) {
            speaker.stop()
        }
    }

    private fun maybeAutoplay() {
        val ready = loadedRecipe.value as? RecipeLoad.Ready
        val prefs = loadedPrefs.value
        val shouldCheck = !hasAutoplayed && isResumed
        if (shouldCheck && ready != null && prefs != null) {
            hasAutoplayed = true
            if (prefs.autoplayAudio) {
                currentAudioText()?.let(::startSpeech)
            }
        }
    }

    private fun currentAudioText(): String? {
        val ready = loadedRecipe.value as? RecipeLoad.Ready
        val step = ready?.recipe?.steps?.getOrNull(requestedStep.coerceIn(0, ready.recipe.steps.lastIndex))
        return step?.audioText?.takeIf { it.isNotBlank() } ?: step?.instruction
    }

    private fun startSpeech(text: String) {
        if (text.isBlank()) return
        val requestId = ++requestSequence
        activeRequestId = requestId
        speechJob?.cancel()
        speechJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            speaker.speak(text)
            if (activeRequestId == requestId) {
                activeRequestId = 0L
            }
        }
    }

    private fun stopActiveSpeech() {
        val hadActiveSpeech = activeRequestId != 0L || speaker.isSpeaking.value
        speechJob?.cancel()
        speechJob = null
        activeRequestId = 0L
        if (hadActiveSpeech) {
            speaker.stop()
        }
    }

    private sealed interface RecipeLoad {
        data object Loading : RecipeLoad
        data object Missing : RecipeLoad
        data class Ready(val recipe: Recipe) : RecipeLoad
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

sealed interface CookState {
    data object Loading : CookState
    data object Missing : CookState
    data class Loaded(val recipe: Recipe, val stepIndex: Int, val step: RecipeStep) : CookState
}
