package org.hack4impact.risedc.transit.home

import com.russhwolf.settings.MapSettings
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.CachedRoutePlanner
import org.hack4impact.risedc.core.data.transit.PhotoCredit
import org.hack4impact.risedc.core.data.transit.PlacePhoto
import org.hack4impact.risedc.core.data.transit.PlacePosition
import org.hack4impact.risedc.core.data.transit.PlaceSearch
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.PlaceSuggestion
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason
import org.hack4impact.risedc.transit.photos.PlacePhotoStore
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
private val castle = PlaceSuggestion("castle", "Smithsonian Castle", "Jefferson Dr SW, Washington, DC, USA")

private const val NOW = 1_000_000L

class HomeViewModelTest {
    // Public places only (task 19): never anyone's home.
    private val unionStation = Place("union", "Union Station", 38.8977, -77.0063)
    private val library = Place("library", "MLK Library", 38.8988, -77.0249)
    private val metroCenter = LocationResult.Success(38.8983, -77.0281, accuracyMeters = 10.0, timestampMillis = 0)

    private val store = PlaceStore(MapSettings(), RiseJson)

    private class FixedLocation(var result: LocationResult) : LocationProvider {
        var calls = 0

        /** When set, lookups wait for it, so a test can act while the position is still being found. */
        var gate: CompletableDeferred<Unit>? = null

        override fun locationUpdates() = emptyFlow<LocationResult>()

        override suspend fun currentLocation(): LocationResult {
            calls++
            gate?.await()
            return result
        }
    }

    private class CountingPlanner(var answer: RouteSummaryResult = RouteSummaryResult.Ready(26, 6759)) : RoutePlanner {
        var calls = 0

        /** When set, calls wait for it, so a test can leave the sheet mid-request. */
        var gate: CompletableDeferred<Unit>? = null
        var cancelled = false

        override suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult {
            calls++
            try {
                gate?.await()
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            }
            return answer
        }
    }

    @BeforeTest
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMainDispatcher() = Dispatchers.resetMain()

    private suspend fun home(
        bundled: List<Place> = listOf(unionStation),
        location: LocationProvider = FixedLocation(metroCenter),
        routes: RoutePlanner = CountingPlanner(),
        search: PlaceSearch? = FakeSearch(),
        photos: PlacePhotoStore = FakePhotos(),
    ): HomeViewModel {
        var n = 0
        val vm = HomeViewModel(
            PlaceSource(store, bundled),
            store,
            location,
            routes,
            newId = { "typed-${++n}" },
            search = search,
            findAddresses = true,
            photos = photos,
            now = { NOW },
        )
        vm.state.first { !it.loading }
        return vm
    }

    @Test
    fun starterPlacesListBeforeSavedOnes() = runTest {
        store.save(library)
        val state = home().state.value
        assertEquals(listOf(unionStation, library), state.places)
        assertEquals(2, state.placeCount)
    }

    @Test
    fun withNoPlacesTheListIsEmptyAndKnowsThereAreNone() = runTest {
        val state = home(bundled = emptyList()).state.value
        assertTrue(state.places.isEmpty())
        assertEquals(0, state.placeCount)
    }

    @Test
    fun searchFiltersByNameIgnoringCaseAndSpaces() = runTest {
        store.save(library)
        val vm = home()
        vm.setQuery("  union ")
        assertEquals(listOf(unionStation), vm.state.first { it.query == "  union " }.places)
    }

    @Test
    fun aSearchWithNoMatchesStillCountsEveryPlace() = runTest {
        val vm = home()
        vm.setQuery("zoo")
        val state = vm.state.first { it.query == "zoo" }
        assertTrue(state.places.isEmpty())
        assertEquals(1, state.placeCount)
    }

    @Test
    fun pickingAPlaceAfterLocatingShowsItsSummaryAndAllowsStart() = runTest {
        val vm = home()
        vm.locate()
        vm.select(unionStation)
        val state = vm.state.first { it.route is RouteState.Ready }
        assertEquals(RouteText("26 min (4.2 mi)", "26 minutes, 4.2 miles"), (state.route as RouteState.Ready).text)
        assertTrue(state.canStart)
    }

