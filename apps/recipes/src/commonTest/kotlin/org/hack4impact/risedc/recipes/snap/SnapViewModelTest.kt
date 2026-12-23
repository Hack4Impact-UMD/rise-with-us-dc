package org.hack4impact.risedc.recipes.snap

import androidx.lifecycle.ViewModelStore
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.core.data.recipes.publishedMeals
import org.hack4impact.risedc.core.data.snap.FailureReason
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.core.data.snap.SnapDebugLog
import org.hack4impact.risedc.core.data.snap.SnapResult
import org.hack4impact.risedc.core.ui.camera.CapturedPhoto
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.noBundledRecipes
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.recipe
import org.hack4impact.risedc.recipes.groceries.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Photos here are a few made-up bytes: the fake Snap & Cook never looks at them. */
class SnapViewModelTest : MainDispatcherTest() {
    private class FakeSnap(var available: Boolean = true) : SnapAndCook {
        override val isAvailable get() = available
        val sent = mutableListOf<ByteArray>()
        var next: SnapResult = SnapResult.BadPhoto

        /** While set, a request waits on it, so it can be backed out of. */
        var gate: CompletableDeferred<Unit>? = null
        var cancelled = 0

        override suspend fun recipesFrom(photo: ByteArray): SnapResult {
            sent += photo
            try {
                gate?.await()
            } catch (e: CancellationException) {
                cancelled++
                throw e
            }
            return next
        }
    }

    /** The camera's photo: [read] gives [bytes] (null: unreadable), waiting while [gate] is set so Back can cancel. */
    private class FakePhoto(private val bytes: ByteArray?) : CapturedPhoto {
        var gate: CompletableDeferred<Unit>? = null
        var reads = 0
        var discards = 0
        val discarded = CompletableDeferred<Unit>()
        var cancelled = 0

        override suspend fun read(): ByteArray? {
            reads++
            try {
                gate?.await()
            } catch (e: CancellationException) {
                cancelled++
                throw e
            }
            return bytes
        }

        override suspend fun discard() {
            discards++
            discarded.complete(Unit)
        }
    }

    /** Most tests only care about the bytes: the camera returns them, already readable. */
    private fun SnapViewModel.onPhoto(bytes: ByteArray) = onPhoto(FakePhoto(bytes))

    private val snap = FakeSnap()
    private val generated = GeneratedRecipes()
    private val store = RecipeStore(MapSettings(), RiseJson)
    private val settings = MapSettings()
    private val preferences = RecipePreferencesStore(settings, RiseJson)
    private val photo = byteArrayOf(1, 2, 3)
    private val otherPhoto = byteArrayOf(4, 5, 6)

    private fun snapRecipe(id: String) = recipe(id).copy(source = RecipeSource.GENERATED, status = RecipeStatus.PENDING)

    private fun recipes(vararg ids: String) = SnapResult.Recipes(ids.map { snapRecipe(it) })

    private fun loadingViewModel(hasCamera: Boolean = true) =
        SnapViewModel(snap, generated, store, preferences, hasCamera).clearedAfterTest()

    /** A ViewModel that has read the settings. */
    private suspend fun viewModel(hasCamera: Boolean = true) = loadingViewModel(hasCamera).loaded()

    private suspend fun SnapViewModel.loaded() = also { vm -> vm.state.first { it != SnapState.Loading } }

    /** A ViewModel showing the recipes [ids]. */
    private suspend fun showing(vararg ids: String) = viewModel().also {
        snap.next = recipes(*ids)
        it.onPhoto(photo)
        assertIs<SnapState.Results>(it.state.value)
    }

    private val everyFailure: List<Pair<SnapResult, SnapError>> =
        listOf(
            SnapResult.BadPhoto to SnapError.NoFood,
            SnapResult.TimedOut to SnapError.TooSlow,
            SnapResult.LimitReached to SnapError.DailyLimit,
        ) + FailureReason.entries.map { reason ->
            SnapResult.Failed(reason) to when (reason) {
                FailureReason.NOT_CONFIGURED -> SnapError.Off
                FailureReason.NETWORK -> SnapError.NoInternet
                FailureReason.SERVICE_UNAVAILABLE -> SnapError.Busy
                FailureReason.REQUEST -> SnapError.Broken
                FailureReason.RATE_LIMITED -> SnapError.TooMany
                FailureReason.INVALID_REPLY, FailureReason.BLOCKED -> SnapError.NoRecipe
            }
        }

