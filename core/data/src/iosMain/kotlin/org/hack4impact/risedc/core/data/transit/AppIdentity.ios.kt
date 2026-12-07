package org.hack4impact.risedc.core.data.transit

import org.koin.core.scope.Scope
import platform.Foundation.NSBundle

internal actual fun Scope.appIdentityHeaders(): Map<String, String> =
    NSBundle.mainBundle.bundleIdentifier?.let { mapOf("X-Ios-Bundle-Identifier" to it) }.orEmpty()
