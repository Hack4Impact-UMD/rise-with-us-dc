package org.hack4impact.risedc.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import kotlinx.serialization.json.Json
import io.ktor.serialization.kotlinx.json.json as jsonContent

val RiseJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false

    // An unknown enum value (e.g. a renamed StoreSection) falls back to the property's default instead of failing.
    coerceInputValues = true
}

/** For every service the apps call. The key API adds its own address and token on top ([KeyApi]). */
fun riseHttpClient(): HttpClient = HttpClient {
    install(ContentNegotiation) { jsonContent(RiseJson) }
    expectSuccess = true
}
