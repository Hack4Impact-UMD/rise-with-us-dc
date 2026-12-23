package org.hack4impact.risedc.recipes.snap

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.recipes.RecipeLookup

/**
 * One unsaved Snap & Cook recipe: [finished] once it has been cooked to the end (Finish), [saved] once the participant
 * chose Save Recipe.
 */
data class GeneratedEntry(val recipe: Recipe, val finished: Boolean = false, val saved: Boolean = false)

/**
 * The Snap & Cook recipes of the open Snap screens, held in memory only (decision D2: nothing is saved unless the
 * participant says yes). App-wide, so the recipe pages can load them by id through [withGenerated]. Nothing here
 * suspends, so a ViewModel can call it from `onCleared()`. Each Snap ViewModel adds and removes only its own ids.
 */
class GeneratedRecipes {
    private val _entries = MutableStateFlow<Map<String, GeneratedEntry>>(emptyMap())
    val entries: StateFlow<Map<String, GeneratedEntry>> = _entries.asStateFlow()

    /** True while there is a recipe that would be lost if Snap closed. */
    val hasUnsaved: Boolean get() = _entries.value.values.any { !it.saved }

    /** Removes the recipes with ids in [old] and adds [recipes], in one change. */
    fun replace(old: Set<String>, recipes: List<Recipe>) = _entries.update { current ->
        (current - old) + recipes.associate { it.id to GeneratedEntry(it) }
    }

    fun remove(ids: Set<String>) = _entries.update { it - ids }

    fun get(id: String): Recipe? = _entries.value[id]?.recipe

    /**
     * Finish on this recipe: it's finished, and its in-memory status is [RecipeStatus.PUBLISHED] ("finished once", so
     * the cook-with-staff banner goes). Ids this doesn't hold (bundled, handwritten, saved) are ignored.
     */
    fun markFinished(id: String) = change(id) {
        it.copy(finished = true, recipe = it.recipe.copy(status = RecipeStatus.PUBLISHED))
    }

    /** The participant saved this recipe. Ids this doesn't hold are ignored. */
    fun markSaved(id: String) = change(id) { it.copy(saved = true) }

    private fun change(id: String, transform: (GeneratedEntry) -> GeneratedEntry) = _entries.update { current ->
        current[id]?.let { current + (id to transform(it)) } ?: current
    }
}

/**
 * Ids in [generated] resolve there first (random UUIDs never clash with bundled or saved ids); the rest go to this
 * lookup. The order asked for is kept; unknown ids are skipped.
 */
fun RecipeLookup.withGenerated(generated: GeneratedRecipes) = RecipeLookup { ids ->
    // One look at the holder, before the lookup suspends: a recipe saved and dropped from it meanwhile isn't lost.
    val inMemory = ids.mapNotNull { id -> generated.get(id)?.let { id to it } }.toMap()
    val others = ids.filter { it !in inMemory }
    val rest = if (others.isEmpty()) emptyMap() else recipes(others).associateBy { it.id }
    ids.mapNotNull { inMemory[it] ?: rest[it] }
}
