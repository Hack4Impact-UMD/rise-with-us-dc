package org.hack4impact.risedc.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import kotlinx.io.IOException

/**
 * This build can't have an App Check token: none is set up, or Firebase refused it. So the key API can't be asked,
 * and trying again won't help until that's fixed. Being offline is a plain [IOException] instead.
 */
internal class NoAppCheckTokenException(
    message: String = "No App Check token, so the key API can't be called.",
    cause: Throwable? = null,
) : IOException(message, cause)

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

    /**
     * The token every request needs. The providers keep it until it's about to expire, so asking for it ahead of a
     * request costs nothing extra. Throws [NoAppCheckTokenException], or another [IOException] when offline.
     */
    internal suspend fun requireToken(): String = appCheck.token() ?: throw NoAppCheckTokenException()

    internal companion object {
        const val TOKEN_HEADER = "X-Firebase-AppCheck"
    }
}
