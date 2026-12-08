package org.hack4impact.risedc.recipes

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

/** Called from iosApp/Recipes/iosApp/ContentView.swift. */
@OptIn(ExperimentalNativeApi::class)
@Suppress("FunctionName", "ktlint:standard:function-naming")
fun MainViewController(): UIViewController {
    initRecipesKoin(debugBuild = Platform.isDebugBinary)
    return ComposeUIViewController { RecipesApp() }
}
