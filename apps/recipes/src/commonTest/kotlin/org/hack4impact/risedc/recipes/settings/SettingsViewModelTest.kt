package org.hack4impact.risedc.recipes.settings

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.core.data.snap.SnapResult
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import org.hack4impact.risedc.recipes.snap.SnapAccess
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsViewModelTest : MainDispatcherTest() {
    private class FakeSnap(override val isAvailable: Boolean) : SnapAndCook {
        override suspend fun recipesFrom(photo: ByteArray) = SnapResult.BadPhoto
    }

    private val settings = MapSettings()

    /** A new store each time, as after a relaunch. */
    private fun store() = RecipePreferencesStore(settings, RiseJson)

    private fun viewModel(
        snapAvailable: Boolean = true,
        camera: Boolean = true,
        store: RecipePreferencesStore = store(),
    ) = SettingsViewModel(store, SnapAccess(FakeSnap(snapAvailable), camera)).clearedAfterTest()

    @Test
    fun bothSettingsStartOnAndSurviveARelaunch() = runTest {
        val vm = viewModel()
        val on = SettingsState(readStepsAloud = true, snapAndCook = SnapSetting.Switch(on = true))
        assertEquals(on, vm.state.first { it != null })

        vm.setReadStepsAloud(false)
        vm.setSnapAndCook(false)
        val off = SettingsState(readStepsAloud = false, snapAndCook = SnapSetting.Switch(on = false))
        vm.state.first { it == off }
        assertEquals(off, viewModel().state.first { it != null })
    }

    @Test
    fun whereSnapAndCookIsntReadyItSaysSoWithNothingToSwitch() =
        nothingToSwitch(snapAvailable = false, camera = true, shown = SnapSetting.NotReady)

    @Test
    fun whereSnapAndCookIsntReadyItSaysSoWithoutACameraToo() =
        nothingToSwitch(snapAvailable = false, camera = false, shown = SnapSetting.NotReady)

    @Test
    fun withoutACameraSnapAndCookIsHidden() =
        nothingToSwitch(snapAvailable = true, camera = false, shown = SnapSetting.Hidden)

    private fun nothingToSwitch(snapAvailable: Boolean, camera: Boolean, shown: SnapSetting) = runTest {
        val store = store()
        store.setSnapAndCook(false)
        val vm = viewModel(snapAvailable, camera, store)
        assertEquals(SettingsState(readStepsAloud = true, snapAndCook = shown), vm.state.first { it != null })

        vm.setSnapAndCook(true)
        vm.setReadStepsAloud(false) // saved after it, so the first would have landed by now
        vm.state.first { it?.readStepsAloud == false }
        assertFalse(store.getPreferences().snapAndCook)
    }

    @Test
    fun aSwitchTappedJustBeforeBackIsStillSaved() = runTest {
        val store = store()
        val vm = viewModel(store = store)
        vm.state.first { it != null }
        vm.setReadStepsAloud(false)
        resetMainDispatcher() // clears the ViewModel
        assertFalse(store.getPreferences().readStepsAloud)
        assertTrue(store.getPreferences().snapAndCook)
    }
}
