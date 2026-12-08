package org.hack4impact.risedc.core.data.recipes

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CookingProgressStoreTest {
    private val settings = MapSettings()

    private fun newStore() = CookingProgressStore(settings, RiseJson)

    @Test
    fun startsEmptyWhenNothingSaved() = runTest {
        assertNull(newStore().getProgress())
        assertNull(newStore().observeProgress().first())
    }

    @Test
    fun savedProgressSurvivesRelaunchAndCanBeCleared() = runTest {
        val store = newStore()
        store.saveProgress(recipeId = "bundled-toast-jelly", stepIndex = 2, updatedAtMillis = 42L)

        val reloaded = newStore().getProgress()
        assertEquals("bundled-toast-jelly", reloaded?.recipeId)
        assertEquals(2, reloaded?.stepIndex)

        newStore().clearProgress()
        assertNull(newStore().getProgress())
    }

    @Test
    fun corruptProgressJsonFallsBackToNull() = runTest {
        settings.putString("cooking_progress.v1", "{not valid json")
        assertNull(newStore().getProgress())
    }

    @Test
    fun clearProgressIfClearsOnlyThatRecipesProgress() = runTest {
        val store = newStore()
        store.saveProgress(recipeId = "other", stepIndex = 1)
        store.clearProgressIf("gone")
        assertEquals("other", newStore().getProgress()?.recipeId)

        store.clearProgressIf("other")
        assertNull(store.getProgress())
        assertNull(newStore().getProgress())
    }
}
