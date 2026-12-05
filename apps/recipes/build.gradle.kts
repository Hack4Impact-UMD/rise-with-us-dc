plugins {
    id("risedc.kmp.app")
}

kotlin {
    sourceSets {
        commonTest.dependencies {
            // In-memory Settings for ViewModel tests against the real stores.
            implementation(libs.multiplatform.settings)
            implementation(libs.multiplatform.settings.test)
        }
    }
}

compose.resources {
    packageOfResClass = "org.hack4impact.risedc.recipes.resources"
}
