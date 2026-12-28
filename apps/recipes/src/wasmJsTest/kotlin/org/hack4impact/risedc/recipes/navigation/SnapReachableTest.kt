package org.hack4impact.risedc.recipes.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.di.keyApiModule
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.network.RiseApp
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.core.data.snap.SnapResult
import org.hack4impact.risedc.core.ui.camera.CapturedPhoto
import org.hack4impact.risedc.core.ui.theme.RiseTheme
import org.hack4impact.risedc.recipes.RecipesApp
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.recipe
import org.hack4impact.risedc.recipes.library.libraryScreen
import org.hack4impact.risedc.recipes.recipesModule
import org.hack4impact.risedc.recipes.snap.GeneratedRecipes
import org.hack4impact.risedc.recipes.snap.SnapAccess
import org.hack4impact.risedc.recipes.snap.SnapViewModel
import org.hack4impact.risedc.recipes.snap.snapScreen
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import kotlin.test.AfterTest
import kotlin.test.Test

private const val CARD = "Create Recipe"
private const val CAMERA = "Take a photo"

/** Milliseconds: Android's default fade between screens. */
private const val FADE = 700
private val PHONE = 400.dp
private val TABLET = 1000.dp

/** Taps to Snap & Cook, and away from it and back, in the real nav graph. The browser has no camera, so it's faked. */
@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // small helpers, and one function per screen width: a browser test runs only one UI test
class SnapReachableTest {
    private val saved = MapSettings()
    private lateinit var snapScreen: SnapViewModel

    /** The first photo gives two recipes; the day's limit is used up after that. */
    private class OnePhotoSnap(override val isAvailable: Boolean) : SnapAndCook {
        private var photos = 0

        override suspend fun recipesFrom(photo: ByteArray): SnapResult = if (photos++ > 0) {
            SnapResult.LimitReached
        } else {
            SnapResult.Recipes(
                listOf("one", "two").map {
                    recipe(it).copy(source = RecipeSource.GENERATED, status = RecipeStatus.PENDING)
                },
            )
        }
    }

    private object FakePhoto : CapturedPhoto {
        override suspend fun read() = byteArrayOf(1)

        override suspend fun discard() = Unit
    }

    private fun start(available: Boolean = true, camera: Boolean = true) {
        initKoin(
            dataModule,
            keyApiModule(RiseApp.RECIPES, debugBuild = true),
            recipesModule(debugBuild = false, useKeyApi = false),
            module {
                single<Settings> { saved }
                single<SnapAndCook> { OnePhotoSnap(available) }
                single { SnapAccess(get(), camera) }
                viewModel { SnapViewModel(get(), get(), get(), get(), camera).also { snapScreen = it } }
            },
        )
    }

    @AfterTest
    fun stop() = stopKoin()

    private fun ComposeUiTest.show(width: Dp = PHONE) = setContent {
        Box(Modifier.requiredSize(width, 760.dp)) { RecipesApp() }
    }

    private fun tab(name: String) =
        hasContentDescription(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private suspend fun ComposeUiTest.tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        onNode(matcher).performClick()
    }

    private suspend fun ComposeUiTest.openFromHome(card: String) {
        val matcher = hasText(card) and hasClickAction()
        waitFor(matcher)
        onNode(matcher).performScrollTo().performClick()
    }

    /** On Snap, with the first photo's two recipes showing. */
    private suspend fun ComposeUiTest.openSnapWithRecipes() {
        openFromHome(CARD)
        waitFor(hasText("Take Photo"))
        snapScreen.onPhoto(FakePhoto)
        waitFor(hasText("Meal one"))
    }

    private suspend fun ComposeUiTest.onRecipesList() = waitFor(hasText("Recipes") and !hasClickAction())

    private fun nothingLeadsToSnap(available: Boolean, camera: Boolean, width: Dp) = runComposeUiTest {
        start(available, camera)
        show(width)
        waitFor(hasText("Groceries"))
        onNodeWithText(CARD).assertDoesNotExist()

        // Each way of making the bar: Groceries, then Recipes.
        openFromHome("Groceries")
        waitFor(tab("Groceries"))
        onNode(tab(CAMERA)).assertDoesNotExist()
        tap(tab("Recipes"))
        onRecipesList()
        waitFor(tab("Recipes"))
        onNode(tab(CAMERA)).assertDoesNotExist()
    }

    @Test
    fun withoutSnapAndCookNothingLeadsToItOnAPhone() =
        nothingLeadsToSnap(available = false, camera = true, width = PHONE)

    @Test
    fun withoutSnapAndCookNothingLeadsToItOnATablet() =
        nothingLeadsToSnap(available = false, camera = true, width = TABLET)

    @Test
    fun withoutACameraNothingLeadsToSnapOnAPhone() = nothingLeadsToSnap(available = true, camera = false, width = PHONE)

