plugins {
    id("risedc.kmp.app")
}

kotlin {
    sourceSets {
        // Android and iOS: where photos can be taken and kept (the browser has no app storage for them).
        val nonWebMain by creating { dependsOn(commonMain.get()) }
        androidMain.get().dependsOn(nonWebMain)
        iosMain.get().dependsOn(nonWebMain)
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
        }
    }
}

compose.resources {
    packageOfResClass = "org.hack4impact.risedc.transit.resources"
}
