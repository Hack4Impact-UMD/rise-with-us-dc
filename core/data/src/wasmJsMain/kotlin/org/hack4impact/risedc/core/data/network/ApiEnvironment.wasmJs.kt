@file:OptIn(ExperimentalWasmJsInterop::class)

package org.hack4impact.risedc.core.data.network

internal actual val clientPlatform = ClientPlatform.WEB

internal actual val pageOrigin: String? get() = locationOrigin()

private fun locationOrigin(): String = js("window.location.origin")
