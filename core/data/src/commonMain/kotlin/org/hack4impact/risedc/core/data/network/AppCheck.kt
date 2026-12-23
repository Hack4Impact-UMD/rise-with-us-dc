package org.hack4impact.risedc.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Firebase App Check: a short-lived token that proves a request comes from our real app. The key API answers 401
 * without one. Release builds get it from the platform (Play Integrity, App Attest, reCAPTCHA Enterprise); debug
 * builds trade a registered debug token for it ([DebugAppCheck]).
 */
fun interface AppCheckTokens {
    /**
     * The current token, renewed when needed; null when this build has none set up. Throws
     * [NoAppCheckTokenException] if Firebase refused, and any other IOException if it couldn't be asked (offline).
     */
    suspend fun token(): String?
}

/**
 * Debug builds only: trades a debug token, registered in the Firebase console, for an App Check token. The same REST
 * call Firebase's own debug providers make, so one class covers every platform. Never used in a release build.
 */
internal class DebugAppCheck(
    private val http: HttpClient,
    private val firebase: FirebaseClient,
    private val debugToken: String,
    private val clock: Clock = Clock.System,
) : AppCheckTokens {
    private val lock = Mutex()
    private var current: Pair<String, Instant>? = null

    override suspend fun token(): String? {
        if (debugToken.isBlank()) return null
        return lock.withLock {
            current?.takeIf { (_, renewAt) -> clock.now() < renewAt }?.first ?: exchange()
        }
    }

    @Suppress("SwallowedException") // On purpose: see the catch.
    private suspend fun exchange(): String {
        try {
            return requestToken()
        } catch (e: ResponseException) {
            // Down for a moment, which trying again can fix, or mistyped or not registered for this app. Without the
            // cause, whose message holds the request's address.
            if (e is ServerResponseException) throw IOException("Firebase is unavailable (${e.response.status}).")
            throw NoAppCheckTokenException(
                "Firebase refused the debug token (${e.response.status}). See functions/README.md.",
            )
        }
    }

    private suspend fun requestToken(): String {
        val app = "projects/${firebase.projectNumber}/apps/${firebase.appId}"
        val reply = http.post("https://firebaseappcheck.googleapis.com/v1/$app:exchangeDebugToken") {
            parameter("key", firebase.apiKey)
            contentType(ContentType.Application.Json)
            setBody(DebugTokenRequest(debugToken))
        }.body<DebugTokenReply>()
        val lifetime = reply.ttl.removeSuffix("s").toDoubleOrNull()?.seconds ?: RENEW_EARLY
        current = reply.token to (clock.now() + lifetime - RENEW_EARLY)
        return reply.token
    }

    @Serializable
    private data class DebugTokenRequest(val debugToken: String)

    @Serializable
    private data class DebugTokenReply(val token: String, val ttl: String = "")

    private companion object {
        val RENEW_EARLY = 5.minutes
    }
}
