package org.hack4impact.risedc.transit

import androidx.compose.ui.window.ComposeUIViewController
import org.hack4impact.risedc.core.common.di.iosLocationModule
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

/** Called from iosApp/Transit/iosApp/ContentView.swift. */
@OptIn(ExperimentalNativeApi::class)
@Suppress("FunctionName", "ktlint:standard:function-naming")
fun MainViewController(): UIViewController {
    initTransitKoin(debugBuild = Platform.isDebugBinary) { modules(iosLocationModule()) }
    return ComposeUIViewController { TransitApp(staffMode = Platform.isDebugBinary) }
}
