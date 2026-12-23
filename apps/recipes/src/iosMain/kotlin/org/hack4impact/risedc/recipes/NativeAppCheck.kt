package org.hack4impact.risedc.recipes

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.network.AppCheckTokens
import platform.Foundation.NSProcessInfo
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Implemented in Swift by AppAttestTokens (iosApp/Recipes/iosApp/AppCheck.swift). Each app has its own framework. */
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
                // The Swift side doesn't say why, and offline is the likely reason, so it's an ordinary failure.
                override fun done(token: String?) = if (token != null) {
                    continuation.resume(token)
                } else {
                    continuation.resumeWithException(IOException("App Check failed"))
                }
            },
        )
    }
}

/** Debug builds only: set it in the Xcode scheme's environment (Run > Arguments), never in a committed scheme. */
internal fun debugTokenFromScheme(): String =
    NSProcessInfo.processInfo.environment["APPCHECK_DEBUG_TOKEN"] as? String ?: ""
