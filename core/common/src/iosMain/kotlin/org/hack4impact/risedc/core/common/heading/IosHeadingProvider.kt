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
import platform.CoreLocation.kCLLocationAccuracyKilometer
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceOrientation
import platform.darwin.NSObject

internal class IosHeadingProvider : HeadingProvider {
    // iOS works out true north itself from its own location, so lat and lng aren't needed here.
    override fun headings(lat: Double, lng: Double): Flow<Double?> =
        if (!CLLocationManager.headingAvailable()) emptyFlow() else updates().flowOn(Dispatchers.Main)

    private fun updates() = callbackFlow<Double?> {
        val device = UIDevice.currentDevice
        device.beginGeneratingDeviceOrientationNotifications()
        val manager = CLLocationManager()
        val delegate = HeadingDelegate(
            orientation = { screenOrientation(device.orientation) },
            send = { trySend(it) },
        )
        manager.delegate = delegate
        // trueHeading stays -1 unless this manager is also getting locations. A coarse fix is enough for the
        // declination, and the trip already has location permission.
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
        manager.startUpdatingLocation()
        manager.startUpdatingHeading()
        awaitClose {
            manager.stopUpdatingHeading()
            manager.stopUpdatingLocation()
            manager.delegate = null
            device.endGeneratingDeviceOrientationNotifications()
            // The manager holds its delegate weakly; this keeps it alive until here.
            delegate.hashCode()
        }
    }

    private fun screenOrientation(orientation: UIDeviceOrientation): CLDeviceOrientation? = when (orientation) {
        UIDeviceOrientation.UIDeviceOrientationPortrait -> CLDeviceOrientationPortrait
        UIDeviceOrientation.UIDeviceOrientationLandscapeLeft -> CLDeviceOrientationLandscapeLeft
        UIDeviceOrientation.UIDeviceOrientationLandscapeRight -> CLDeviceOrientationLandscapeRight
        UIDeviceOrientation.UIDeviceOrientationPortraitUpsideDown -> CLDeviceOrientationPortraitUpsideDown
        // Face up or down, or unknown: keep the last one.
        else -> null
    }
}

private class HeadingDelegate(
    private val orientation: () -> CLDeviceOrientation?,
    private val send: (Double?) -> Unit,
) : NSObject(),
    CLLocationManagerDelegateProtocol {
    override fun locationManager(manager: CLLocationManager, didUpdateHeading: CLHeading) {
        // Follow the screen as it turns, so the heading is the top of the screen's.
        orientation()?.takeIf { it != manager.headingOrientation }?.let { manager.headingOrientation = it }
        val accuracy = didUpdateHeading.headingAccuracy
        // trueHeading is negative until iOS knows where it is; magnetic is within a few degrees in DC.
        val degrees = didUpdateHeading.trueHeading.takeIf { it >= 0 } ?: didUpdateHeading.magneticHeading
        send(degrees.takeIf { accuracy >= 0 && accuracy <= MAX_HEADING_ERROR_DEGREES })
    }
}
