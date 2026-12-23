package org.hack4impact.risedc.transit.navigation

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.di.keyApiModule
import org.hack4impact.risedc.core.data.network.RiseApp
import org.hack4impact.risedc.transit.TransitApp
import org.hack4impact.risedc.transit.transitModule
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val WAIT = 10.seconds
private val POLL = 50.milliseconds

/** Taps from Home in the real nav graph, as a release build shows it (no Dev page) and as a debug build does. */
@OptIn(ExperimentalTestApi::class)
class SettingsReachableTest {
    private fun start(debugBuild: Boolean) {
        initKoin(
            dataModule,
            keyApiModule(RiseApp.TRANSIT, debugBuild = true),
            transitModule(debugBuild),
            module { single<Settings> { MapSettings() } },
        )
    }

    @AfterTest
    fun stop() = stopKoin()

    /**
     * Waits on the real clock, giving the browser its turn: resources and the stores load on it, and the test API's
     * own waitUntil would block it.
     */
    private suspend fun ComposeUiTest.waitFor(matcher: SemanticsMatcher) {
        val shown = withContext(Dispatchers.Default) {
            withTimeoutOrNull(WAIT) {
                while (onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) delay(POLL)
                true
            }
        }
        assertTrue(shown == true, "Never shown: ${matcher.description}")
    }

    @Test
    fun aReleaseBuildReachesPinnedLocationsAndAddLocation() = runComposeUiTest {
        start(debugBuild = false)
        setContent { TransitApp(showDevPage = false) }
        waitFor(hasContentDescription("RISE"))
        waitFor(hasScrollToNodeAction())
        // No way into the Dev page.
        onNodeWithContentDescription("Developer tools").assertDoesNotExist()

        onNode(hasScrollToNodeAction()).performScrollToKey("settings")
        waitFor(hasText("Settings"))
        onNodeWithText("Settings").performClick()
        waitFor(hasText("Pinned Locations"))
        onNodeWithText("Placeholder").assertDoesNotExist()

        waitFor(hasText("Add Location"))
        onNodeWithText("Add Location").performClick()
        waitFor(hasText("Location Title (required)"))
    }

    @Test
    fun aDebugBuildOpensTheDevPageFromTheLogo() = runComposeUiTest {
        start(debugBuild = true)
        setContent { TransitApp(showDevPage = true) }
        waitFor(hasContentDescription("Developer tools"))
        onNodeWithContentDescription("Developer tools").performClick()
        waitFor(hasText("Send Ping"))
    }
}
