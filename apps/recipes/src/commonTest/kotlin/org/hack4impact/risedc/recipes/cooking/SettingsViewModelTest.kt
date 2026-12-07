package org.hack4impact.risedc.recipes.cooking

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsViewModelTest : MainDispatcherTest() {
    @Test
    fun updatesAndPersistsAutoplayPreference() = runTest {
        val store = RecipePreferencesStore(MapSettings(), RiseJson)
        val vm = SettingsViewModel(store)

        val initial = vm.state.first { !it.loading }
        assertTrue(initial.autoplayAudio)

        vm.setAutoplayAudio(false)
        val disabled = vm.state.first { !it.autoplayAudio }
        assertFalse(disabled.autoplayAudio)
        assertFalse(store.getPreferences().autoplayAudio)
    }
}
