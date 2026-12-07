package org.hack4impact.risedc.transit.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.transit.TripCheckpoint
import org.hack4impact.risedc.core.data.transit.TripCheckpointStore
import org.hack4impact.risedc.core.data.transit.TripStore
import org.hack4impact.risedc.core.ui.placeholder.PlaceholderScreen
import org.hack4impact.risedc.transit.dev.DevScreen
import org.hack4impact.risedc.transit.home.HomeActions
import org.hack4impact.risedc.transit.home.HomeScreen
import org.hack4impact.risedc.transit.home.HomeViewModel
import org.hack4impact.risedc.transit.home.PlaceKind
import org.hack4impact.risedc.transit.trip.PlanTripActions
import org.hack4impact.risedc.transit.trip.PlanTripScreen
import org.hack4impact.risedc.transit.trip.PlanTripViewModel
import org.hack4impact.risedc.transit.trip.TripHelpScreen
import org.hack4impact.risedc.transit.trip.TripSession
import org.hack4impact.risedc.transit.trip.TripStepScreen
import org.hack4impact.risedc.transit.trip.YouMadeItScreen
import org.hack4impact.risedc.transit.trip.load
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

// Sample arguments so the placeholder graph can be clicked through before real data exists.
private const val SAMPLE_TRIP_ID = "sample-trip"
private const val SAMPLE_PLACE_ID = "sample-place"

/**
 * The Transit nav graph. Home, planning a trip to a place, and the trip are real; the rest are placeholders
 * until their screens land.
 *
 * @param staffMode see [org.hack4impact.risedc.transit.TransitApp].
 */
