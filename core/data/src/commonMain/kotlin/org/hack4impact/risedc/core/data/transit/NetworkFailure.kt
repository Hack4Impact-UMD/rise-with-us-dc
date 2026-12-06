package org.hack4impact.risedc.core.data.transit

/**
 * Whether this is a network failure that the platform's HTTP engine reports without a kotlinx.io.IOException.
 * OkHttp (Android) and Darwin (iOS) failures, and Ktor's HttpRequestTimeoutException, are already IOExceptions, so
 * this is only true on wasmJs, where a failed fetch() surfaces as a plain Error caused by Ktor's JsError.
 */
internal expect fun Throwable.isNonIoNetworkFailure(): Boolean
