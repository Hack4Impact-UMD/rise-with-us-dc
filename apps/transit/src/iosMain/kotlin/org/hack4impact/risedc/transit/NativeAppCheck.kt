package org.hack4impact.risedc.transit

import kotlinx.coroutines.suspendCancellableCoroutine
import org.hack4impact.risedc.core.data.network.AppCheckTokens
import platform.Foundation.NSProcessInfo
import kotlin.coroutines.resume

/** Implemented in Swift by AppAttestTokens (iosApp/Transit/iosApp/AppCheck.swift). Each app has its own framework. */
interface NativeAppCheck {
    fun fetchToken(callback: NativeAppCheckCallback)
}

interface NativeAppCheckCallback {
    /** Null when the device couldn't get a token, such as offline. */
    fun done(token: String?)
}

internal fun NativeAppCheck.asTokens() = AppCheckTokens {
    suspendCancellableCoroutine { continuation ->
        fetchToken(
            object : NativeAppCheckCallback {
                override fun done(token: String?) = continuation.resume(token)
            },
        )
    }
}

/** Debug builds only: set it in the Xcode scheme's environment (Run > Arguments), never in a committed scheme. */
internal fun debugTokenFromScheme(): String =
    NSProcessInfo.processInfo.environment["APPCHECK_DEBUG_TOKEN"] as? String ?: ""