    @Test
    fun withoutACameraNothingLeadsToSnapOnATablet() =
        nothingLeadsToSnap(available = true, camera = false, width = TABLET)

    private fun turnedOffTheCardAndTheCameraStay(width: Dp) = runComposeUiTest {
        start()
        KoinPlatform.getKoin().get<RecipePreferencesStore>().setSnapAndCook(false)
        show(width)
        openFromHome(CARD)
        waitFor(hasText("Snap & Cook is turned off. You can turn it on in Settings."))
        waitFor(tab(CAMERA))
    }

    @Test
    fun turnedOffInSettingsTheCardAndTheCameraStayOnAPhone() = turnedOffTheCardAndTheCameraStay(PHONE)

    @Test
    fun turnedOffInSettingsTheCardAndTheCameraStayOnATablet() = turnedOffTheCardAndTheCameraStay(TABLET)

    @Test
    fun tabsKeepUnsavedRecipesAndTheCameraGoesBackToThem() = runComposeUiTest {
        start()
        show()
        openSnapWithRecipes()

        for (away in listOf("Recipes", "Groceries")) {
            tap(tab(away))
            if (away == "Recipes") onRecipesList() else waitFor(hasText("Edit List"))
            tap(tab(CAMERA))
            waitFor(hasText("Meal one"))
            waitFor(hasText("Meal two"))
        }

        // From one tab to the other, and Back.
        tap(tab("Recipes"))
        onRecipesList()
        tap(tab("Groceries"))
        waitFor(hasText("Edit List"))
        tap(hasText("Back") or hasContentDescription("Back"))
        waitFor(hasText("Meal one"))
    }

    @Test
    fun goToRecipesKeepsTheEarlierRecipes() = runComposeUiTest {
        start()
        show()
        openSnapWithRecipes()
        snapScreen.onPhoto(FakePhoto)
        waitFor(hasText("No more photos today."))
        tap(hasText("Go to Recipes"))
        onRecipesList()
        tap(tab(CAMERA))
        waitFor(hasText("Meal one"))
    }

    /** Snap and the Recipes list with Android's fade between screens: the browser's own nav graph has none. */
    private fun ComposeUiTest.showFading() = setContent {
        val nav = rememberNavController()
        RiseTheme {
            Box(Modifier.requiredSize(PHONE, 760.dp)) {
                NavHost(
                    navController = nav,
                    startDestination = RecipesRoute.Home,
                    enterTransition = { fadeIn(tween(FADE)) },
                    exitTransition = { fadeOut(tween(FADE)) },
                ) {
                    composable<RecipesRoute.Home> {
                        Box(Modifier.verticalScroll(rememberScrollState())) {
                            Button(onClick = { nav.navigate(RecipesRoute.Snap) }) { Text(CARD) }
                        }
                    }
                    snapScreen(nav)
                    libraryScreen(nav)
                }
            }
        }
    }

    /** The browser has no camera to open, so opening it shows as the camera error. */
    @Test
    fun aTapWhileSnapFadesOutDoesntOpenTheCamera() = runComposeUiTest {
        start()
        showFading()
        openSnapWithRecipes()
        waitFor(hasText("Take Another Photo"))

        mainClock.autoAdvance = false
        onNode(tab("Recipes")).performClick()
        mainClock.advanceTimeBy(FADE / 2L)
        onNodeWithText("Take Another Photo").performClick()
        mainClock.autoAdvance = true
        onRecipesList()
        tap(tab(CAMERA))
        waitFor(hasText("Meal one"))
    }

    @Test
    fun aTabFromTheLastErrorKeepsTheEarlierRecipes() = runComposeUiTest {
        start()
        show()
        openSnapWithRecipes()
        snapScreen.onPhoto(FakePhoto)
        waitFor(hasText("No more photos today."))
        tap(tab("Recipes"))
        onRecipesList()
        tap(tab(CAMERA))
        waitFor(hasText("Meal one"))
    }

    @Test
    fun withNothingToLoseATabClosesSnap() = runComposeUiTest {
        start()
        show()
        openFromHome(CARD)
        waitFor(hasText("Take Photo"))
        tap(tab("Recipes"))
        onRecipesList()
        tap(hasText("Back") or hasContentDescription("Back"))
        waitFor(hasText(CARD) and hasClickAction())

        // Recipes that are saved already aren't lost either.
        openSnapWithRecipes()
        KoinPlatform.getKoin().get<GeneratedRecipes>().run { listOf("one", "two").forEach(::markSaved) }
        tap(tab("Groceries"))
        waitFor(hasText("Edit List"))
        tap(hasText("Back") or hasContentDescription("Back"))
        waitFor(hasText(CARD) and hasClickAction())
    }
}
