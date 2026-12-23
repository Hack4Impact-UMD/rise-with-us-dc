package org.hack4impact.risedc.recipes.snap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.snap.FailureReason
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.core.data.snap.SnapDebugLog
import org.hack4impact.risedc.core.data.snap.SnapResult
import org.hack4impact.risedc.core.ui.camera.CapturedPhoto

/** The Snap screen's five states (plan §3), and [Loading] before them. */
sealed interface SnapState {
    /** Reading whether Snap & Cook is on in Settings: a moment, and nothing can be tapped but Back. */
    data object Loading : SnapState

    /** Take Photo. */
    data object Ready : SnapState

    /** Waiting for Gemini. */
    data object Working : SnapState

    /** [details]: debug builds only, what the request did (Gemini's full output), for the developer to read. */
    data class Error(val error: SnapError, val details: String? = null) : SnapState

    /** The recipes from the last photo, one or two. */
    data class Results(val recipes: List<Recipe>) : SnapState

    /** After Finish on one of [results]: save [recipe]? Answering goes back to [results]. */
    data class AskSave(val recipe: Recipe, val results: List<Recipe>) : SnapState
}

/**
 * One Snap session (plan §6.1): a photo in, Gemini's recipes out, and after a recipe is cooked to the end, the
 * question whether to save it.
 *
 * The photo is private, never in the state: it's kept only while an error offers Try Again with it, and dropped on
 * every other result, on [back] and when this ViewModel goes. Nothing logs, saves or bundles it. The session's
 * recipes live in [generated] (memory) until Back from Results or the screen goes; only [save] writes one.
 *
 * @param hasCamera core/ui's `hasCamera`, passed with `parametersOf` so tests can choose.
 * @param debugLog debug builds only: its text goes into [SnapState.Error.details].
 */
