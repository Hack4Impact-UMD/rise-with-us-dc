package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.JsonConvertException
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.model.RailLine.RD
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HttpStationSourceTest {
    private val station = Station("A01", "Metro Center", 38.898303, -77.028099, listOf(RD), "C01")

    @Test
    fun parsesTheStationList() = runTest {
        val body = RiseJson.encodeToString(listOf(station))
        assertEquals(listOf(station), fetch(MockEngine { respond(body, HttpStatusCode.OK, jsonHeaders) }))
    }

    @Test
    fun gatewayErrorsMeanUnavailable() = runTest {
        val statuses = listOf(
            HttpStatusCode.BadGateway,
            HttpStatusCode.ServiceUnavailable,
            HttpStatusCode.GatewayTimeout,
        )
        for (status in statuses) {
            assertFailsWith<StationsUnavailableException>("$status") { fetch(respondWith(status)) }
        }
    }

    @Test
    fun aPlainServerErrorIsABug() = runTest {
        assertFailsWith<ServerResponseException> { fetch(respondWith(HttpStatusCode.InternalServerError)) }
    }

    @Test
    fun networkFailuresMeanUnavailable() = runTest {
        assertFailsWith<StationsUnavailableException> { fetch(MockEngine { throw IOException("offline") }) }
    }

    @Test
    fun malformedBodiesAreNotHidden() = runTest {
        assertFailsWith<JsonConvertException> {
            fetch(MockEngine { respond("{\"oops\": true}", HttpStatusCode.OK, jsonHeaders) })
        }
    }

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private fun respondWith(status: HttpStatusCode) = MockEngine { respond("{}", status, jsonHeaders) }
}

/** Fetches from [engine] through a client set up like riseHttpClient. */
internal suspend fun fetch(engine: MockEngine): List<Station> {
    val http = HttpClient(engine) {
        install(ContentNegotiation) { json(RiseJson) }
        expectSuccess = true
    }
    return try {
        HttpStationSource(http).fetchStations()
    } finally {
        http.close()
    }
}
