package org.hack4impact.risedc.core.common.heading

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import platform.CoreLocation.CLDeviceOrientationLandscapeLeft
import platform.CoreLocation.CLDeviceOrientationLandscapeRight
import platform.CoreLocation.CLDeviceOrientationPortrait
import platform.CoreLocation.CLDeviceOrientationPortraitUpsideDown
import platform.CoreLocation.CLHeading
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceOrientation
import platform.darwin.NSObject

internal class IosHeadingProvider : HeadingProvider {
    // iOS works out true north itself from its own location, so lat and lng aren't needed here.
    override fun headings(lat: Double, lng: Double): Flow<Double> =
        if (!CLLocationManager.headingAvailable()) emptyFlow() else updates().flowOn(Dispatchers.Main)

    private fun updates() = callbackFlow {
        val delegate = HeadingDelegate { trySend(it) }
        val manager = CLLocationManager()
        manager.delegate = delegate
        manager.headingOrientation = screenOrientation()
        manager.startUpdatingHeading()
        awaitClose {
            manager.stopUpdatingHeading()
            manager.delegate = null
            // The manager holds its delegate weakly; this keeps it alive until here.
            delegate.hashCode()
        }
    }

    private fun screenOrientation() = when (UIDevice.currentDevice.orientation) {
        UIDeviceOrientation.UIDeviceOrientationLandscapeLeft -> CLDeviceOrientationLandscapeLeft
        UIDeviceOrientation.UIDeviceOrientationLandscapeRight -> CLDeviceOrientationLandscapeRight
        UIDeviceOrientation.UIDeviceOrientationPortraitUpsideDown -> CLDeviceOrientationPortraitUpsideDown
        else -> CLDeviceOrientationPortrait
    }
}

private class HeadingDelegate(private val send: (Double) -> Unit) :
    NSObject(),
    CLLocationManagerDelegateProtocol {
    override fun locationManager(manager: CLLocationManager, didUpdateHeading: CLHeading) {
        // trueHeading is negative when iOS can't work out true north; the magnetic one is close in DC.
        val degrees = didUpdateHeading.trueHeading.takeIf { it >= 0 } ?: didUpdateHeading.magneticHeading
        send(degrees)
    }
}
