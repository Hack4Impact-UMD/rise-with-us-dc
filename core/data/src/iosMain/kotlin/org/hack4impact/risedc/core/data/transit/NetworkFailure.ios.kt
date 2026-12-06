package org.hack4impact.risedc.core.data.transit

// This engine reports network failures as kotlinx.io.IOException.
internal actual fun Throwable.isNonIoNetworkFailure(): Boolean = false
