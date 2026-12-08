package org.hack4impact.risedc.recipes

import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.di.hasGeminiKey
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.recipes.snap.FakeSnapAndCook
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

/** Release builds must keep the data layer's Snap & Cook, which stays off; only debug builds get the fake. */
class RecipesModuleTest {
    private val inMemory = module { single<Settings> { MapSettings() } }

    private fun snapAndCook(debugBuild: Boolean, useGemini: Boolean = false): SnapAndCook =
        koinApplication { modules(dataModule, inMemory, recipesModule(debugBuild, useGemini)) }.koin.get()

    @Test
    fun releaseBuildsBindTheRealSnapAndCookStillSwitchedOff() {
        val snap = snapAndCook(debugBuild = false)
        assertFalse(snap is FakeSnapAndCook)
        assertFalse(snap.isAvailable)
    }

    @Test
    fun releaseBuildsIgnoreTheGeminiSwitch() {
        val snap = snapAndCook(debugBuild = false, useGemini = true)
        assertFalse(snap is FakeSnapAndCook)
        assertFalse(snap.isAvailable)
    }

    @Test
    fun debugBuildsWithoutGeminiBindTheFake() {
        assertIs<FakeSnapAndCook>(snapAndCook(debugBuild = true, useGemini = false))
    }

    @Test
    fun debugBuildsWithGeminiBindTheRealClientWithTheTestPolicy() {
        val snap = snapAndCook(debugBuild = true, useGemini = true)
        assertFalse(snap is FakeSnapAndCook)
        // Available only when this build has a key; the policy is set either way.
        assertEquals(hasGeminiKey, snap.isAvailable)
    }
}
