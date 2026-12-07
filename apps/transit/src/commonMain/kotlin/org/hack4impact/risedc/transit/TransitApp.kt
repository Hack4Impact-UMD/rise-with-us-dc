package org.hack4impact.risedc.transit

import androidx.compose.runtime.Composable
import org.hack4impact.risedc.core.common.di.initKoin
import org.hack4impact.risedc.core.data.di.dataModule
import org.hack4impact.risedc.core.ui.theme.RiseTheme
import org.hack4impact.risedc.transit.home.HomeViewModel
import org.hack4impact.risedc.transit.navigation.TransitNavHost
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

/** Transit-only bindings (ViewModels, repositories). Register them here. */
@OptIn(ExperimentalUuidApi::class)
val transitModule = module {
    viewModel { HomeViewModel(get(), newId = { Uuid.random().toString() }) }
}

fun initTransitKoin(config: KoinAppDeclaration = {}) = initKoin(dataModule, transitModule, config = config)
