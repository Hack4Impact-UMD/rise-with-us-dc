package org.hack4impact.risedc.transit.home

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.CachedRoutePlanner
import org.hack4impact.risedc.core.data.transit.LatLng
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    // Public places only (task 19): never anyone's home.
    private val unionStation = Place("union", "Union Station", 38.8977, -77.0063)
    private val library = Place("library", "MLK Library", 38.8988, -77.0249)
    private val metroCenter = LocationResult.Success(38.8983, -77.0281, accuracyMeters = 10.0, timestampMillis = 0)

    private val store = PlaceStore(MapSettings(), RiseJson)

    private class FixedLocation(var result: LocationResult) : LocationProvider {
        var calls = 0

        override suspend fun currentLocation(): LocationResult {
            calls++
            return result
        }
    }

    private class CountingPlanner(var answer: RouteSummaryResult = RouteSummaryResult.Ready(26, 6759)) : RoutePlanner {
        var calls = 0

        /** When set, calls wait for it, so a test can leave the sheet mid-request. */
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult {
            calls++
            gate?.await()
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
    ): HomeViewModel {
        var n = 0
        val vm = HomeViewModel(PlaceSource(store, bundled), store, location, routes, newId = { "typed-${++n}" })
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
    fun locatingAfterPickingStillPlansTheTrip() = runTest {
        val vm = home()
        vm.select(unionStation)
        assertFalse(vm.state.value.canStart)
        vm.locate()
        assertTrue(vm.state.first { it.route is RouteState.Ready }.canStart)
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
    fun theLocationIsLookedUpOnce() = runTest {
        val location = FixedLocation(metroCenter)
        val vm = home(location = location)
        vm.locate()
        vm.locate()
        vm.state.first { it.location is LocationState.Found }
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
        planner.gate!!.complete(Unit)
        // A later change forces a fresh state, so this can't pass on a stale value.
        vm.setQuery("x")
        val state = vm.state.first { it.query == "x" }
        assertNull(state.selected)
        assertEquals(RouteState.Idle, state.route)
    }

    @Test
    fun aBlankAddressOpensNothing() = runTest {
        val vm = home()
        vm.setQuery("   ")
        vm.searchAddress()
        vm.setQuery("x")
        assertNull(vm.state.first { it.query == "x" }.selected)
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
        val state = vm.state.first { it.selectedKind == PlaceKind.Unsaved }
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
}
