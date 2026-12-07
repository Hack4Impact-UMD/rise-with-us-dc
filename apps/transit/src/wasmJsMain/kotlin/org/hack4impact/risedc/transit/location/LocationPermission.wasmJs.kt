package org.hack4impact.risedc.transit.location

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberLocationPermission(): LocationPermission = remember {
    object : LocationPermission {
        // The browser remembers its own answer, so always explain first and let it prompt if it needs to.
        override val granted: Boolean = false

        override fun request(onResult: (granted: Boolean) -> Unit) = onResult(true)
    }
}
