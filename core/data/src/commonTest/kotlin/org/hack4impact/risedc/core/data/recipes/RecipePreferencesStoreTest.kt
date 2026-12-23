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
    fun readStepsAloudDefaultsToTrue() = runTest {
        assertTrue(newStore().getPreferences().readStepsAloud)
        assertTrue(newStore().observePreferences().first().readStepsAloud)
    }

    @Test
    fun readStepsAloudSurvivesRelaunch() = runTest {
        newStore().setReadStepsAloud(false)
        assertFalse(newStore().getPreferences().readStepsAloud)

        newStore().setReadStepsAloud(true)
        assertTrue(newStore().getPreferences().readStepsAloud)
    }

    @Test
    fun snapAndCookSurvivesRelaunchAndLeavesReadAloudAlone() = runTest {
        assertTrue(newStore().getPreferences().snapAndCook)
        newStore().setReadStepsAloud(false)
        newStore().setSnapAndCook(false)
        assertFalse(newStore().getPreferences().snapAndCook)
        assertFalse(newStore().getPreferences().readStepsAloud)
    }

    @Test
    fun preferencesSavedBeforeTheSnapAndCookSettingStillLoad() = runTest {
        settings.putString("recipe_preferences.v1", """{"readStepsAloud":false}""")
        assertFalse(newStore().getPreferences().readStepsAloud)
        assertTrue(newStore().getPreferences().snapAndCook)
    }

    @Test
    fun corruptPreferencesFallBackToDefault() = runTest {
        settings.putString("recipe_preferences.v1", "not json")
        assertTrue(newStore().getPreferences().readStepsAloud)
    }
}
