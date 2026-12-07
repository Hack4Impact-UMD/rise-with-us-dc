package org.hack4impact.risedc.transit

import androidx.compose.runtime.Composable
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.data.transit.CachedRoutePlanner
import org.hack4impact.risedc.core.data.transit.FakeRoutePlanner
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason
import org.hack4impact.risedc.core.data.transit.RoutesPlannerFactory
import org.hack4impact.risedc.core.data.transit.TransitArrivals
import org.hack4impact.risedc.core.ui.theme.RiseTheme
import org.hack4impact.risedc.transit.dev.DevRoutePlanner
import org.hack4impact.risedc.transit.home.HomeViewModel
import org.hack4impact.risedc.transit.navigation.TransitNavHost
import org.hack4impact.risedc.transit.trip.TripSession
import org.hack4impact.risedc.transit.trip.forStep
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
    RiseTheme {
        TransitNavHost(staffMode = staffMode)
    }
}

/**
 * Transit-only bindings (ViewModels, repositories). Register them here.
 *
 * @param debugBuild binds the Dev page's route switcher, and sample trip times when the build has no
 *   Google Routes key. A release build without a key says it can't check instead.
 */
@OptIn(ExperimentalUuidApi::class)
fun transitModule(debugBuild: Boolean) = module {
    single { PlaceSource(get()) }
    single {
        val noKey = if (debugBuild) FakeRoutePlanner() else RoutePlanner { _, _ -> Unavailable(Reason.NoKey) }
        // Only the Dev page changes its mode, and only debug builds can open the Dev page.
        DevRoutePlanner(CachedRoutePlanner(get<RoutesPlannerFactory>().planner(whenNoKey = noKey)))
    }
    single<RoutePlanner> { get<DevRoutePlanner>() }
    viewModel {
        HomeViewModel(
            places = get(),
            store = get(),
            location = get(),
            routes = get(),
            newId = { Uuid.random().toString() },
        )
    }
    single { TripSession(get(), get(), get<TransitArrivals>()::forStep) }
}

/** @param debugBuild see [transitModule]; pass the same value as [TransitApp]'s staffMode. */
fun initTransitKoin(debugBuild: Boolean = false, config: KoinAppDeclaration = {}) =
    initKoin(dataModule, transitModule(debugBuild), config = config)