    @Test
    fun locatingAfterPickingStillPlansTheTripOnce() = runTest {
        val location = FixedLocation(metroCenter).apply { gate = CompletableDeferred() }
        val planner = CountingPlanner()
        val vm = home(location = location, routes = planner)
        vm.locate()
        vm.select(unionStation)
        assertFalse(vm.state.value.canStart)
        location.gate!!.complete(Unit)
        assertTrue(vm.state.first { it.route is RouteState.Ready }.canStart)
        assertEquals(1, planner.calls)
    }

    @Test
    fun onePlannerCallPerSelectionAndNoneWhenReselectedWithinFiveMinutes() = runTest {
        val planner = CountingPlanner()
        val vm = home(routes = CachedRoutePlanner(planner))
        vm.locate()
        vm.select(unionStation)
        vm.state.first { it.route is RouteState.Ready }
        assertEquals(1, planner.calls)

        vm.select(null)
        assertEquals(RouteState.Idle, vm.state.first { it.selected == null }.route)
        vm.select(unionStation)
        vm.state.first { it.selected == unionStation && it.route is RouteState.Ready }
        assertEquals(1, planner.calls)
    }

    @Test
    fun theListMakesNoPlannerCalls() = runTest {
        val planner = CountingPlanner()
        val vm = home(routes = planner)
        vm.locate()
        vm.setQuery("union")
        vm.state.first { it.query == "union" }
        assertEquals(0, planner.calls)
    }

    @Test
    fun theLocationIsLookedUpOnceEvenIfAskedTwiceWhileLooking() = runTest {
        val location = FixedLocation(metroCenter).apply { gate = CompletableDeferred() }
        val vm = home(location = location)
        vm.locate()
        vm.locate()
        location.gate!!.complete(Unit)
        vm.state.first { it.location is LocationState.Found }
        vm.locate()
        assertEquals(1, location.calls)
    }

    @Test
    fun withoutLocationStartStaysOffAndNothingIsPlanned() = runTest {
        val planner = CountingPlanner()
        val vm = home(location = FixedLocation(LocationResult.PermissionDenied), routes = planner)
        vm.locate()
        vm.select(unionStation)
        val state = vm.state.first { it.location == LocationState.Off && it.selected == unionStation }
        assertFalse(state.canStart)
        assertEquals(0, planner.calls)
    }

    @Test
    fun approximateLocationCountsAsOff() = runTest {
        val vm = home(location = FixedLocation(LocationResult.ApproximateOnly))
        vm.locate()
        assertEquals(LocationState.Off, vm.state.first { it.location !is LocationState.Locating }.location)
    }

    @Test
    fun denyingThePromptTurnsLocationOff() = runTest {
        val vm = home()
        vm.locationDenied()
        assertEquals(LocationState.Off, vm.state.first { it.location == LocationState.Off }.location)
    }

    @Test
    fun plannerAnswersBecomeTheSummaryStates() = runTest {
        val cases = listOf(
            RouteSummaryResult.NoRoute to RouteState.CantPlan,
            RouteSummaryResult.OutsideServiceArea to RouteState.CantPlan,
            RouteSummaryResult.Unavailable(Reason.Offline) to RouteState.Unavailable,
        )
        for ((answer, expected) in cases) {
            val vm = home(routes = CountingPlanner(answer))
            vm.locate()
            vm.select(unionStation)
            val state = vm.state.first { it.route == expected }
            assertFalse(state.canStart, "$answer")
        }
    }

    @Test
    fun tryAgainAsksAgainAfterAFailure() = runTest {
        val planner = CountingPlanner(RouteSummaryResult.Unavailable(Reason.Timeout))
        val vm = home(routes = planner)
        vm.locate()
        vm.select(unionStation)
        vm.state.first { it.route == RouteState.Unavailable }
        planner.answer = RouteSummaryResult.Ready(12, 2000)
        vm.retryRoute()
        vm.state.first { it.route is RouteState.Ready }
        assertEquals(2, planner.calls)
    }