    @Test
    fun everyResultMapsToItsErrorPhotoKeepingAndBack() = runTest {
        val keeps = setOf(SnapError.TooSlow, SnapError.NoInternet, SnapError.Busy)
        val final = setOf(SnapError.TooMany, SnapError.Broken, SnapError.DailyLimit, SnapError.Off)
        for ((result, error) in everyFailure) {
            val vm = viewModel()
            snap.next = result
            vm.onPhoto(photo)
            assertEquals(SnapState.Error(error), vm.state.value, "$result")
            assertEquals(error.keepsPhoto, error in keeps, "$error")
            assertEquals(error.isFinal, error in final, "$error")

            // Try Again resends the same photo only if it was kept.
            snap.sent.clear()
            vm.tryAgain()
            if (error in keeps) assertContentEquals(photo, snap.sent.single()) else assertTrue(snap.sent.isEmpty())

            if (error in final) {
                assertFalse(vm.back(), "$error leaves")
            } else {
                assertTrue(vm.back(), "$error stays")
                assertEquals(SnapState.Ready, vm.state.value)
                // The photo went with Back: nothing to try again.
                snap.sent.clear()
                vm.tryAgain()
                assertTrue(snap.sent.isEmpty())
            }
        }
    }

    @Test
    fun startsOffThenNoCameraThenReadyAndNeitherErrorCallsGemini() = runTest {
        snap.available = false
        assertEquals(SnapState.Error(SnapError.Off), viewModel(hasCamera = false).state.value)
        snap.available = true
        val noCamera = viewModel(hasCamera = false)
        assertEquals(SnapState.Error(SnapError.NoCamera), noCamera.state.value)
        assertEquals(SnapState.Ready, viewModel().state.value)

        noCamera.onPhoto(photo)
        noCamera.tryAgain()
        assertTrue(snap.sent.isEmpty())
    }

    @Test
    fun turnedOffInSettingsItSaysSoAndSendsNothing() = runTest {
        preferences.setSnapAndCook(false)
        val vm = viewModel()
        assertEquals(SnapState.Error(SnapError.TurnedOff), vm.state.first { it is SnapState.Error })
        vm.onPhoto(photo)
        assertTrue(snap.sent.isEmpty())
        assertFalse(vm.back()) // leaves

        preferences.setSnapAndCook(true)
        assertEquals(SnapState.Ready, viewModel().state.value)
    }

    @Test
    fun takePhotoDoesntShowUntilTheSettingIsKnown() = runTest {
        preferences.setSnapAndCook(false)
        // A cold start: nothing is in memory yet.
        val coldStart = RecipePreferencesStore(settings, RiseJson)
        val vm = SnapViewModel(snap, generated, store, coldStart, hasCamera = true).clearedAfterTest()
        val seen = mutableListOf(vm.state.value)
        vm.state.first { state -> (state is SnapState.Error).also { seen += state } }
        assertFalse(SnapState.Ready in seen, "$seen")
        assertEquals(SnapState.Error(SnapError.TurnedOff), seen.last())
        assertFalse(vm.back())
    }

    @Test
    fun aPhotoFromBeforeTheAppWasClosedWaitsForTheSetting() = runTest {
        for (turnedOn in listOf(true, false)) {
            preferences.setSnapAndCook(turnedOn)
            snap.sent.clear()
            snap.next = recipes("a")
            val coldStart = RecipePreferencesStore(settings, RiseJson)
            val vm = SnapViewModel(snap, generated, store, coldStart, hasCamera = true).clearedAfterTest()
            val captured = FakePhoto(photo)
            vm.onPhoto(captured)
            if (turnedOn) {
                vm.state.first { it is SnapState.Results }
                assertContentEquals(photo, snap.sent.single())
            } else {
                captured.discarded.await()
                assertEquals(SnapState.Error(SnapError.TurnedOff), vm.state.value)
                assertEquals(0, captured.reads)
                assertTrue(snap.sent.isEmpty())
            }
        }
    }

    @Test
    fun theSettingCantTurnOnABuildWithoutSnapAndCook() = runTest {
        snap.available = false
        preferences.setSnapAndCook(true)
        assertEquals(SnapState.Error(SnapError.Off), viewModel().state.value)
        preferences.setSnapAndCook(false)
        assertEquals(SnapState.Error(SnapError.Off), viewModel().state.value)
    }

    @Test
    fun finalErrorsIgnorePhotosAndBackLeaves() = runTest {
        snap.available = false
        val off = viewModel()
        off.onPhoto(photo)
        off.onCameraFailed()
        assertEquals(SnapState.Error(SnapError.Off), off.state.value)
        assertTrue(snap.sent.isEmpty())
        assertFalse(off.back())

        snap.available = true
        val limit = viewModel()
        snap.next = SnapResult.LimitReached
        limit.onPhoto(photo)
        limit.onPhoto(otherPhoto)
        assertEquals(1, snap.sent.size)
        assertFalse(limit.back())
    }

