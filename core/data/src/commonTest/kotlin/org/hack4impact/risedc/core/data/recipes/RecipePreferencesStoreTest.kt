package org.hack4impact.risedc.core.data.recipes

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecipePreferencesStoreTest {
    private val settings = MapSettings()

    private fun newStore() = RecipePreferencesStore(settings, RiseJson)

    @Test
    fun autoplayDefaultsToTrue() = runTest {
        assertTrue(newStore().getPreferences().autoplayAudio)
        assertTrue(newStore().observePreferences().first().autoplayAudio)
    }

    @Test
    fun autoplayPreferenceSurvivesRelaunch() = runTest {
        newStore().setAutoplayAudio(false)
        assertFalse(newStore().getPreferences().autoplayAudio)

        newStore().setAutoplayAudio(true)
        assertTrue(newStore().getPreferences().autoplayAudio)
    }

    @Test
    fun corruptPreferencesFallBackToDefault() = runTest {
        settings.putString("recipe_preferences.v1", "not json")
        assertTrue(newStore().getPreferences().autoplayAudio)
    }
}
