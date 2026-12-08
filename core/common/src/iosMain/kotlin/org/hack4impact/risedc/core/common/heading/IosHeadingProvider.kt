package org.hack4impact.risedc.core.common.heading

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import platform.CoreLocation.CLDeviceOrientation
import platform.CoreLocation.CLDeviceOrientationLandscapeLeft
import platform.CoreLocation.CLDeviceOrientationLandscapeRight
import platform.CoreLocation.CLDeviceOrientationPortrait
import platform.CoreLocation.CLDeviceOrientationPortraitUpsideDown
import platform.CoreLocation.CLHeading
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLLocationAccuracyKilometer
import platform.UIKit.UIApplication
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationPortrait
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject

internal class IosHeadingProvider : HeadingProvider {
    // iOS works out true north itself from its own location, so lat and lng aren't needed here.
    override fun headings(lat: Double, lng: Double): Flow<Double?> =
        if (!CLLocationManager.headingAvailable()) emptyFlow() else updates().flowOn(Dispatchers.Main)

    private fun updates() = callbackFlow<Double?> {
        val manager = CLLocationManager()
        val delegate = HeadingDelegate(orientation = ::screenOrientation, send = { trySend(it) })
        manager.delegate = delegate
        // Set before the first reading, so it's already the screen's.
        screenOrientation()?.let { manager.headingOrientation = it }
        // trueHeading stays -1 unless this manager is also getting locations: a coarse fix is enough for the
        // declination. Only with permission (a practice run may have none): magnetic is used until then.
        val status = manager.authorizationStatus
        val allowed =
            status == kCLAuthorizationStatusAuthorizedWhenInUse || status == kCLAuthorizationStatusAuthorizedAlways
        if (allowed) {
            manager.desiredAccuracy = kCLLocationAccuracyKilometer
            manager.startUpdatingLocation()
        }
        manager.startUpdatingHeading()
        awaitClose {
            manager.stopUpdatingHeading()
            if (allowed) manager.stopUpdatingLocation()
            manager.delegate = null
            // The manager holds its delegate weakly; this keeps it alive until here.
            delegate.hashCode()
        }
    }

    /**
     * Which way the screen is, from the app's window (so a phone with rotation locked stays portrait), as the
     * compass wants it. The interface's landscape left is the device's landscape right, and the other way round.
     */
    private fun screenOrientation(): CLDeviceOrientation? {
        val scene = UIApplication.sharedApplication.connectedScenes.firstOrNull {
            it is UIWindowScene
        } as? UIWindowScene
        return when (scene?.interfaceOrientation) {
            UIInterfaceOrientationPortrait -> CLDeviceOrientationPortrait
            UIInterfaceOrientationPortraitUpsideDown -> CLDeviceOrientationPortraitUpsideDown
            UIInterfaceOrientationLandscapeLeft -> CLDeviceOrientationLandscapeRight
            UIInterfaceOrientationLandscapeRight -> CLDeviceOrientationLandscapeLeft
            else -> null
        }
    }
}

private class HeadingDelegate(
    private val orientation: () -> CLDeviceOrientation?,
    private val send: (Double?) -> Unit,
) : NSObject(),
    CLLocationManagerDelegateProtocol {
    override fun locationManager(manager: CLLocationManager, didUpdateHeading: CLHeading) {
        // Follow the screen as it turns, so the heading is the top of the screen's (from the next reading on).
        orientation()?.takeIf { it != manager.headingOrientation }?.let { manager.headingOrientation = it }
        val accuracy = didUpdateHeading.headingAccuracy
        // trueHeading is negative until iOS knows where it is; magnetic is within a few degrees in DC.
        val degrees = didUpdateHeading.trueHeading.takeIf { it >= 0 } ?: didUpdateHeading.magneticHeading
        send(degrees.takeIf { accuracy >= 0 && accuracy <= MAX_HEADING_ERROR_DEGREES })
    }
}
