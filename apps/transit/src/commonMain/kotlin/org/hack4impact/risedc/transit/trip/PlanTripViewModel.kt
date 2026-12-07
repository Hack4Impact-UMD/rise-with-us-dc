package org.hack4impact.risedc.transit.trip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.GooglePositions
import org.hack4impact.risedc.core.data.transit.PlaceSearch
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.TripCheckpointStore
import org.hack4impact.risedc.core.data.transit.TripPlanResult
import org.hack4impact.risedc.core.data.transit.TripPlanResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.TripPlanner
import org.hack4impact.risedc.core.data.transit.TripStore
import kotlin.time.Clock

/** Why a trip couldn't be planned, in the words the screen needs. */
enum class PlanProblem { NoPlace, NoLocation, NoFix, NoRoute, NoNetwork, CantPlan, CantFollow }

sealed interface PlanState {
    /** Waiting for the location permission to be settled. */
    data object Asking : PlanState

    /** Finding the position, then planning. */
    data object Planning : PlanState

    /** Planned and saved; open [tripId]. */
    data class Ready(val tripId: String) : PlanState

    data class Failed(val problem: PlanProblem) : PlanState
}

/**
 * Plans a trip to one place from where the person is, then saves it so the trip screens can open it. The
 * position is asked for once and sent only to the planner. The planned trip is saved until it ends; its first walk
 * names a street near the start, so TripSession deletes it then.
 */
class PlanTripViewModel(
    private val placeId: String?,
    private val places: PlaceSource,
    private val location: LocationProvider,
    private val planner: TripPlanner,
    private val trips: TripStore,
    private val checkpoints: TripCheckpointStore,
    /** A place picked from address search and not saved: it isn't in [places]. */
    private val unsaved: Place? = null,
    /** For places found by address search: their coordinates are fetched fresh (Google's 30-day limit). */
    private val search: PlaceSearch? = null,
    private val store: PlaceStore? = null,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ViewModel() {
    private val _state = MutableStateFlow<PlanState>(PlanState.Asking)
    val state: StateFlow<PlanState> = _state.asStateFlow()
    private var job: Job? = null

    /**
     * The screen opened with location allowed. Plans only the first time: after a rotation the screen opens
     * again, and a failed plan must wait for Try again rather than start a new call by itself.
     */
    fun start() {
        if (_state.value == PlanState.Asking) plan()
    }

    /** The planned trip couldn't be opened (it was deleted under us): say so instead of spinning. */
    fun couldNotOpen() {
        _state.value = PlanState.Failed(PlanProblem.CantPlan)
    }

    /** Location is allowed, or Try again: find the position and plan. Does nothing while planning or once done. */
    fun plan() {
        if (job?.isActive == true || _state.value is PlanState.Ready) return
        _state.value = PlanState.Planning
        job = viewModelScope.launch { _state.value = planNow() }
    }

    /** The person didn't allow location. */
    fun locationDenied() {
        job?.cancel()
        _state.value = PlanState.Failed(PlanProblem.NoLocation)
    }

    private suspend fun planNow(): PlanState {
        // The saved copy wins (it may have been renamed); an unsaved pick is planned as it was found.
        val saved = placeId?.let { places.get(it) } ?: unsaved ?: return PlanState.Failed(PlanProblem.NoPlace)
        // Google's coordinates are fetched fresh; old ones can't be used after 30 days.
        val fresh = if (store !=
            null
        ) {
            GooglePositions.fresh(saved, search, store, now())
        } else {
            GooglePositions.Fresh.Ready(saved)
        }
        val place = (fresh as? GooglePositions.Fresh.Ready)?.place
        val found = place?.let { location.currentLocation() }
        return when {
            fresh == GooglePositions.Fresh.Gone -> PlanState.Failed(PlanProblem.NoPlace)
            place == null -> PlanState.Failed(PlanProblem.NoNetwork)
            found is LocationResult.Success -> planFrom(LatLng(found.lat, found.lng), place)
            else -> PlanState.Failed(
                if (found is LocationResult.Unavailable) PlanProblem.NoFix else PlanProblem.NoLocation,
            )
        }
    }

    private suspend fun planFrom(origin: LatLng, place: Place): PlanState =
        when (val result = planner.planOrUnavailable(origin, place)) {
            is TripPlanResult.Planned -> {
                // A trip "Keep going" can still resume stays until that trip ends.
                // The place's staff photo is the trip's picture; a Google photo can't be kept, only its place id.
                val trip = result.trip.copy(coverPhoto = place.photo, googlePlaceId = place.googlePlaceId)
                trips.savePlanned(trip, keep = checkpoints.get()?.tripId)
                PlanState.Ready(result.trip.id)
            }
            is TripPlanResult.Unavailable -> PlanState.Failed(result.reason.toProblem())
        }
}

// The planners return every failure as a result; this is the last guard, so a bug there says it can't plan
// instead of closing the app.
@Suppress("TooGenericExceptionCaught")
private suspend fun TripPlanner.planOrUnavailable(origin: LatLng, place: Place): TripPlanResult = try {
    plan(origin, place)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    TripPlanResult.Unavailable(Reason.BadResponse)
}

private fun Reason.toProblem() = when (this) {
    Reason.NoRoute -> PlanProblem.NoRoute
    Reason.NoNetwork -> PlanProblem.NoNetwork
    Reason.NoKey, Reason.BadResponse -> PlanProblem.CantPlan
    Reason.CantFollow -> PlanProblem.CantFollow
}
