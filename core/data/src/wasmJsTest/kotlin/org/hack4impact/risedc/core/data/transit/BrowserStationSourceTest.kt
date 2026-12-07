package org.hack4impact.risedc.core.data.transit

import io.ktor.client.engine.js.JsError
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFailsWith

@OptIn(ExperimentalWasmJsInterop::class)
class BrowserStationSourceTest {
    @Test
    fun aFailedFetchMeansUnavailable() = runTest {
        // What Ktor's fetch engine throws when fetch() rejects, e.g. offline.
        @Suppress("TooGenericExceptionThrown")
        val engine = MockEngine { throw Error("Fail to fetch", JsError("TypeError: Failed to fetch".toJsString())) }
        assertFailsWith<StationsUnavailableException> { fetch(engine) }
    }

    @Test
    fun otherErrorsAreNotHidden() = runTest {
        assertFailsWith<IllegalStateException> { fetch(MockEngine { error("bug") }) }
    }
}
