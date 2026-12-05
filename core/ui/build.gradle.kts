plugins {
    id("risedc.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // Sticker pictures are SVGs, which Compose resources can't draw on Android (StickerImage).
            implementation(libs.coil.compose)
            implementation(libs.coil.svg)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "org.hack4impact.risedc.core.ui.resources"
}
