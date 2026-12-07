package org.hack4impact.risedc.transit.location

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse

@Composable
actual fun rememberLocationPermission(): LocationPermission = remember {
    object : LocationPermission {
        override val granted: Boolean
            get() = CLLocationManager().authorizationStatus.let {
                it == kCLAuthorizationStatusAuthorizedWhenInUse || it == kCLAuthorizationStatusAuthorizedAlways
            }

        // IosLocationProvider shows the system prompt itself on the first request.
        override fun request(onResult: (granted: Boolean) -> Unit) = onResult(true)
    }
}
