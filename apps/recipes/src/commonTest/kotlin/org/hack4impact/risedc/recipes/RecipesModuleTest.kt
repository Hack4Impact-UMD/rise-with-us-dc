package org.hack4impact.risedc.recipes

import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.di.keyApiModule
import org.hack4impact.risedc.core.data.network.RiseApp
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.recipes.snap.FakeSnapAndCook
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Release builds must keep the data layer's Snap & Cook, which stays off; only debug builds get the fake. */
class RecipesModuleTest {
    private val inMemory = module { single<Settings> { MapSettings() } }

    private fun snapAndCook(debugBuild: Boolean, useKeyApi: Boolean = false): SnapAndCook = koinApplication {
        modules(
            dataModule,
            inMemory,
            keyApiModule(RiseApp.RECIPES, debugBuild = true),
            recipesModule(debugBuild, useKeyApi),
        )
    }.koin.get()

    @Test
    fun releaseBuildsBindTheRealSnapAndCookStillSwitchedOff() {
        val snap = snapAndCook(debugBuild = false)
        assertFalse(snap is FakeSnapAndCook)
        assertFalse(snap.isAvailable)
    }

    @Test
    fun releaseBuildsIgnoreTheKeyApiSwitch() {
        val snap = snapAndCook(debugBuild = false, useKeyApi = true)
        assertFalse(snap is FakeSnapAndCook)
        assertFalse(snap.isAvailable)
    }

    @Test
    fun debugBuildsWithoutTheKeyApiBindTheFake() {
        assertIs<FakeSnapAndCook>(snapAndCook(debugBuild = true, useKeyApi = false))
    }

    @Test
    fun debugBuildsWithTheKeyApiBindTheRealSnapAndCook() {
        val snap = snapAndCook(debugBuild = true, useKeyApi = true)
        assertFalse(snap is FakeSnapAndCook)
        assertTrue(snap.isAvailable)
    }
}
