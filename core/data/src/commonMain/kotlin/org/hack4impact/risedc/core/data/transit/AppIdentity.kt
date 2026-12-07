package org.hack4impact.risedc.core.data.transit

import org.koin.core.scope.Scope

/**
 * Headers that name this app to Google, so a key restricted to our Android package (plus signing
 * certificate) or iOS bundle ID accepts the request (decision 0008). Empty on web, which has no key.
 */
internal expect fun Scope.appIdentityHeaders(): Map<String, String>
