package org.hack4impact.risedc.recipes

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipeLookup

/**
 * Once per app start (not per screen): the recipe left part way through, so the app can open its
 * checklist with Keep cooking on it (task 17). The checklist gives the context; it never jumps into a step.
 */
class RecipesStartup(private val progress: CookingProgressStore, private val lookup: RecipeLookup) {
    private val lock = Mutex()
    private var done = false

    /**
     * The id of the recipe to reopen, the first time this is called in this app start; null after that,
     * or when nothing was left past its first step, or that recipe (or step) is gone.
     */
    suspend fun recipeToResume(): String? = lock.withLock {
        if (done) return@withLock null
        val saved = progress.getProgress()
        val step = saved?.stepIndex ?: 0
        val recipe = saved?.takeIf { step >= 1 }
            ?.let { runCatching { lookup.recipes(listOf(it.recipeId)).firstOrNull() }.getOrNull() }
        // Only now: cancelled part way (the screen went away), the next try asks again.
        done = true
        // The same rule as the checklist's Keep cooking button, so the reopened checklist always offers it.
        recipe?.takeIf { step in 1..it.steps.lastIndex }?.id
    }
}
