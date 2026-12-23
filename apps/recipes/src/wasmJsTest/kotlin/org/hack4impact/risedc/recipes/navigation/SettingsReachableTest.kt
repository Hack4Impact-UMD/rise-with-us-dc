package org.hack4impact.risedc.recipes.navigation

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.di.keyApiModule
import org.hack4impact.risedc.core.data.network.RiseApp
import org.hack4impact.risedc.recipes.RecipesApp
import org.hack4impact.risedc.recipes.recipesModule
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test

/** Taps from Home to Settings in the real nav graph, with the release build's bindings and with a debug build's. */
@OptIn(ExperimentalTestApi::class)
class SettingsReachableTest {
    private val saved = MapSettings()

    private fun start(debugBuild: Boolean) {
        initKoin(
            dataModule,
            keyApiModule(RiseApp.RECIPES, debugBuild = true),
            recipesModule(debugBuild, useKeyApi = false),
            module { single<Settings> { saved } },
        )
    }

    @AfterTest
    fun stop() = stopKoin()

    private suspend fun ComposeUiTest.openSettings() {
        setContent { RecipesApp() }
        waitFor(hasText("Settings"))
        onNodeWithText("Settings").performScrollTo().performClick()
        waitFor(hasText("Read steps aloud"))
    }

    @Test
    fun aReleaseBuildReachesSettingsAndOffersNoSnapAndCookSwitch() = runComposeUiTest {
        start(debugBuild = false)
        openSettings()
        onNodeWithText("Placeholder").assertDoesNotExist()
        onNode(isToggleable() and hasText("Read steps aloud")).assertIsOn().performClick()
        waitFor(isOff() and hasText("Read steps aloud"))

        waitFor(hasText("Snap & Cook") and hasText("Recipes from photos aren’t ready yet."))
        onNode(isToggleable() and hasText("Snap & Cook")).assertDoesNotExist()
    }

    @Test
    fun whereSnapAndCookIsAvailableItHasASwitch() = runComposeUiTest {
        start(debugBuild = true)
        openSettings()
        waitFor(isToggleable() and isOn() and hasText("Snap & Cook"))
    }
}
