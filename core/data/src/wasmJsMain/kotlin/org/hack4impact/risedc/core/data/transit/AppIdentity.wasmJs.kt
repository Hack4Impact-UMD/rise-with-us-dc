package org.hack4impact.risedc.core.data.transit

import org.koin.core.scope.Scope

// The web build never has a Routes key (decision 0008), so there is nothing to identify.
internal actual fun Scope.appIdentityHeaders(): Map<String, String> = emptyMap()
