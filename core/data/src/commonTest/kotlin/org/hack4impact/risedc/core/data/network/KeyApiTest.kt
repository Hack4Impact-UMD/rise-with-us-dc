package org.hack4impact.risedc.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** A [KeyApi] over [http] whose App Check always gives [token]. */
internal fun testApi(http: HttpClient, token: String? = "token") = testApi(http) { token }

internal fun testApi(http: HttpClient, appCheck: AppCheckTokens) = KeyApi(http, "https://api.test", appCheck)

class KeyApiTest {
    private val firebase = ApiEnvironment.DEV.firebase(RiseApp.TRANSIT, ClientPlatform.ANDROID)

    @Test
    fun addsTheTokenAndSendsNothingWithoutOne() = runTest {
        val engine = MockEngine { respond("{}") }
        testApi(HttpClient(engine)).get("/transit/lines")
        val request = engine.requestHistory.single()
        assertEquals("https://api.test/transit/lines", request.url.toString())
        assertEquals("token", request.headers[KeyApi.TOKEN_HEADER])

        assertFailsWith<NoAppCheckTokenException> { testApi(HttpClient(engine), token = null).get("/transit/lines") }
        assertEquals(1, engine.requestHistory.size)
    }

    @Test
    fun aDebugTokenIsTradedOnceUntilShortlyBeforeItExpires() = runTest {
        var now = Instant.fromEpochSeconds(1_800_000_000)
        val clock = object : Clock {
            override fun now() = now
        }
        val engine = MockEngine { request ->
            assertTrue(request.url.encodedPath.endsWith("apps/${firebase.appId}:exchangeDebugToken"))
            assertTrue("\"debugToken\":\"debug\"" in request.body.toByteArray().decodeToString())
            respond("""{"token":"abc","ttl":"3600s"}""", HttpStatusCode.OK, jsonHeaders)
        }
        val appCheck = DebugAppCheck(client(engine), firebase, "debug", clock)

        repeat(2) { assertEquals("abc", appCheck.token()) }
        now += 54.minutes
        appCheck.token()
        assertEquals(1, engine.requestHistory.size)
        now += 2.minutes
        appCheck.token()
        assertEquals(2, engine.requestHistory.size)
    }

    @Test
    fun aRefusedDebugTokenIsNotTheSameAsBeingOffline() = runTest {
        val refused = MockEngine { respond("{}", HttpStatusCode.Forbidden, jsonHeaders) }
        val error = assertFailsWith<NoAppCheckTokenException> {
            DebugAppCheck(client(refused), firebase, "secret").token()
        }
        assertFalse("secret" in error.stackTraceToString())

        val down = MockEngine { respond("{}", HttpStatusCode.ServiceUnavailable, jsonHeaders) }
        val offline = MockEngine { throw IOException("offline") }
        for (engine in listOf(down, offline)) {
            val failure = assertFailsWith<IOException> { DebugAppCheck(client(engine), firebase, "secret").token() }
            assertFalse(failure is NoAppCheckTokenException)
        }
    }

    @Test
    fun releaseWebPagesCallTheirOwnOrigin() {
        assertEquals("https://rise.test/api", ApiEnvironment.PROD.baseUrl("https://rise.test"))
        assertEquals("https://us-east4-rise-dc-prod.cloudfunctions.net/api", ApiEnvironment.PROD.baseUrl(null))
        // Dev's CORS settings allow a page on localhost.
        val dev = ApiEnvironment.DEV.baseUrl("http://localhost:8080")
        assertEquals("https://us-east4-rise-dc-dev.cloudfunctions.net/api", dev)
    }

    @Test
    fun noDebugTokenMeansNoRequest() = runTest {
        assertNull(DebugAppCheck(client(MockEngine { error("Unexpected request") }), firebase, " ").token())
    }

    @Test
    fun everyAppAndPlatformHasItsOwnProject() {
        for (environment in ApiEnvironment.entries) {
            for (app in RiseApp.entries) {
                for (platform in ClientPlatform.entries) {
                    val client = environment.firebase(app, platform)
                    val kind = platform.name.lowercase()
                    assertTrue(client.appId.startsWith("1:${client.projectNumber}:$kind:"), "$environment $app $kind")
                }
            }
        }
    }

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private fun client(engine: MockEngine) = HttpClient(engine) {
        install(ContentNegotiation) { json(RiseJson) }
        expectSuccess = true
    }
}
