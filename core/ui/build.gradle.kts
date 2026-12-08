plugins {
    id("risedc.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // Sticker pictures are SVGs, which Compose resources can't draw on Android (StickerImage).
            implementation(libs.coil.compose)
            implementation(libs.coil.svg)
            // The shared camera (camera/): the system camera, app storage and resizing. `api` because the camera's
            // public signatures use FileKit's PlatformFile.
            api(libs.filekit.dialogs.compose)
        }
        getByName("androidHostTest").dependencies {
            // Real image decoding on the host, for the camera's resize tests (synthetic pictures only).
            implementation(libs.robolectric)
            implementation(libs.junit)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "org.hack4impact.risedc.core.ui.resources"
}