    @Test
    fun goingBackMidRequestDropsTheAnswer() = runTest {
        val planner = CountingPlanner().apply { gate = CompletableDeferred() }
        val vm = home(routes = planner)
        vm.locate()
        vm.select(unionStation)
        vm.state.first { it.route == RouteState.Loading }
        vm.select(null)
        assertTrue(planner.cancelled, "leaving the sheet cancels the request")
        planner.gate!!.complete(Unit)
        // A later change forces a fresh state, so this can't pass on a stale value.
        vm.setQuery("x")
        val state = vm.state.first { it.query == "x" }
        assertNull(state.selected)
        assertEquals(RouteState.Idle, state.route)
    }

    @Test
    fun aSlowAnswerForAnotherPlaceNeverShows() = runTest {
        val planner = CountingPlanner().apply { gate = CompletableDeferred() }
        val vm = home(bundled = listOf(unionStation, library), routes = planner)
        vm.locate()
        vm.select(unionStation)
        vm.state.first { it.route == RouteState.Loading }
        planner.gate = null
        planner.answer = RouteSummaryResult.Ready(5, 800)
        vm.select(library)
        val state = vm.state.first { it.selected == library && it.route is RouteState.Ready }
        assertEquals("5 min (0.5 mi)", (state.route as RouteState.Ready).text.shown)
    }

    @Test
    fun aPlannerThatThrowsShowsCantCheckInsteadOfCrashing() = runTest {
        val vm = home(routes = RoutePlanner { _, _ -> error("bug in a planner") })
        vm.locate()
        vm.select(unionStation)
        val state = vm.state.first { it.route != RouteState.Idle && it.route != RouteState.Loading }
        assertEquals(RouteState.Unavailable, state.route)
        assertFalse(state.canStart)
    }

    @Test
    fun aBuildWithNoKeyAsksForStaffInsteadOfOfferingTryAgain() = runTest {
        val vm = home(routes = CountingPlanner(RouteSummaryResult.Unavailable(Reason.NoKey)))
        vm.locate()
        vm.select(unionStation)
        assertEquals(RouteState.CantPlan, vm.state.first { it.route == RouteState.CantPlan }.route)
    }

    @Test
    fun locationThatIsUnavailableCountsAsOff() = runTest {
        val vm = home(location = FixedLocation(LocationResult.Unavailable(LocationResult.Unavailable.Reason.NoFix)))
        vm.locate()
        assertEquals(LocationState.Off, vm.state.first { it.location !is LocationState.Locating }.location)
    }

    @Test
    fun aBlankAddressOpensNothing() = runTest {
        val vm = home()
        vm.setQuery("   ")
        vm.searchAddress()
        vm.setQuery("x")
        assertNull(vm.state.first { it.query == "x" }.selected)
    }

    /** Answers any text with the Smithsonian Castle; records what it was asked. */
    private class FakeSearch(var fail: Boolean = false) : PlaceSearch {
        val asked = mutableListOf<Pair<String, String>>()

        /** When set, picks wait for it, so a test can act while one is loading. */
        var gate: CompletableDeferred<Unit>? = null
        val picked = mutableListOf<String>()
        val sessions = mutableListOf<String>()

        override suspend fun suggest(text: String, session: String): List<PlaceSuggestion>? {
            asked += text to session
            return if (fail) null else listOf(castle)
        }

        override suspend fun place(suggestion: PlaceSuggestion, session: String, newId: String): Place? {
            sessions += session
            picked += suggestion.id
            gate?.await()
            return if (fail) null else Place(newId, suggestion.name, 38.8888, -77.026, googlePlaceId = suggestion.id)
        }

        val photosAsked = mutableListOf<String>()

        override suspend fun position(googlePlaceId: String): PlacePosition = PlacePosition.Unreachable

