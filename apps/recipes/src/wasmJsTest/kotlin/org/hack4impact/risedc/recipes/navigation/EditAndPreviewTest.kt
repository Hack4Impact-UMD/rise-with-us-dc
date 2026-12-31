package org.hack4impact.risedc.recipes.navigation

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.di.keyApiModule
import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.model.RecipeStep
import org.hack4impact.risedc.core.data.network.RiseApp
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.recipes.RecipesApp
import org.hack4impact.risedc.recipes.recipesModule
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val WAIT = 10.seconds
private val POLL = 50.milliseconds

private val TabletLandscape = Size(1280f, 800f)

/** Edit and Preview from a recipe's three dots in Edit Cookbook, in the real nav graph on a tablet. */
@OptIn(ExperimentalTestApi::class)
class EditAndPreviewTest {
    private val saved = MapSettings()

    private fun start() {
        initKoin(
            dataModule,
            keyApiModule(RiseApp.RECIPES, debugBuild = true),
            recipesModule(debugBuild = false, useKeyApi = false),
            module { single<Settings> { saved } },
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

    private suspend fun ComposeUiTest.choose(option: String) {
        waitFor(hasContentDescription("Options for Test toast"))
        onNodeWithContentDescription("Options for Test toast").performClick()
        waitFor(hasText(option))
        onNodeWithText(option).performClick()
    }

    @Test
    fun aSavedRecipeIsPreviewedAndEdited() = runSkikoComposeUiTest(TabletLandscape) {
        RecipeStore(saved, RiseJson).save(
            Recipe(
                id = "custom",
                title = "Test toast",
                minutes = 5,
                servings = 1,
                ingredients = listOf(Ingredient("Bread", "", "R01")),
                steps = listOf(
                    RecipeStep("Toast the bread.", imageId = "STEP12", safety = listOf("HOT")),
                    RecipeStep("Eat it."),
                ),
                source = RecipeSource.COOKBOOK,
                status = RecipeStatus.PUBLISHED,
            ),
        )
        start()
        setContent { RecipesApp() }
        waitFor(hasText("Add Recipe"))
        onNodeWithText("Add Recipe").performScrollTo().performClick()

        // Both steps on one page.
        choose("Preview")
        waitFor(hasText("Toast the bread."))
        waitFor(hasText("Eat it."))
        onNodeWithContentDescription("Back").performClick()

        choose("Edit")
        waitFor(hasText("Edit Recipe"))
        waitFor(hasContentDescription("Recipe Title, required"))
        waitFor(hasText("Necessary Items"))
        waitFor(hasText("Add Instructions"))
        // Side by side on a tablet: the items start to the right of the title field.
        val title = onNodeWithContentDescription("Recipe Title, required").getBoundsInRoot()
        assertTrue(onNodeWithText("Necessary Items").getBoundsInRoot().left >= title.right)
        onNodeWithContentDescription("Recipe Title, required").performTextReplacement("Best toast")
        onNodeWithText("Add Instructions").performClick()
        waitFor(hasText("Save"))
        waitFor(hasText("Toast the bread."))
        waitFor(hasContentDescription("Remove Hot — be careful from Step 1"))
        onNodeWithContentDescription("Remove Hot — be careful from Step 1").performClick()
        waitFor(hasText("Hot — be careful"), gone = true)
        onNodeWithText("Save").performClick()

        waitFor(hasText("Current Recipes"))
        waitFor(hasText("Best toast"))
        waitFor(hasText("Test toast"), gone = true)
    }
}
