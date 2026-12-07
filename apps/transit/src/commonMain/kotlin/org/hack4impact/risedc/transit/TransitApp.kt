package org.hack4impact.risedc.transit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.CachedRoutePlanner
import org.hack4impact.risedc.core.data.transit.FakeRoutePlanner
import org.hack4impact.risedc.core.data.transit.GooglePositions
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.RoutesPlannerFactory
import org.hack4impact.risedc.core.data.transit.TransitArrivals
import org.hack4impact.risedc.core.data.transit.TripPlanResult
import org.hack4impact.risedc.core.data.transit.TripPlanner
import org.hack4impact.risedc.core.data.transit.TripStore
import org.hack4impact.risedc.core.ui.theme.RiseTheme
import org.hack4impact.risedc.transit.dev.DevRoutePlanner
import org.hack4impact.risedc.transit.dev.DevTripPlanner
import org.hack4impact.risedc.transit.dev.PracticeTripPlanner
import org.hack4impact.risedc.transit.home.HomeViewModel
import org.hack4impact.risedc.transit.navigation.TransitNavHost
import org.hack4impact.risedc.transit.photos.PlacePhotoStore
import org.hack4impact.risedc.transit.photos.placePhotoStore
import org.hack4impact.risedc.transit.trip.PlanTripViewModel
import org.hack4impact.risedc.transit.trip.TripSession
import org.hack4impact.risedc.transit.trip.forStep
import org.koin.compose.koinInject
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Root composable for Android, iOS and web. Call [initTransitKoin] first.
 *
 * @param staffMode staff-only controls (address entry, saving places, Dev and Staff links). Entry points
 *   pass true for debug builds only, until there is a real staff gate.
 */
@Composable
fun TransitApp(staffMode: Boolean = false) {
    val places = koinInject<PlaceStore>()
    val factory = koinInject<RoutesPlannerFactory>()
    // Google's coordinates may be kept 30 days at most: on each launch, refresh saved places found by search.
    LaunchedEffect(Unit) {
        factory.placeSearch()?.let {
            GooglePositions.refreshSaved(places, it, Clock.System.now().toEpochMilliseconds())
        }
    }
    RiseTheme {
        TransitNavHost(staffMode = staffMode)
    }
}

/**
 * Transit-only bindings (ViewModels, repositories). Register them here.
 *
 * @param debugBuild binds the Dev page's route switcher, and sample trip times and the practice trip when the
 *   build has no Google Routes key. A release build without a key says it can't check or plan instead.
 */
@OptIn(ExperimentalUuidApi::class)
fun transitModule(debugBuild: Boolean) = module {
    single { PlaceSource(get()) }
    single<PlacePhotoStore> { placePhotoStore() }
    single {
        val noKey = if (debugBuild) FakeRoutePlanner() else RoutePlanner { _, _ -> Unavailable(Reason.NoKey) }
        // Only the Dev page changes its mode, and only debug builds can open the Dev page.
        DevRoutePlanner(CachedRoutePlanner(get<RoutesPlannerFactory>().planner(whenNoKey = noKey)))
    }
    single<RoutePlanner> { get<DevRoutePlanner>() }
    single<TripPlanner> {
        val noKey = if (debugBuild) {
            PracticeTripPlanner(newId = { Uuid.random().toString() })
        } else {
            TripPlanner { _, _ -> TripPlanResult.Unavailable(TripPlanResult.Unavailable.Reason.NoKey) }
        }
        DevTripPlanner(get<RoutesPlannerFactory>().tripPlanner(whenNoKey = noKey), get<DevRoutePlanner>().mode)
    }
    viewModel { (placeId: String?, unsaved: Place?) ->
        PlanTripViewModel(
            placeId = placeId,
            unsaved = unsaved,
            places = get(),
            location = get(),
            planner = get(),
            trips = get(),
            checkpoints = get(),
            search = get<RoutesPlannerFactory>().placeSearch(),
            store = get(),
        )
    }
    viewModel {
        HomeViewModel(
            places = get(),
            store = get(),
            location = get(),
            routes = get(),
            newId = { Uuid.random().toString() },
            search = get<RoutesPlannerFactory>().placeSearch(),
            // Address search is staff-only, and staff mode is on exactly when this is (initTransitKoin).
            findAddresses = debugBuild,
            photos = get(),
        )
    }
    single {
        val trips = get<TripStore>()
        val search = get<RoutesPlannerFactory>().placeSearch()
        TripSession(
            get(),
            get(),
            get<TransitArrivals>()::forStep,
            forget = { trips.delete(it.id) },
            googlePhoto = { id -> search?.photo(id) },
        )
    }
}

/** @param debugBuild see [transitModule]; pass the same value as [TransitApp]'s staffMode. */
fun initTransitKoin(debugBuild: Boolean = false, config: KoinAppDeclaration = {}) =
    initKoin(dataModule, transitModule(debugBuild), config = config)