        override suspend fun photo(googlePlaceId: String): PlacePhoto? {
            photosAsked += googlePlaceId
            return PlacePhoto(byteArrayOf(1), listOf(PhotoCredit("A Photographer", null)))
        }
    }

    /** Keeps nothing; records what was deleted. */
    private class FakePhotos : PlacePhotoStore {
        override val canKeep = true
        val deleted = mutableListOf<PhotoRef>()

        override suspend fun keep(picked: PlatformFile): PhotoRef? = null

        override suspend fun bytes(ref: PhotoRef): ByteArray? = null

        override suspend fun delete(ref: PhotoRef) {
            deleted += ref
        }

        override suspend fun keepOnly(used: Set<PhotoRef>) = Unit
    }

    @Test
    fun aSearchedPlaceShowsGooglesPhotoUnlessItHasItsOwn() = runTest {
        val search = FakeSearch()
        val vm = home(search = search)
        vm.setQuery("Smithsonian Castle")
        vm.state.first { it.addresses is AddressSearch.Found }
        vm.pickAddress(castle)
        assertEquals("A Photographer", vm.state.first { it.googlePhoto != null }.googlePhoto?.credits?.single()?.name)
        assertEquals(listOf("castle"), search.photosAsked)

        // A saved place with a staff photo never asks Google.
        val own = Place("own", "Own photo", 38.9, -77.0, PhotoRef("place-photos/own.jpg"), googlePlaceId = "g")
        vm.select(own)
        assertNull(vm.state.first { it.selected == own }.googlePhoto)
        assertEquals(listOf("castle"), search.photosAsked)
    }

    @Test
    fun removingAPhotoOrItsPlaceDeletesTheFile() = runTest {
        val photos = FakePhotos()
        val vm = home(photos = photos)
        val ref = PhotoRef("place-photos/a.jpg")
        val place = Place("saved", "Saved place", 38.9, -77.0, ref)
        store.save(place)
        vm.select(place)
        vm.removePhoto()
        assertNull(vm.state.first { it.selected?.photo == null }.selected?.photo)
        assertNull(store.get("saved")?.photo)
        assertEquals(listOf(ref), photos.deleted)

        val other = PhotoRef("place-photos/b.jpg")
        store.save(place.copy(photo = other))
        vm.remove(place.copy(photo = other))
        vm.state.first { it.selected == null }
        assertEquals(listOf(ref, other), photos.deleted)
    }

    @Test
    fun anUnsavedPlacesPhotoIsDeletedWhenLeftUnsaved() = runTest {
        val photos = FakePhotos()
        val vm = home(photos = photos)
        val ref = PhotoRef("place-photos/c.jpg")
        vm.select(Place("unsaved", "Not saved", 38.9, -77.0, ref))
        vm.select(null)
        vm.state.first { it.selected == null }
        assertEquals(listOf(ref), photos.deleted)
    }

    @Test
    fun typingAnAddressShowsGooglesMatchesAfterAPause() = runTest {
        val search = FakeSearch()
        val vm = home(search = search)
        vm.setQuery("Sm")
        vm.setQuery("Smithsonian")
        vm.setQuery("Smithsonian Castle")
        val found = vm.state.first { it.addresses is AddressSearch.Found }.addresses
        assertEquals(AddressSearch.Found(listOf(castle)), found)
        // One call, for the text once typing paused.
        assertEquals(listOf("Smithsonian Castle"), search.asked.map { it.first })
    }

    @Test
    fun pickingAMatchOpensItWithItsRealPositionAndStartsANewSession() = runTest {
        val search = FakeSearch()
        val vm = home(search = search)
        vm.setQuery("Smithsonian Castle")
        vm.state.first { it.addresses is AddressSearch.Found }
        vm.pickAddress(castle)
        val picked = vm.state.first { it.selected != null }.selected!!
        val expected =
            Place(
                picked.id,
                "Smithsonian Castle",
                38.8888,
                -77.026,
                googlePlaceId = "castle",
                positionFetchedAtMillis = NOW,
            )
        assertEquals(expected, picked)
        assertEquals(search.asked.single().second, search.sessions.single())

        vm.select(null)
        vm.setQuery("Union")
        vm.state.first { it.query == "Union" && it.addresses is AddressSearch.Found }
        assertTrue(search.asked.last().second != search.sessions.single())
    }

