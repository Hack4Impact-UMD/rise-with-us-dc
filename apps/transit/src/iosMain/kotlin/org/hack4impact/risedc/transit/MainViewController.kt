package org.hack4impact.risedc.transit

import androidx.compose.ui.window.ComposeUIViewController
import org.hack4impact.risedc.core.common.di.iosLocationModule
import org.hack4impact.risedc.core.data.di.nativeAppCheckModule
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

/** Called from iosApp/Transit/iosApp/ContentView.swift. */
@OptIn(ExperimentalNativeApi::class)
@Suppress("FunctionName", "ktlint:standard:function-naming")
fun MainViewController(appCheck: NativeAppCheck): UIViewController {
    initTransitKoin(debugBuild = Platform.isDebugBinary, debugToken = debugTokenFromScheme()) {
        modules(iosLocationModule(), nativeAppCheckModule(appCheck.asTokens()))
    }
    return ComposeUIViewController { TransitApp(showDevPage = Platform.isDebugBinary) }
}
