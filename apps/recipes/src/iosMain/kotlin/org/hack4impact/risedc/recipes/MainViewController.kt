package org.hack4impact.risedc.recipes

import androidx.compose.ui.window.ComposeUIViewController
import org.hack4impact.risedc.core.data.di.nativeAppCheckModule
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

/** Called from iosApp/Recipes/iosApp/ContentView.swift. */
@OptIn(ExperimentalNativeApi::class)
@Suppress("FunctionName", "ktlint:standard:function-naming")
fun MainViewController(appCheck: NativeAppCheck): UIViewController {
    initRecipesKoin(debugBuild = Platform.isDebugBinary, debugToken = debugTokenFromScheme()) {
        modules(nativeAppCheckModule(appCheck.asTokens()))
    }
    return ComposeUIViewController { RecipesApp() }
}
