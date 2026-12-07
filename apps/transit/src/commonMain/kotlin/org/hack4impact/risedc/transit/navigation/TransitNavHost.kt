package org.hack4impact.risedc.transit.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.hack4impact.risedc.core.ui.placeholder.PlaceholderScreen
import org.hack4impact.risedc.transit.dev.DevScreen
import org.hack4impact.risedc.transit.home.HomeActions
import org.hack4impact.risedc.transit.home.HomeScreen
import org.hack4impact.risedc.transit.home.HomeViewModel
import org.koin.compose.viewmodel.koinViewModel

// Sample arguments so the placeholder graph can be clicked through before real data exists.
private const val SAMPLE_TRIP_ID = "sample-trip"
private const val SAMPLE_PLACE_ID = "sample-place"

/**
 * The Transit nav graph. Home is real; the rest are placeholders until their screens land.
 *
 * @param staffMode see [org.hack4impact.risedc.transit.TransitApp].
 */
@Composable
fun TransitNavHost(staffMode: Boolean, navController: NavHostController = rememberNavController()) {
    val back: () -> Unit = { navController.popBackStack() }

    NavHost(navController = navController, startDestination = TransitRoute.Home) {
        composable<TransitRoute.Home> {
            val viewModel = koinViewModel<HomeViewModel>()
            val state by viewModel.state.collectAsStateWithLifecycle()
            HomeScreen(
                state = state,
                staffMode = staffMode,
                actions = HomeActions(
                    onQueryChange = viewModel::setQuery,
                    onSelect = viewModel::select,
                    onStart = { place -> navController.navigate(TransitRoute.TripOverview(placeId = place.id)) },
                    onLocate = viewModel::locate,
                    onLocationDenied = viewModel::locationDenied,
                    onRetryRoute = viewModel::retryRoute,
                    onSearchAddress = viewModel::searchAddress,
                    onSave = viewModel::save,
                    onAskToRemove = viewModel::askToRemove,
                    onRemove = viewModel::remove,
                    onOpenStaff = { navController.navigate(TransitRoute.StaffHome) },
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
            val tripId = route.tripId ?: SAMPLE_TRIP_ID
            PlaceholderScreen(
                title = "Trip Overview (trip=${route.tripId}, place=${route.placeId})",
                onBack = back,
                links = listOf("Start trip" to { navController.navigate(TransitRoute.TripStep(tripId, index = 0)) }),
            )
        }
        composable<TransitRoute.TripStep> { entry ->
            val route = entry.toRoute<TransitRoute.TripStep>()
            PlaceholderScreen(
                title = "Step ${route.index} (walk | wait | ride)",
                onBack = back,
                links = listOf(
                    "Next step" to { navController.navigate(TransitRoute.TripStep(route.tripId, route.index + 1)) },
                    "Arrive" to { navController.navigate(TransitRoute.YouMadeIt(route.tripId)) },
                ),
            )
        }
        composable<TransitRoute.YouMadeIt> {
            PlaceholderScreen(
                title = "You Made It",
                links = listOf("Done" to { navController.popBackStack<TransitRoute.Home>(inclusive = false) }),
            )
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
            DevScreen(onBack = back)
        }
    }
}
