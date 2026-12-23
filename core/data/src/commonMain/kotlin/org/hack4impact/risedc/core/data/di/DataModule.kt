package org.hack4impact.risedc.core.data.di

import com.russhwolf.settings.Settings
import org.hack4impact.risedc.core.data.grocery.GroceryListStore
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.network.riseHttpClient
import org.hack4impact.risedc.core.data.recipes.CookingProgressStore
import org.hack4impact.risedc.core.data.recipes.RecipePreferencesStore
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.snap.GenerationBudget
import org.hack4impact.risedc.core.data.snap.KeyApiSnapAndCook
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.core.data.snap.SnapDebugLog
import org.hack4impact.risedc.core.data.transit.BundledStations
import org.hack4impact.risedc.core.data.transit.HttpStationSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.RoutesPlannerFactory
import org.hack4impact.risedc.core.data.transit.StationRepository
import org.hack4impact.risedc.core.data.transit.StationSource
import org.hack4impact.risedc.core.data.transit.TransitArrivals
import org.hack4impact.risedc.core.data.transit.TripCheckpointStore
import org.hack4impact.risedc.core.data.transit.TripStore
import org.koin.core.scope.Scope
import org.koin.dsl.module

/** Device-local stores and API clients (decisions 0008, 0009, 0017). Needs [keyApiModule] beside it. */
val dataModule = module {
    single { riseHttpClient() }
    single<Settings> { Settings() }
    single { RecipeStore(get(), RiseJson) }
    single { CookingProgressStore(get(), RiseJson) }
    single { RecipePreferencesStore(get(), RiseJson) }
    single { GroceryListStore(get(), RiseJson) }
    single { TripStore(get(), RiseJson) }
    single { PlaceStore(get(), RiseJson) }
    single { RoutesPlannerFactory(get(), get()) }
    single { TripCheckpointStore(get(), RiseJson) }
    single { TransitArrivals(get()) }
    single<StationSource> { HttpStationSource(get()) }
    single { StationRepository(get(), get(), RiseJson, BundledStations.all) }
    single { GenerationBudget(get()) }
    // Off until the project lead confirms the never-use ingredients and tools (Ticket 4); the server is off too.
    single<SnapAndCook> { KeyApiSnapAndCook(get(), get(), isAvailable = false) }
}

/**
 * Debug builds only: Snap & Cook on `rise-dc-dev`, which has a made-up test policy, writing each request's details to
 * [log]. Test photos only, never photos taken at RISE: dev's Gemini key is on the free tier.
 */
fun Scope.debugSnapAndCook(log: SnapDebugLog): SnapAndCook =
    KeyApiSnapAndCook(get(), get(), isAvailable = true, log = log)
