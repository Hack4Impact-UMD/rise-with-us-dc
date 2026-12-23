package org.hack4impact.risedc.transit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.di.keyApiModule
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.network.RiseApp
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RoutesPlannerFactory
import org.hack4impact.risedc.core.data.transit.TransitArrivals
import org.hack4impact.risedc.core.data.transit.TripPlanner
import org.hack4impact.risedc.core.data.transit.TripStore
import org.hack4impact.risedc.core.ui.theme.RiseTheme
import org.hack4impact.risedc.transit.dev.DevRoutePlanner
import org.hack4impact.risedc.transit.dev.DevTripPlanner
import org.hack4impact.risedc.transit.home.HomeViewModel
import org.hack4impact.risedc.transit.navigation.TransitNavHost
import org.hack4impact.risedc.transit.photos.PlacePhotoStore
import org.hack4impact.risedc.transit.photos.placePhotoStore
import org.hack4impact.risedc.transit.settings.EditPlaceViewModel
import org.hack4impact.risedc.transit.trip.PlanTripViewModel
import org.hack4impact.risedc.transit.trip.TripSession
import org.hack4impact.risedc.transit.trip.forStep
import org.koin.compose.koinInject
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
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
    val startup = koinInject<TransitStartup>()
    var ready by remember { mutableStateOf(startup.done) }
    // Once per app start, however often this screen is recreated, and before Home (a moment: it's all local), so
    // an expired "Keep going" never shows and nothing made on Home can be cleaned up by mistake.
    LaunchedEffect(Unit) {
        startup.runOnce()
        ready = true
    }
    RiseTheme {
        if (ready) TransitNavHost(staffMode = staffMode)
    }
}

/**
 * Transit-only bindings (ViewModels, repositories). Register them here.
 *
 * @param debugBuild binds the Dev page's route switcher (debug builds only open the Dev page).
 */
@OptIn(ExperimentalUuidApi::class)
fun transitModule(debugBuild: Boolean) = module {
    single { PlaceSource(get()) }
    single<PlacePhotoStore> { placePhotoStore() }
    single { TransitStartup(get(), get(), get(), get()) }
    // One Transitous planner behind both: Home's summary plans the trip, and Start reuses it. Only the Dev page
    // changes the mode, and only debug builds can open it.
    single { DevRoutePlanner(get<RoutesPlannerFactory>().planner()) }
    single<RoutePlanner> { if (debugBuild) get<DevRoutePlanner>() else get<RoutesPlannerFactory>().planner() }
    single<TripPlanner> {
        val planner = get<RoutesPlannerFactory>().tripPlanner()
        if (debugBuild) DevTripPlanner(planner, get<DevRoutePlanner>().mode) else planner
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
            // Adding places isn't restricted: everyone can search addresses.
            findAddresses = true,
            photos = get(),
            photoInUse = photoInUse(get(), get()),
        )
    }
    viewModel { (placeId: String?) ->
        EditPlaceViewModel(
            placeId = placeId,
            store = get(),
            newId = { Uuid.random().toString() },
            search = get<RoutesPlannerFactory>().placeSearch(),
            photos = get(),
            photoInUse = photoInUse(get(), get()),
        )
    }
    single {
        val trips = get<TripStore>()
        TripSession(get(), get(), get<TransitArrivals>()::forStep, forget = { trips.delete(it.id) })
    }
}

/** True while a trip (cover or landmark) or a saved place still shows the photo, so it isn't deleted under it. */
private fun photoInUse(trips: TripStore, places: PlaceStore): suspend (PhotoRef) -> Boolean = { ref ->
    trips.observeAll().first().any { trip ->
        trip.coverPhoto == ref || trip.steps.any { (it as? TripStep.Walk)?.photo == ref }
    } ||
        places.observeAll().first().any { it.photo == ref }
}

/**
 * @param debugBuild see [transitModule]; pass the same value as [TransitApp]'s staffMode.
 * @param debugToken debug builds only: an App Check debug token for the dev key API. Without one, no live arrivals.
 */
fun initTransitKoin(debugBuild: Boolean = false, debugToken: String = "", config: KoinAppDeclaration = {}) = initKoin(
    dataModule,
    keyApiModule(RiseApp.TRANSIT, debugBuild, debugToken),
    transitModule(debugBuild),
    config = config,
)
