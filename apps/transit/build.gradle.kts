plugins {
    id("risedc.kmp.app")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.navigationevent.compose)
            // Place photos: the camera and file pickers, app storage and resizing; Coil draws them.
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.coil.compose)
        }
        androidMain.dependencies {
            // The Home map, and the location permission prompt.
            implementation(libs.maplibre.android)
            implementation(libs.androidx.activity.compose)
        }
        commonTest.dependencies {
            // In-memory Settings for ViewModel tests against the real stores.
            implementation(libs.multiplatform.settings)
            implementation(libs.multiplatform.settings.test)
            // WMATA's answers, for a trip followed with the real arrivals code.
            implementation(libs.ktor.client.mock)
        }
        wasmJsTest.dependencies {
            // Taps through the real nav graph in the browser (no device or emulator needed).
            implementation(libs.compose.uiTest)
        }
        getByName("androidHostTest").dependencies {
            // Real Android file handling for the place photo store's tests.
            implementation(libs.robolectric)
            implementation(libs.junit)
        }
    }
}

compose.resources {
    packageOfResClass = "org.hack4impact.risedc.transit.resources"
}
