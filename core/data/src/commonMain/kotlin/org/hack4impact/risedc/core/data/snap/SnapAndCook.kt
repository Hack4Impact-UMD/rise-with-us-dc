package org.hack4impact.risedc.core.data.snap

import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.network.KeyApi
import org.hack4impact.risedc.core.data.network.NoAppCheckTokenException
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.isNonIoNetworkFailure
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

interface SnapAndCook {
    /** False while Snap & Cook is switched off in this build. */
    val isAvailable: Boolean

    /** Asks for recipes made from the food in [photo]. */
    suspend fun recipesFrom(photo: ByteArray): SnapResult
}

/**
 * Snap & Cook through the key API's `POST /snap`. The app only sends the photo: the prompt, the safety policy, the
 * recipe validator, the retry and the shared budget are the server's (functions/src/snap), where a modified app can't
 * skip them.
 */
internal class KeyApiSnapAndCook(
    api: KeyApi,
    private val budget: GenerationBudget,
    override val isAvailable: Boolean,
    // allows prepare to be overridden for testing
    private val prepare: suspend (ByteArray) -> PreparedPhoto? = ::preparePhoto,
    // Debug builds only: notes each step for reading on the device.
    private val log: SnapDebugLog? = null,
) : SnapAndCook {
    // Gemini can take 15-50 s, and nothing arrives until it's done. OkHttp's default 10 s read timeout would report
    // every slow reply as a network error, so wait past DEADLINE and let that decide.
    private val api = api.withTimeout(TIMEOUT_MILLIS)

    override suspend fun recipesFrom(photo: ByteArray): SnapResult {
        log?.clear()
        if (!isAvailable) return SnapResult.Failed(FailureReason.NOT_CONFIGURED)
        val result = withTimeoutOrNull(DEADLINE) { ask(photo) }
            ?: SnapResult.TimedOut.also { log?.note("No answer within ${DEADLINE.inWholeSeconds} s.") }
        log?.note("Result: $result")
        return result
    }

    private suspend fun ask(photo: ByteArray): SnapResult {
        val prepared = prepare(photo)
        if (prepared == null) {
            log?.note("The photo isn't a JPEG or PNG the app can read; nothing was sent.")
            return SnapResult.BadPhoto
        }
        return send(prepared)
    }

    // Broad because a wasmJs fetch failure is a plain Error, and any unreadable reply is INVALID_REPLY.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun send(photo: PreparedPhoto): SnapResult = try {
        // Before reserving: without a token nothing is sent, so it mustn't use up one of the day's tries.
        api.requireToken()
        // Reserved before sending, so a failed call still counts.
        if (budget.reserve()) post(photo) else SnapResult.LimitReached
    } catch (e: CancellationException) {
        throw e // The deadline relies on cancellation reaching it.
    } catch (e: NoAppCheckTokenException) {
        // The same as the API's 401: this build isn't accepted. The person may well be online.
        log?.note("Nothing was sent: ${e.message}")
        SnapResult.Failed(FailureReason.SERVICE_UNAVAILABLE)
    } catch (e: Throwable) {
        log?.note("The request failed:\n${e.stackTraceToString()}")
        val offline = e is IOException || e.isNonIoNetworkFailure()
        SnapResult.Failed(if (offline) FailureReason.NETWORK else FailureReason.INVALID_REPLY)
    }

    private suspend fun post(photo: PreparedPhoto): SnapResult {
        val response = api.post("/snap") {
            expectSuccess = false
            contentType(ContentType.parse(photo.mimeType))
            setBody(photo.bytes)
        }
        // Read as text so a debug build can show exactly what came back.
        val raw = response.bodyAsText()
        log?.note("HTTP ${response.status}\n$raw")
        return when {
            response.status.isSuccess() -> RiseJson.decodeFromString<SnapReply>(raw).toResult()
            response.status == HttpStatusCode.TooManyRequests -> SnapResult.Failed(FailureReason.RATE_LIMITED)
            // The API is down, or didn't accept this build's App Check token.
            response.status.value >= HttpStatusCode.InternalServerError.value ||
                response.status == HttpStatusCode.Unauthorized -> SnapResult.Failed(FailureReason.SERVICE_UNAVAILABLE)
            else -> SnapResult.Failed(FailureReason.REQUEST)
        }
    }

    private fun SnapReply.toResult(): SnapResult = when (result) {
        SnapReply.Outcome.RECIPES ->
            if (recipes.isEmpty()) {
                SnapResult.Failed(FailureReason.INVALID_REPLY)
            } else {
                SnapResult.Recipes(recipes.map { it.toRecipe(newId()) })
            }
        SnapReply.Outcome.BAD_PHOTO -> SnapResult.BadPhoto
        SnapReply.Outcome.LIMIT_REACHED -> SnapResult.LimitReached
        SnapReply.Outcome.TIMED_OUT -> SnapResult.TimedOut
        SnapReply.Outcome.FAILED -> SnapResult.Failed(reason)
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun newId() = Uuid.random().toString()

    private companion object {
        val DEADLINE = 90.seconds // The server gives up after 85 s.
        const val TIMEOUT_MILLIS = 95_000L
    }
}
