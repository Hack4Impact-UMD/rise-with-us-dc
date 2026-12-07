package org.hack4impact.risedc.transit.location

import androidx.compose.runtime.Composable

/**
 * The platform's location permission, for the explain-then-ask step on Transit Home (task 19).
 * Android never prompts by itself, so [request] shows the system dialog. iOS and the browser prompt on the
 * first location request, so there [request] only says to go ahead.
 */
interface LocationPermission {
    /** Already allowed, so the position can be looked up without explaining first. */
    val granted: Boolean

    /** Asks if needed, then reports whether the app may look up the position. */
    fun request(onResult: (granted: Boolean) -> Unit)
}

@Composable
expect fun rememberLocationPermission(): LocationPermission
