package org.hack4impact.risedc.recipes.navigation

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.di.keyApiModule
import org.hack4impact.risedc.core.data.grocery.GroceryListStore
import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.network.RiseApp
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.recipes.RecipesApp
import org.hack4impact.risedc.recipes.recipesModule
import org.hack4impact.risedc.recipes.snap.SnapAccess
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val WAIT = 10.seconds
private val POLL = 50.milliseconds

private val Phone = Size(400f, 800f)
private val TabletPortrait = Size(800f, 1280f)
private val TabletLandscape = Size(1280f, 800f)

/** Groceries in the real nav graph: where the nav bar goes, and Keep Shopping after the app was closed in the store. */
@OptIn(ExperimentalTestApi::class)
class TabletAndKeepShoppingTest {
    private val saved = MapSettings()

    private fun start() {
        initKoin(
            dataModule,
            keyApiModule(RiseApp.RECIPES, debugBuild = true),
            recipesModule(debugBuild = true, useKeyApi = false),
            module {
                single<Settings> { saved }
                // With a camera, so all three tabs show.
                single { SnapAccess(get(), hasCamera = true) }
            },
        )
    }

    @AfterTest
    fun stop() = stopKoin()

    /** Waits on the real clock, giving the browser its turn (see [SettingsReachableTest]). */
    private suspend fun ComposeUiTest.waitFor(matcher: SemanticsMatcher, gone: Boolean = false) {
        val done = withContext(Dispatchers.Default) {
            withTimeoutOrNull(WAIT) {
                while (onAllNodes(matcher).fetchSemanticsNodes().isEmpty() != gone) delay(POLL)
                true
            }
        }
        assertTrue(done == true, "Never ${if (gone) "gone" else "shown"}: ${matcher.description}")
    }

    private suspend fun ComposeUiTest.openGroceries() {
        setContent { RecipesApp() }
        waitFor(hasText("Groceries"))
        onNodeWithText("Groceries").performScrollTo().performClick()
        waitFor(hasText("Meals to Make"))
        waitFor(hasText("Edit List"))
        waitFor(hasContentDescription("Take a photo"))
    }

    @Test
    fun onAPhoneTheNavBarIsAtTheBottom() = runSkikoComposeUiTest(Phone) {
        start()
        openGroceries()
        val camera = onNodeWithContentDescription("Take a photo").getBoundsInRoot()
        val cart = onNodeWithContentDescription("Groceries").getBoundsInRoot()
        assertTrue(camera.top == cart.top && camera.top > 700.dp, "$camera $cart")
        assertTrue(onNodeWithText("Edit List").getBoundsInRoot().bottom <= camera.top)
    }

    @Test
    fun onAnUprightTabletItIsARailOnTheLeft() = runSkikoComposeUiTest(TabletPortrait) { assertRail() }

    @Test
    fun onATabletOnItsSideItIsARailOnTheLeft() = runSkikoComposeUiTest(TabletLandscape) { assertRail() }

    private suspend fun ComposeUiTest.assertRail() {
        start()
        openGroceries()
        val camera = onNodeWithContentDescription("Take a photo").getBoundsInRoot()
        val cart = onNodeWithContentDescription("Groceries").getBoundsInRoot()
        assertTrue(camera.left == cart.left && cart.right < 100.dp && camera.bottom < cart.top, "$camera $cart")
        assertTrue(onNodeWithText("Edit List").getBoundsInRoot().left >= cart.right)
    }

    @Test
    fun aListLeftInTheStoreIsReopenedWithItsTicksUntilFinish() = runSkikoComposeUiTest(TabletLandscape) {
        // What the closed app left behind.
        val items = listOf(GroceryItem("Milk", "", gotIt = true), GroceryItem("Bread", ""))
        GroceryListStore(saved, RiseJson).save(GroceryList("list", items, createdAtMillis = 1))
        start()
        openGroceries()
        waitFor(hasText("Keep Shopping"))
        onNodeWithText("Keep Shopping").performClick()
        waitFor(isOn() and hasText("1 Milk"))

        // Back leaves it unfinished.
        onNodeWithContentDescription("Back").performClick()
        waitFor(hasText("Keep Shopping"))
        onNodeWithText("Keep Shopping").performClick()
        waitFor(hasText("Finish") and hasClickAction())
        onNodeWithText("Finish").performClick()
        waitFor(hasText("Use Last-Made List"))
        waitFor(hasText("Keep Shopping"), gone = true)
        waitFor(hasContentDescription("Groceries"))
    }
}
