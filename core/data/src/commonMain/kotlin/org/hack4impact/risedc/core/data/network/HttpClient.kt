package org.hack4impact.risedc.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import kotlinx.serialization.json.Json
import io.ktor.serialization.kotlinx.json.json as jsonContent

/**
 * Where the backend (functions/) lives. Gemini and WMATA are called from the app with build-time keys, and
 * Transitous and Photon with none (decisions 0008, 0015); calls to absolute URLs ignore this base.
 */
data class ApiConfig(val baseUrl: String) {
    companion object {
        // TODO(firebase): real URL once the rise-dc-dev Firebase project exists.
        val Dev = ApiConfig("https://example.invalid/api/")
    }
}

val RiseJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false

    // An unknown enum value (e.g. a renamed StoreSection) falls back to the property's default instead of failing.
    coerceInputValues = true
}

fun riseHttpClient(config: ApiConfig): HttpClient = HttpClient {
    install(ContentNegotiation) { jsonContent(RiseJson) }
    defaultRequest { url(config.baseUrl) }
    expectSuccess = true
}
