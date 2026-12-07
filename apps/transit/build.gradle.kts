plugins {
    id("risedc.kmp.app")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // System back on Home's place sheet (NavigationBackHandler).
            implementation(libs.navigationevent.compose)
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
        }
    }
}

compose.resources {
    packageOfResClass = "org.hack4impact.risedc.transit.resources"
}