@Composable
fun TransitNavHost(staffMode: Boolean, navController: NavHostController = rememberNavController()) {
    val back: () -> Unit = { navController.popBackStack() }
    val session = koinInject<TripSession>()
    val trips = koinInject<TripStore>()
    val scope = rememberCoroutineScope()

    // The app's own lifecycle (outside the NavHost): a trip only uses location while the app is visible.
    LifecycleStartEffect(session) {
        session.setInForeground(true)
        onStopOrDispose { session.setInForeground(false) }
    }

    // Follows the trip from [checkpoint] (if it still fits) and opens the step the session starts on.
    // [stillWanted] is checked once the trip is loaded: the person may have tapped Back to Home meanwhile.
    fun openTrip(
        tripId: String,
        checkpoint: TripCheckpoint?,
        stillWanted: () -> Boolean = { true },
        onMissing: () -> Unit = {},
    ) {
        scope.launch {
            val trip = trips.load(tripId) ?: return@launch onMissing()
            if (!stillWanted()) {
                // Left before it opened: a planned trip isn't kept for nothing.
                if (trip.source == TripSource.AD_HOC) trips.delete(trip.id)
                return@launch
            }
            session.start(trip, checkpoint)
            val index = session.active.value?.progress?.stepIndex ?: 0
            // Planning (TripOverview) is left behind, so leaving the trip goes back to Home, not to a new plan.
            navController.navigate(TransitRoute.TripStep(trip.id, index)) {
                popUpTo<TransitRoute.Home>()
                launchSingleTop = true
            }
        }
    }

    NavHost(navController = navController, startDestination = TransitRoute.Home) {
        composable<TransitRoute.Home> {
            val viewModel = koinViewModel<HomeViewModel>()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val checkpoints = koinInject<TripCheckpointStore>()
            var saved by remember { mutableStateOf(checkpoints.get()) }
            val keepGoing = saved?.let { checkpoint ->
                {
                    openTrip(checkpoint.tripId, checkpoint) {
                        checkpoints.clear()
                        saved = null
                    }
                }
            }
            HomeScreen(
                state = state,
                staffMode = staffMode,
                actions = HomeActions(
                    onQueryChange = viewModel::setQuery,
                    onSelect = viewModel::select,
                    onStart = { place ->
                        val saved = state.selectedKind != PlaceKind.Unsaved
                        navController.navigate(TransitRoute.TripOverview.to(place, saved))
                    },
                    onLocate = viewModel::locate,
                    onLocationDenied = viewModel::locationDenied,
                    onRetryRoute = viewModel::retryRoute,
                    onSearchAddress = viewModel::searchAddress,
                    onPickAddress = viewModel::pickAddress,
                    onAddPhoto = viewModel::addPhoto,
                    onRemovePhoto = viewModel::removePhoto,
                    onSave = viewModel::save,
                    onAskToRemove = viewModel::askToRemove,
                    onRemove = viewModel::remove,
                    onOpenStaff = { navController.navigate(TransitRoute.StaffHome) },
                    onKeepGoing = keepGoing,
                ),
            )
        }
        composable<TransitRoute.MyTrips> {
            PlaceholderScreen(
                title = "My Trips",
                links = listOf(
                    "Saved trip" to { navController.navigate(TransitRoute.TripOverview(tripId = SAMPLE_TRIP_ID)) },
                    "Places" to { navController.navigate(TransitRoute.Places) },
                    "Staff" to { navController.navigate(TransitRoute.StaffHome) },
                    "Dev" to { navController.navigate(TransitRoute.Dev) },
                ),
            )
        }
        composable<TransitRoute.Places> {
            PlaceholderScreen(
                title = "Places",
                onBack = back,
                links = listOf(
                    "Go to a place" to { navController.navigate(TransitRoute.TripOverview(placeId = SAMPLE_PLACE_ID)) },
                ),
            )
        }
        composable<TransitRoute.TripOverview> { entry ->
            val route = entry.toRoute<TransitRoute.TripOverview>()
            if (route.tripId != null) {
                // A saved trip (the spec's My Trips): no overview screen yet, so straight to its first step.
                PlaceholderScreen(
                    title = "Trip Overview (trip=${route.tripId})",
                    onBack = back,
                    links = listOf("Start trip" to { openTrip(route.tripId, checkpoint = null) }),
                )
            } else {
                val viewModel = koinViewModel<PlanTripViewModel> { parametersOf(route.placeId, route.unsaved) }
                val state by viewModel.state.collectAsStateWithLifecycle()
                PlanTripScreen(
                    state,
                    PlanTripActions(
                        onStart = viewModel::start,
                        onPlan = viewModel::plan,
                        onLocationDenied = viewModel::locationDenied,
                        onReady = { tripId ->
                            openTrip(
                                tripId,
                                checkpoint = null,
                                // Back to Home destroys this entry; only being in the background doesn't.
                                stillWanted = { entry.lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED) },
                                onMissing = viewModel::couldNotOpen,
                            )
                        },
                        onHome = { navController.popBackStack<TransitRoute.Home>(inclusive = false) },
                        onHelp = { navController.navigate(TransitRoute.TripHelp) },
                    ),
                )
            }
        }
        composable<TransitRoute.TripStep> { entry ->
            val route = entry.toRoute<TransitRoute.TripStep>()
            // Each step replaces the last, so there is never a previous step to go back to.
            TripStepScreen(
                index = route.index,
                onStepChanged = { index ->
                    navController.navigate(TransitRoute.TripStep(route.tripId, index)) {
                        popUpTo<TransitRoute.TripStep> { inclusive = true }
                    }
                },
                onArrived = {
                    navController.navigate(TransitRoute.YouMadeIt(route.tripId)) {
                        popUpTo<TransitRoute.TripStep> { inclusive = true }
                    }
                },
                onGone = { navController.popBackStack<TransitRoute.TripStep>(inclusive = true) },
                onHelp = { navController.navigate(TransitRoute.TripHelp) },
            )
        }
        composable<TransitRoute.TripHelp> {
            TripHelpScreen(onBack = back)
        }
        composable<TransitRoute.YouMadeIt> {
            YouMadeItScreen(onDone = { navController.popBackStack<TransitRoute.Home>(inclusive = false) })
        }

        composable<TransitRoute.StaffHome> {
            PlaceholderScreen(
                title = "Staff",
                onBack = back,
                links = listOf(
                    "Trip Builder" to { navController.navigate(TransitRoute.TripBuilder()) },
                    "Places" to { navController.navigate(TransitRoute.StaffPlaces) },
                    // Reached from the RISE logo on Home (debug builds); Settings can go here too.
                    "Dev" to { navController.navigate(TransitRoute.Dev) },
                ),
            )
        }
        composable<TransitRoute.TripBuilder> { entry ->
            val tripId = entry.toRoute<TransitRoute.TripBuilder>().tripId
            PlaceholderScreen(title = "Trip Builder (${tripId ?: "new"})", onBack = back)
        }
        composable<TransitRoute.StaffPlaces> {
            PlaceholderScreen(title = "Staff Places", onBack = back)
        }
        composable<TransitRoute.Dev> {
            DevScreen(onBack = back, onOpenTrip = { navController.navigate(TransitRoute.TripStep(it, index = 0)) })
        }
    }
}
