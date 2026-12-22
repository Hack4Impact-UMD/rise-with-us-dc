package org.hack4impact.risedc.transit

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport

// Web entry point. Run: ./gradlew :apps:transit:wasmJsBrowserDevelopmentRun
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    initTransitKoin(debugBuild = isLocalPage, debugToken = localDebugToken)
    ComposeViewport {
        // Staff mode opens the Dev page: a developer's own machine only, like a debug build.
        TransitApp(showDevPage = isLocalPage)
    }
}