    @Test
    fun aFailedSearchOrNoKeySaysSoInsteadOfGuessing() = runTest {
        val failing = home(search = FakeSearch(fail = true))
        failing.setQuery("Smithsonian Castle")
        assertEquals(AddressSearch.Failed, failing.state.first { it.addresses == AddressSearch.Failed }.addresses)
        assertNull(failing.state.value.selected)

        val noKey = home(search = null)
        noKey.setQuery("Smithsonian Castle")
        noKey.searchAddress()
        assertEquals(
            AddressSearch.Unavailable,
            noKey.state.first {
                it.addresses == AddressSearch.Unavailable
            }.addresses,
        )
        assertNull(noKey.state.value.selected)
    }

    @Test
    fun aTypedAddressIsUnsavedUntilSavedThenRemovedAfterConfirming() = runTest {
        val vm = home()
        vm.setQuery("Smithsonian Castle")
        vm.searchAddress()
        val typed = vm.state.first { it.selected != null }.selected!!
        assertEquals("Smithsonian Castle", typed.name)
        assertEquals(PlaceKind.Unsaved, vm.state.value.selectedKind)

        vm.save(typed)
        assertEquals(PlaceKind.Saved, vm.state.first { it.selectedKind == PlaceKind.Saved }.selectedKind)
        assertEquals(typed, store.get(typed.id))

        vm.askToRemove(true)
        assertTrue(vm.state.first { it.confirmingRemove }.confirmingRemove)
        vm.remove(typed)
        // Back to the list: the sheet must not offer Start for a place that's gone.
        val state = vm.state.first { it.selected == null }
        assertFalse(state.confirmingRemove)
        assertNull(store.get(typed.id))
    }

    @Test
    fun starterPlacesCannotBeRemoved() = runTest {
        // A stored copy with the starter place's id: remove() must leave the store alone, not delete it.
        store.save(unionStation)
        val vm = home()
        vm.select(unionStation)
        assertEquals(PlaceKind.Bundled, vm.state.first { it.selected == unionStation }.selectedKind)
        vm.remove(unionStation)
        assertEquals(unionStation, store.get(unionStation.id))
    }

    @Test
    fun pickingAnotherPlaceCancelsTheRemoveQuestion() = runTest {
        store.save(library)
        val vm = home()
        vm.select(library)
        vm.askToRemove(true)
        vm.state.first { it.confirmingRemove }
        vm.select(unionStation)
        assertFalse(vm.state.first { it.selected == unionStation }.confirmingRemove)
    }

    @Test
    fun theMapGetsThePositionOnceFound() = runTest {
        val vm = home()
        assertNull(vm.state.value.here)
        vm.locate()
        assertIs<LatLng>(vm.state.first { it.here != null }.here)
    }

    @Test
    fun openingAPlaceWhileAPickLoadsKeepsThatPlace() = runTest {
        val search = FakeSearch().apply { gate = CompletableDeferred() }
        val vm = home(search = search)
        vm.pickAddress(castle)
        vm.select(unionStation)
        search.gate?.complete(Unit)
        assertEquals(unionStation, vm.state.first { it.selected == unionStation }.selected)
        assertEquals(unionStation, vm.state.value.selected)
    }

    @Test
    fun tryAgainAfterAFailedPickOpensTheSameAddress() = runTest {
        val other = PlaceSuggestion("other", "Other place", null)
        val search = FakeSearch(fail = true)
        val vm = home(search = search)
        vm.setQuery("Smithsonian")
        vm.pickAddress(other)
        vm.state.first { it.addresses == AddressSearch.Failed }
        search.fail = false
        vm.searchAddress()
        assertEquals("Other place", vm.state.first { it.selected != null }.selected?.name)
        assertEquals(listOf("other", "other"), search.picked)
    }
}
