package org.hack4impact.risedc.transit.trip

import com.russhwolf.settings.MapSettings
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
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.PlacePhoto
import org.hack4impact.risedc.core.data.transit.PlacePosition
import org.hack4impact.risedc.core.data.transit.PlaceSearch
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.PlaceSuggestion
import org.hack4impact.risedc.core.data.transit.TripCheckpoint
import org.hack4impact.risedc.core.data.transit.TripCheckpointStore
import org.hack4impact.risedc.core.data.transit.TripPlanResult
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.TripPlanner
import org.hack4impact.risedc.core.data.transit.TripStore
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.transit.navigation.TransitRoute
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class PlanTripViewModelTest {
    // Public places only.
    private val easternMarket = Place("eastern-market", "Eastern Market", 38.8865549, -76.9965077)
    private val freedomPlaza = LocationResult.Success(38.89618, -77.03081, accuracyMeters = 10.0, timestampMillis = 0)
    private val trip = Trip(
        id = "planned",
        name = "Eastern Market",
        steps = listOf(TripStep.Walk(Maneuver.DEPART, 1, end = LatLng(38.8865549, -76.9965077))),
        source = TripSource.AD_HOC,
    )
    private val settings = MapSettings()
    private val trips = TripStore(settings, RiseJson)
    private val checkpoints = TripCheckpointStore(settings, RiseJson)

    private class FixedLocation(val result: LocationResult) : LocationProvider {
        override fun locationUpdates() = emptyFlow<LocationResult>()
        override suspend fun currentLocation() = result
    }

    private class RecordingPlanner(val answer: TripPlanResult) : TripPlanner {
        val origins = mutableListOf<LatLng>()
        override suspend fun plan(origin: LatLng, place: Place): TripPlanResult {
            origins += origin
            return answer
        }
    }

    @BeforeTest
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun viewModel(
        planner: TripPlanner = RecordingPlanner(TripPlanResult.Planned(trip)),
        location: LocationResult = freedomPlaza,
        placeId: String? = easternMarket.id,
        unsaved: Place? = null,
        search: PlaceSearch? = null,
    ) = PlanTripViewModel(
        placeId,
        PlaceSource(PlaceStore(settings, RiseJson), listOf(easternMarket)),
        FixedLocation(location),
        planner,
        trips,
        checkpoints,
        unsaved,
        search = search,
        store = PlaceStore(settings, RiseJson),
        now = { 1_000L },
    )

    /** The state once planning is over: the store and planner may finish on another dispatcher. */
    private suspend fun PlanTripViewModel.settled(): PlanState = state.first { it != PlanState.Planning }

    @Test
    fun aPlannedTripIsSavedAndReady() = runTest {
        val planner = RecordingPlanner(TripPlanResult.Planned(trip))
        val vm = viewModel(planner)
        assertEquals(PlanState.Asking, vm.settled())
        vm.plan()
        assertEquals(PlanState.Ready("planned"), vm.settled())
        assertEquals(trip, trips.get("planned"))
        assertEquals(listOf(LatLng(38.89618, -77.03081)), planner.origins)
    }

    @Test
    fun eachPlannerFailureHasItsMessage() = runTest {
        val cases = mapOf(
            Reason.NoRoute to PlanProblem.NoRoute,
            Reason.NoNetwork to PlanProblem.NoNetwork,
            Reason.NoKey to PlanProblem.CantPlan,
            Reason.BadResponse to PlanProblem.CantPlan,
            Reason.CantFollow to PlanProblem.CantFollow,
        )
        for ((reason, problem) in cases) {
            val vm = viewModel(RecordingPlanner(TripPlanResult.Unavailable(reason)))
            vm.plan()
            assertEquals(PlanState.Failed(problem), vm.settled(), "$reason")
        }
        assertNull(trips.get("planned"))
    }

    @Test
    fun noLocationMeansNoPlan() = runTest {
        val cases = mapOf(
            LocationResult.PermissionDenied to PlanProblem.NoLocation,
            LocationResult.ApproximateOnly to PlanProblem.NoLocation,
            LocationResult.Unavailable(LocationResult.Unavailable.Reason.TimedOut) to PlanProblem.NoFix,
        )
        for ((location, problem) in cases) {
            val planner = RecordingPlanner(TripPlanResult.Planned(trip))
            val vm = viewModel(planner, location)
            vm.plan()
            assertEquals(PlanState.Failed(problem), vm.settled(), "$location")
            assertEquals(emptyList(), planner.origins)
        }
        val denied = viewModel()
        denied.locationDenied()
        assertEquals(PlanState.Failed(PlanProblem.NoLocation), denied.settled())
    }

    @Test
    fun anUnknownPlaceIsNotPlanned() = runTest {
        val vm = viewModel(placeId = "gone")
        vm.plan()
        assertEquals(PlanState.Failed(PlanProblem.NoPlace), vm.settled())
    }

    @Test
    fun aPlannerBugSaysItCantPlanInsteadOfCrashing() = runTest {
        val vm = viewModel(planner = { _, _ -> error("bug") })
        vm.plan()
        assertEquals(PlanState.Failed(PlanProblem.CantPlan), vm.settled())
    }

    @Test
    fun tryingAgainAfterAFailurePlansAgain() = runTest {
        var answer: TripPlanResult = TripPlanResult.Unavailable(Reason.NoNetwork)
        val vm = viewModel(planner = { _, _ -> answer })
        vm.plan()
        assertEquals(PlanState.Failed(PlanProblem.NoNetwork), vm.settled())
        answer = TripPlanResult.Planned(trip)
        vm.plan()
        assertEquals(PlanState.Ready("planned"), vm.settled())
    }

    @Test
    fun startPlansOnlyFromTheFirstState() = runTest {
        // After a rotation the screen opens again and calls start(): a failed plan stays failed until Try again.
        val planner = RecordingPlanner(TripPlanResult.Unavailable(Reason.NoNetwork))
        val vm = viewModel(planner)
        vm.start()
        assertEquals(PlanState.Failed(PlanProblem.NoNetwork), vm.settled())
        vm.start()
        assertEquals(1, planner.origins.size)
    }

    @Test
    fun aTripThatCantBeOpenedSaysSo() = runTest {
        val vm = viewModel()
        vm.couldNotOpen()
        assertEquals(PlanState.Failed(PlanProblem.CantPlan), vm.settled())
    }

    @Test
    fun aTripKeepGoingCanResumeIsKept() = runTest {
        val inProgress = trip.copy(id = "in-progress")
        trips.save(inProgress)
        checkpoints.save(TripCheckpoint("in-progress", 1, Phase.WALK))
        val vm = viewModel()
        vm.plan()
        assertEquals(PlanState.Ready("planned"), vm.settled())
        assertEquals(inProgress, trips.get("in-progress"))
    }

    @Test
    fun aPlacePickedFromSearchAndNotSavedIsPlanned() = runTest {
        // Address search opens a place that isn't in the place list until staff save it.
        val stamp = Place("picked", "Stamp Student Union", 38.9881, -76.9447)
        val planner = RecordingPlanner(TripPlanResult.Planned(trip))
        val vm = viewModel(planner, placeId = stamp.id, unsaved = stamp)
        vm.plan()
        assertEquals(PlanState.Ready("planned"), vm.settled())
    }

    private class Positions(val answer: PlacePosition) : PlaceSearch {
        override suspend fun suggest(text: String, session: String): List<PlaceSuggestion>? = null

        override suspend fun place(suggestion: PlaceSuggestion, session: String, newId: String): Place? = null

        override suspend fun photo(googlePlaceId: String): PlacePhoto? = null

        override suspend fun position(googlePlaceId: String): PlacePosition = answer
    }

    @Test
    fun anUnsavedPickKeepsItsGoogleIdAndPhotoOnTheTrip() = runTest {
        val picked = Place(
            "picked",
            "Eastern Market",
            38.8865,
            -76.9965,
            PhotoRef("place-photos/p.jpg"),
            googlePlaceId = "gid",
            positionFetchedAtMillis = 1_000L,
        )
        // Through the route, as Start sends it.
        val carried = TransitRoute.TripOverview.to(picked, saved = false).unsaved
        val vm = viewModel(placeId = picked.id, unsaved = carried, search = Positions(PlacePosition.Unreachable))
        vm.plan()
        assertEquals(PlanState.Ready("planned"), vm.settled())
        val trip = trips.get("planned")
        assertEquals("gid", trip?.googlePlaceId)
        assertEquals(PhotoRef("place-photos/p.jpg"), trip?.coverPhoto)
    }

    @Test
    fun aPlaceGoogleNoLongerKnowsCantBeFound() = runTest {
        val gone = Place("g", "Gone", 38.9, -77.0, googlePlaceId = "old", positionFetchedAtMillis = 1_000L)
        val vm = viewModel(placeId = gone.id, unsaved = gone, search = Positions(PlacePosition.Gone))
        vm.plan()
        assertEquals(PlanState.Failed(PlanProblem.NoPlace), vm.settled())
    }
}
