import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

plugins {
    id("risedc.kmp.library")
    id("risedc.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.json)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.multiplatform.settings)
            implementation(libs.multiplatform.settings.no.arg)
            implementation(libs.kotlinx.datetime)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.koin.android)
            // App Check for the key API (decision 0017): Play Integrity in release builds.
            implementation(project.dependencies.platform(libs.firebase.bom))
            implementation(libs.firebase.appcheck.playintegrity)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
            // App Check for the key API (decision 0017): reCAPTCHA Enterprise.
            implementation(npm("@firebase/app", "0.16.8"))
            implementation(npm("@firebase/app-check", "0.14.0"))
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.multiplatform.settings.test)
        }
    }
}

// Standalone simulator launches can fail system certificate validation during live API tests.
// Use -PiosSimulatorStandalone=false with --device <booted-UDID> for live testing.
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    standalone.set(providers.gradleProperty("iosSimulatorStandalone").map { it.toBooleanStrict() }.orElse(true))
}
