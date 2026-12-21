package org.hack4impact.risedc.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import kotlinx.io.IOException

/** This build or device couldn't get an App Check token, so the key API can't be asked. */
internal class NoAppCheckTokenException : IOException("No App Check token, so the key API can't be called.")

/**
 * The small API that holds the Gemini and WMATA keys (functions/, decision 0017). Adds the App Check token to each
 * request, and only to these: Transitous and Photon are called without it.
 */
class KeyApi(private val http: HttpClient, private val baseUrl: String, private val appCheck: AppCheckTokens) {
    /** The same API with its own time limit, for calls that are slower (or must be quicker) than most. */
    fun withTimeout(millis: Long) = KeyApi(
        http.config {
            install(HttpTimeout) {
                requestTimeoutMillis = millis
                socketTimeoutMillis = millis
            }
        },
        baseUrl,
        appCheck,
    )

    /** GETs [path], such as "/transit/lines". */
    suspend fun get(path: String, block: HttpRequestBuilder.() -> Unit = {}): HttpResponse {
        val token = requireToken()
        return http.get(baseUrl + path) {
            header(TOKEN_HEADER, token)
            block()
        }
    }

    suspend fun post(path: String, block: HttpRequestBuilder.() -> Unit = {}): HttpResponse {
        val token = requireToken()
        return http.post(baseUrl + path) {
            header(TOKEN_HEADER, token)
            block()
        }
    }

    private suspend fun requireToken() = appCheck.token() ?: throw NoAppCheckTokenException()

    internal companion object {
        const val TOKEN_HEADER = "X-Firebase-AppCheck"
    }
}
