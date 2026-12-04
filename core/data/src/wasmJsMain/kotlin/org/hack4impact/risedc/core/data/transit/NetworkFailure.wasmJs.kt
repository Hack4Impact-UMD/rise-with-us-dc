package org.hack4impact.risedc.core.data.transit

import io.ktor.client.engine.js.JsError

// Ktor's fetch engine (3.6.0) rejects a failed fetch() with Error("Fail to fetch", JsError(reason)), and a body
// read that fails part-way with a bare JsError. JsError only wraps rejections from fetch() and the response stream.
internal actual fun Throwable.isNonIoNetworkFailure(): Boolean = this is JsError || cause is JsError
