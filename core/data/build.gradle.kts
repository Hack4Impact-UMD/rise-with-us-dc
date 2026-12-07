import com.codingfeline.buildkonfig.compiler.FieldSpec.Type.STRING
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import java.util.Properties

plugins {
    id("risedc.kmp.library")
    id("risedc.serialization")
    id("risedc.buildkonfig")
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
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.multiplatform.settings.test)
        }
    }
}

// API keys: from local.properties (never committed) or the env var of the same name in CI.
val localProperties = Properties()
    .apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

fun apiKey(name: String): String = localProperties.getProperty(name) ?: System.getenv(name) ?: ""

buildkonfig {
    packageName = "org.hack4impact.risedc.core.data"
    defaultConfigs {
        buildConfigField(STRING, "GEMINI_API_KEY", apiKey("GEMINI_API_KEY"))
        // Restrict this key in Google Cloud to the Routes API and to our Android package + signing cert and iOS
        // bundle ID; GoogleRoutesPlanner sends the headers that check needs (task 19, decision 0008).
        buildConfigField(STRING, "GOOGLE_ROUTES_API_KEY", apiKey("GOOGLE_ROUTES_API_KEY"))
        buildConfigField(STRING, "WMATA_API_KEY", apiKey("WMATA_API_KEY"))
    }
    // The web bundle is public, so it never carries a key (decision 0008).
    targetConfigs {
        create("wasmJs") {
            buildConfigField(STRING, "GEMINI_API_KEY", "")
            buildConfigField(STRING, "GOOGLE_ROUTES_API_KEY", "")
            buildConfigField(STRING, "WMATA_API_KEY", "")
        }
    }
}

// Standalone simulator launches can fail system certificate validation during live API tests.
// Use -PiosSimulatorStandalone=false with --device <booted-UDID> for live testing.
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    standalone.set(providers.gradleProperty("iosSimulatorStandalone").map { it.toBooleanStrict() }.orElse(true))
}