    @Test
    fun aFinalErrorAfterEarlierRecipesGoesBackToThem() = runTest {
        val vm = showing("a", "b")
        val first = vm.state.value
        snap.next = SnapResult.LimitReached
        vm.onPhoto(otherPhoto)
        assertEquals(SnapState.Error(SnapError.DailyLimit), vm.state.value)
        assertTrue(vm.back())
        assertEquals(first, vm.state.value)
        assertEquals(setOf("a", "b"), generated.entries.value.keys)
    }

    @Test
    fun debugBuildsShowWhatWentWrongAndReleaseBuildsDont() = runTest {
        val broken = object : SnapAndCook {
            override val isAvailable = true
            override suspend fun recipesFrom(photo: ByteArray): SnapResult = error("boom")
        }
        val log = SnapDebugLog()
        val debug = SnapViewModel(broken, generated, store, preferences, hasCamera = true, debugLog = log).loaded()
        debug.onPhoto(photo)
        val shown = assertIs<SnapState.Error>(debug.state.value)
        assertEquals(SnapError.Broken, shown.error)
        assertTrue("boom" in shown.details.orEmpty())

        val release = SnapViewModel(broken, generated, store, preferences, hasCamera = true).loaded()
        release.onPhoto(photo)
        assertEquals(SnapState.Error(SnapError.Broken), release.state.value)
    }

    @Test
    fun backFromReadyLeaves() = runTest {
        assertFalse(viewModel().back())
    }

    @Test
    fun aPhotoWhileWorkingIsIgnoredAndBackCancelsTheRequest() = runTest {
        val vm = viewModel()
        snap.gate = CompletableDeferred()
        vm.onPhoto(photo)
        assertEquals(SnapState.Working, vm.state.value)
        vm.onPhoto(otherPhoto)
        vm.tryAgain()
        assertEquals(1, snap.sent.size)

        assertTrue(vm.back())
        assertEquals(1, snap.cancelled)
        assertEquals(SnapState.Ready, vm.state.value)
    }

    @Test
    fun aSecondPhotoThatFailsOrIsBackedOutOfReturnsToThePreviousResults() = runTest {
        val vm = showing("a", "b")
        val first = vm.state.value

        snap.next = SnapResult.TimedOut
        vm.onPhoto(otherPhoto)
        assertEquals(SnapState.Error(SnapError.TooSlow), vm.state.value)
        assertTrue(vm.back())
        assertEquals(first, vm.state.value)

        snap.gate = CompletableDeferred()
        vm.onPhoto(otherPhoto)
        assertTrue(vm.back())
        assertEquals(first, vm.state.value)
        assertEquals(setOf("a", "b"), generated.entries.value.keys)
    }

    @Test
    fun theCameraFailingSaysSoAndBackReturns() = runTest {
        val vm = showing("a")
        vm.onCameraFailed()
        assertEquals(SnapState.Error(SnapError.CameraFailed), vm.state.value)
        assertTrue(vm.back())
        assertIs<SnapState.Results>(vm.state.value)

        val fresh = viewModel()
        fresh.onCameraFailed()
        snap.next = recipes("b")
        fresh.onPhoto(photo) // Try Again opened the camera, and this time it worked
        assertIs<SnapState.Results>(fresh.state.value)
    }

