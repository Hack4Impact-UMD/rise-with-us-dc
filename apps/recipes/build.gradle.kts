plugins {
    id("risedc.kmp.app")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // System back on the Snap screen, which steps back through its own states first.
            implementation(libs.navigationevent.compose)
        }
        commonTest.dependencies {
            // In-memory Settings for ViewModel tests against the real stores.
            implementation(libs.multiplatform.settings)
            implementation(libs.multiplatform.settings.test)
        }
        wasmJsTest.dependencies {
            // Taps through the real nav graph in the browser (no device or emulator needed).
            implementation(libs.compose.uiTest)
        }
    }
}

compose.resources {
    packageOfResClass = "org.hack4impact.risedc.recipes.resources"
}
