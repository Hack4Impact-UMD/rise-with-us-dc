package org.hack4impact.risedc.recipes

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import org.hack4impact.risedc.core.ui.camera.clearCameraFolder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Once per app start (not per screen): clears the camera's leftovers ([onAppStart]), then finds the recipe left part
 * way through, so the app can open its checklist with Keep cooking on it (task 17). The checklist gives the context;
 * it never jumps into a step.
 */
class RecipesStartup(
    private val progress: CookingProgressStore,
    private val lookup: RecipeLookup,
    private val clearCamera: suspend (olderThan: Duration) -> Unit = ::clearCameraFolder,
) {
    private val lock = Mutex()
    private var done = false
    private var cleared = false

    /**
     * Deletes photos a closed app left in the camera folder (Snap & Cook never keeps one). Only files older than a
     * few minutes, so a photo the camera delivers right after a restart is still there. Once per app start.
     */
    suspend fun onAppStart() = lock.withLock {
        if (cleared) return@withLock
        clearCamera(CAMERA_LEFTOVER_AGE)
        cleared = true
    }

    /**
     * The id of the recipe to reopen, the first time this is called in this app start; null after that,
     * or when nothing was left past its first step, or that recipe (or step) is gone. Progress for a recipe that is
     * gone is cleared; progress past the recipe's last step is kept (and not reopened).
     */
    suspend fun recipeToResume(): String? = lock.withLock {
        if (done) return@withLock null
        val saved = progress.getProgress()
        val step = saved?.stepIndex ?: 0
        val recipe = saved?.takeIf { step >= 1 }?.let { left ->
            // A lookup that fails says nothing about the recipe, so its progress is kept for next time.
            lookupOrNull(left.recipeId)?.let { found ->
                // Gone (deleted, or an unsaved Snap & Cook recipe): forget its progress, unless another recipe's
                // progress was saved meanwhile.
                found.firstOrNull() ?: null.also { progress.clearProgressIf(left.recipeId) }
            }
        }
        // Only now: cancelled part way (the screen went away), the next try asks again.
        done = true
        // The same rule as the checklist's Keep cooking button, so the reopened checklist always offers it.
        recipe?.takeIf { step in 1..it.steps.lastIndex }?.id
    }

    /** The lookup's answer, or null if it failed. Cancelling isn't failing: it goes on up, so `done` isn't set. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun lookupOrNull(id: String) = try {
        lookup.recipes(listOf(id))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object {
        /** A camera file older than this at app start is a leftover; a newer one may still be on its way in. */
        val CAMERA_LEFTOVER_AGE = 10.minutes
    }
}