    @Test
    fun aCardResolvesTheMomentResultsShow() = runTest {
        val vm = viewModel()
        val lookup = store.lookup(noBundledRecipes).withGenerated(generated)
        // Recorded as each state is emitted, before anything else can run.
        val inHolder = mutableListOf<Recipe?>()
        val watching = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.state.collect { state ->
                if (state is SnapState.Results) state.recipes.forEach { inHolder += generated.get(it.id) }
            }
        }
        snap.next = recipes("a", "b")
        vm.onPhoto(photo)
        watching.cancel()
        assertEquals(listOf("a", "b"), inHolder.map { it?.id })
        assertEquals(listOf("a", "b"), lookup.recipes(listOf("a", "b")).map { it.id })
    }

    @Test
    fun aNewPhotoReplacesTheSessionsRecipesAndBackDropsThem() = runTest {
        generated.replace(emptySet(), listOf(snapRecipe("someone-elses")))
        val vm = showing("a", "b")
        snap.next = recipes("c")
        vm.onPhoto(otherPhoto)
        assertEquals(setOf("someone-elses", "c"), generated.entries.value.keys)

        assertTrue(vm.back())
        assertEquals(SnapState.Ready, vm.state.value)
        assertEquals(setOf("someone-elses"), generated.entries.value.keys)
    }

    @Test
    fun anOldScreenGoingAwayLeavesANewerSessionsRecipes() = runTest {
        val viewModels = ViewModelStore()
        viewModels.put("old", showing("old"))
        val newer = showing("new")
        assertEquals(setOf("old", "new"), generated.entries.value.keys)

        viewModels.clear()
        assertEquals(setOf("new"), generated.entries.value.keys)
        assertIs<SnapState.Results>(newer.state.value)
    }

    @Test
    fun finishingARecipeAsksOnceAndDontSaveWritesNothing() = runTest {
        val vm = showing("a", "b")
        generated.markFinished("a")
        val asking = assertIs<SnapState.AskSave>(vm.state.value)
        assertEquals("a", asking.recipe.id)
        assertEquals(listOf("a", "b"), asking.results.map { it.id })

        vm.dontSave()
        assertEquals(listOf("a", "b"), assertIs<SnapState.Results>(vm.state.value).recipes.map { it.id })
        generated.markFinished("a") // cooked again: not asked again this session
        assertIs<SnapState.Results>(vm.state.value)
        assertTrue(store.observeAll().first().isEmpty())

        // Back on the question is Don't Save.
        generated.markFinished("b")
        assertIs<SnapState.AskSave>(vm.state.value)
        assertTrue(vm.back())
        assertIs<SnapState.Results>(vm.state.value)
        assertTrue(store.observeAll().first().isEmpty())
    }

    @Test
    fun saveRecipeStoresItAsAFinishedGeneratedRecipe() = runTest {
        val vm = showing("a")
        generated.markFinished("a")
        vm.save()
        vm.state.first { it is SnapState.Results }

        val saved = assertNotNull(store.get("a"))
        assertEquals(RecipeSource.GENERATED, saved.source)
        assertEquals(RecipeStatus.PUBLISHED, saved.status)
        assertTrue(generated.entries.value.getValue("a").saved)
        // In Library and Meals to Make.
        assertTrue(store.publishedMeals(noBundledRecipes).observeMeals().first().any { it.id == "a" })

        // Back drops the session but not what was saved.
        assertTrue(vm.back())
        assertNull(generated.get("a"))
        assertNotNull(store.get("a"))
    }

    @Test
    fun workingShowsWhileThePhotoIsReadAndBackCancelsTheRead() = runTest {
        val vm = showing("a")
        val first = vm.state.value
        snap.sent.clear()
        val captured = FakePhoto(otherPhoto).apply { gate = CompletableDeferred() }

        vm.onPhoto(captured)
        assertEquals(SnapState.Working, vm.state.value)
        assertEquals(1, captured.reads)
        assertTrue(snap.sent.isEmpty())

        assertTrue(vm.back())
        assertEquals(1, captured.cancelled)
        assertEquals(first, vm.state.value)
        // Nothing reaches Gemini later, and the session's recipes are still there.
        captured.gate?.complete(Unit)
        assertTrue(snap.sent.isEmpty())
        assertEquals(setOf("a"), generated.entries.value.keys)
    }

    @Test
    fun aSecondPhotoWhileTheFirstIsReadIsDiscardedUnread() = runTest {
        val vm = viewModel()
        val first = FakePhoto(photo).apply { gate = CompletableDeferred() }
        vm.onPhoto(first)
        val second = FakePhoto(otherPhoto)
        vm.onPhoto(second)
        assertEquals(0, second.reads)
        assertEquals(1, second.discards)

        snap.next = recipes("a")
        first.gate?.complete(Unit)
        assertContentEquals(photo, snap.sent.single())
        assertIs<SnapState.Results>(vm.state.value)
    }

    @Test
    fun aPhotoThatCantBeReadIsACameraFailureAndNothingIsSent() = runTest {
        val vm = viewModel()
        vm.onPhoto(FakePhoto(null))
        assertEquals(SnapState.Error(SnapError.CameraFailed), vm.state.value)
        assertTrue(snap.sent.isEmpty())
        // Nothing was kept to try again with.
        vm.tryAgain()
        assertTrue(snap.sent.isEmpty())
    }

    @Test
    fun aPhotoOnAFinalErrorIsDiscardedUnread() = runTest {
        snap.available = false
        val off = viewModel()
        val captured = FakePhoto(photo)
        off.onPhoto(captured)
        assertEquals(0, captured.reads)
        assertEquals(1, captured.discards)
        assertEquals(SnapState.Error(SnapError.Off), off.state.value)
    }
}