// One screen with its states and their transitions (plan §3); splitting it would split the state machine.
@Suppress("TooManyFunctions")
class SnapViewModel(
    private val snap: SnapAndCook,
    private val generated: GeneratedRecipes,
    private val store: RecipeStore,
    preferences: RecipePreferencesStore,
    hasCamera: Boolean,
    private val debugLog: SnapDebugLog? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(
        when {
            !snap.isAvailable -> SnapState.Error(SnapError.Off)
            !hasCamera -> SnapState.Error(SnapError.NoCamera)
            else -> SnapState.Loading
        },
    )
    val state: StateFlow<SnapState> = _state.asStateFlow()

    /** The photo, kept only for Try Again. */
    private var photo: ByteArray? = null

    /** The last recipes shown, for Back (or a failed photo) to return to. */
    private var previous: List<Recipe>? = null

    /** This session's ids in [generated]: only these are ever removed from it by this ViewModel. */
    private var sessionIds: Set<String> = emptySet()

    /** Recipes already asked about this session: the question comes once. */
    private val asked = mutableSetOf<String>()

    private var request: Job? = null
    private var saving = false

    /**
     * Leaves Loading for Take Photo or TurnedOff. Read once: Settings opens only from Home, which closes Snap. A
     * build without Snap & Cook, or a device without a camera, keeps saying so.
     */
    private val loading: Job = viewModelScope.launch {
        if (_state.value != SnapState.Loading) return@launch
        val turnedOn = preferences.getPreferences().snapAndCook
        _state.value = if (turnedOn) SnapState.Ready else SnapState.Error(SnapError.TurnedOff)
    }

    init {
        // Finish on one of this session's recipes marks it finished while Snap waits underneath.
        viewModelScope.launch { generated.entries.collect { askToSaveIfFinished() } }
    }

    /**
     * The camera returned a photo. Only from Ready, Results, or an error that isn't final; otherwise it's discarded.
     * Working shows straight away: the photo is read (shrunk, which takes a moment) here, where Back cancels it and a
     * screen rotation doesn't, and then sent. One that can't be read is [SnapError.CameraFailed].
     */
    fun onPhoto(captured: CapturedPhoto) {
        val current = _state.value
        if (current == SnapState.Loading) {
            // Android can close the app while the camera is open, and then hands the photo to a new ViewModel.
            viewModelScope.launch {
                loading.join()
                onPhoto(captured)
            }
            return
        }
        if (!canTakePhoto(current)) {
            viewModelScope.launch { captured.discard() }
            return
        }
        if (current is SnapState.Results) previous = current.recipes
        photo = null
        _state.value = SnapState.Working
        request = viewModelScope.launch {
            // Reading deletes the camera's file either way, even if Back cancels it.
            val bytes = captured.read()
            if (bytes == null) {
                request = null
                _state.value = SnapState.Error(SnapError.CameraFailed)
                return@launch
            }
            photo = bytes
            ask(bytes)
        }
    }

    /** The camera didn't open, or its photo couldn't be read. */
    fun onCameraFailed() {
        if (_state.value == SnapState.Loading) {
            viewModelScope.launch {
                loading.join()
                onCameraFailed()
            }
            return
        }
        if (!canTakePhoto(_state.value)) return
        photo = null
        _state.value = SnapState.Error(SnapError.CameraFailed)
    }

    /** Try Again with the same photo: only after TooSlow, NoInternet or Busy. */
    fun tryAgain() {
        val error = (_state.value as? SnapState.Error)?.error ?: return
        val bytes = photo
        if (!error.keepsPhoto || bytes == null) return
        send(bytes)
    }

    /** Save Recipe: saves the recipe (still [org.hack4impact.risedc.core.data.model.RecipeSource.GENERATED]). */
    fun save() {
        val asking = _state.value as? SnapState.AskSave ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                // Saving is only offered after a Finish, so a saved generated recipe is always finished once.
                withContext(NonCancellable) { store.save(asking.recipe.copy(status = RecipeStatus.PUBLISHED)) }
                generated.markSaved(asking.recipe.id)
                if (_state.value == asking) showResults(asking.results)
            } finally {
                saving = false
            }
        }
    }

    /** Don't Save: nothing is written, and this recipe isn't asked about again this session. */
    fun dontSave() {
        val asking = _state.value as? SnapState.AskSave ?: return
        if (saving) return
        showResults(asking.results)
    }

    /** Back, from the screen's button or the system. False means leave Snap. */
    fun back(): Boolean = when (val current = _state.value) {
        SnapState.Loading, SnapState.Ready -> false
        SnapState.Working -> {
            // A call already sent still counts against the day's budget.
            request?.cancel()
            request = null
            photo = null
            showPreviousOrReady()
            true
        }
        is SnapState.Error -> {
            photo = null
            // Even after a final error, recipes from an earlier photo are still there to go back to.
            if (current.error.isFinal && previous == null) {
                false
            } else {
                showPreviousOrReady()
                true
            }
        }
        is SnapState.Results -> {
            generated.remove(sessionIds)
            sessionIds = emptySet()
            previous = null
            _state.value = SnapState.Ready
            true
        }
        is SnapState.AskSave -> {
            dontSave()
            true
        }
    }

    /** Leaving Snap from a final error is done with its message: coming back shows the earlier recipes, if any. */
    fun dismissFinalError() {
        if ((_state.value as? SnapState.Error)?.error?.isFinal == true) back()
    }

    override fun onCleared() {
        photo = null
        generated.remove(sessionIds)
        sessionIds = emptySet()
    }

    private fun canTakePhoto(state: SnapState) = when (state) {
        SnapState.Ready, is SnapState.Results -> true
        is SnapState.Error -> !state.error.isFinal
        SnapState.Loading, SnapState.Working, is SnapState.AskSave -> false
    }

    private fun send(bytes: ByteArray) {
        _state.value = SnapState.Working
        request = viewModelScope.launch { ask(bytes) }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun ask(bytes: ByteArray) {
        var unexpected: String? = null
        val result = try {
            snap.recipesFrom(bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The data layer turns every expected failure into a result; anything else is a bug.
            unexpected = e.stackTraceToString()
            SnapResult.Failed(FailureReason.REQUEST)
        }
        request = null
        onResult(result, unexpected)
    }

    private fun onResult(result: SnapResult, unexpected: String? = null) {
        if (result is SnapResult.Recipes && result.recipes.isNotEmpty()) {
            photo = null
            // Into the holder before Results, so a card tapped straight away resolves.
            generated.replace(sessionIds, result.recipes)
            sessionIds = result.recipes.map { it.id }.toSet()
            previous = result.recipes
            showResults(result.recipes)
            return
        }
        val error = SnapError.from(result) ?: SnapError.NoRecipe
        if (!error.keepsPhoto) photo = null
        val details = debugLog?.let { log -> listOfNotNull(log.text.ifBlank { null }, unexpected).joinToString("\n\n") }
        _state.value = SnapState.Error(error, details?.ifBlank { null })
    }

    private fun showPreviousOrReady() {
        _state.value = previous?.let { SnapState.Results(it) } ?: SnapState.Ready
    }

    private fun showResults(recipes: List<Recipe>) {
        _state.value = SnapState.Results(recipes)
        askToSaveIfFinished()
    }

    /** On Results, a session recipe that was finished, isn't saved and wasn't asked about: ask now. */
    private fun askToSaveIfFinished() {
        val results = _state.value as? SnapState.Results ?: return
        val entries = generated.entries.value
        val finished = results.recipes.firstNotNullOfOrNull { recipe ->
            entries[recipe.id]?.takeIf { it.finished && !it.saved && recipe.id in sessionIds && recipe.id !in asked }
        } ?: return
        asked += finished.recipe.id
        _state.value = SnapState.AskSave(finished.recipe, results.recipes)
    }
}
