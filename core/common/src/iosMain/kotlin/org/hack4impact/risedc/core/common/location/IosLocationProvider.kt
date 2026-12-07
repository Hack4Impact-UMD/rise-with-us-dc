@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.hack4impact.risedc.core.common.location

import kotlinx.cinterop.useContents
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.common.location.LocationResult.Unavailable.Reason
import platform.CoreLocation.CLAccuracyAuthorization.CLAccuracyAuthorizationReducedAccuracy
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSBundle
import platform.Foundation.NSError
import platform.Foundation.timeIntervalSince1970
import platform.darwin.NSObject
import kotlin.coroutines.resume

private const val MILLIS_PER_SECOND = 1_000

internal class IosLocationProvider : LocationProvider {
    override suspend fun currentLocation(): LocationResult {
        if (!servicesEnabled()) {
            return LocationResult.Unavailable(Reason.ServicesDisabled)
        }
        // Use the main thread to receive location updates
        return withContext(Dispatchers.Main) {
            val request = IosLocationRequest()
            try {
                request.currentLocation()
            } finally {
                request.close()
            }
        }
    }

    // Runs on the main thread, which receives the location updates
    override fun locationUpdates(): Flow<LocationResult> = callbackFlow {
        val request = IosLocationRequest()
        val emit = { result: LocationResult ->
            trySend(result)
            if (result.endsUpdates) close()
        }
        // finally, so cancelling during the permission prompt also clears the delegate
        try {
            if (!servicesEnabled()) {
                emit(LocationResult.Unavailable(Reason.ServicesDisabled))
            } else {
                request.startUpdates(emit)?.let(emit)
            }
            awaitClose()
        } finally {
            request.close()
        }
    }.flowOn(Dispatchers.Main)

    // Keep this blocking system check off the main thread
    private suspend fun servicesEnabled() =
        withContext(Dispatchers.Default) { CLLocationManager.locationServicesEnabled() }
}

private class IosLocationRequest :
    NSObject(),
    CLLocationManagerDelegateProtocol {
    private val manager = CLLocationManager()
    private var authorization: CancellableContinuation<Unit>? = null
    private var location: CancellableContinuation<LocationResult>? = null

    // Set while sending continuous updates instead of one location
    private var updates: ((LocationResult) -> Unit)? = null

    init {
        manager.delegate = this
        manager.desiredAccuracy = kCLLocationAccuracyBest
    }

    suspend fun currentLocation(): LocationResult {
        // Exclude the permission prompt from the timeout
        return authorize() ?: withLocationTimeout {
            suspendCancellableCoroutine { continuation ->
                location = continuation
                manager.requestLocation()
            }
        }
    }

    /** Asks for permission if needed, then sends every update to [send]. Returns why it couldn't start. */
    suspend fun startUpdates(send: (LocationResult) -> Unit): LocationResult? {
        authorize()?.let { return it }
        updates = send
        // Keep updating while a bus waits at a stop
        manager.pausesLocationUpdatesAutomatically = false
        manager.startUpdatingLocation()
        return null
    }

    // Ask for permission if the user has not decided yet
    private suspend fun authorize(): LocationResult? {
        if (manager.authorizationStatus == kCLAuthorizationStatusNotDetermined) {
            if (NSBundle.mainBundle.objectForInfoDictionaryKey("NSLocationWhenInUseUsageDescription") == null) {
                return LocationResult.Unavailable(Reason.Misconfigured, "missing NSLocationWhenInUseUsageDescription")
            }
            suspendCancellableCoroutine { continuation ->
                authorization = continuation
                manager.requestWhenInUseAuthorization()
            }
        }
        return permissionFailure()
    }

    // iOS calls this when location permission changes
    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        if (manager.authorizationStatus != kCLAuthorizationStatusNotDetermined) {
            val continuation = authorization
            authorization = null
            if (continuation?.isActive == true) {
                continuation.resume(Unit)
            }
        }
        permissionFailure()?.let { complete(it) }
    }

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        // Permission can change while waiting for a location
        permissionFailure()?.let {
            complete(it)
            return
        }
        val receivedLocation = didUpdateLocations.lastOrNull() as? CLLocation
        val result = receivedLocation?.coordinate?.useContents {
            LocationResult.Success(
                lat = latitude,
                lng = longitude,
                accuracyMeters = receivedLocation.horizontalAccuracy,
                timestampMillis = (receivedLocation.timestamp.timeIntervalSince1970 * MILLIS_PER_SECOND).toLong(),
            ).validated()
        }
            ?: LocationResult.Unavailable(Reason.NoFix, "no location was returned")
        complete(result)
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        // Updates keep going after a failed fix (kCLErrorLocationUnknown); permission changes end them
        complete(permissionFailure() ?: LocationResult.Unavailable(Reason.NoFix, "location request failed"))
    }

    fun close() {
        // This also cancels a pending requestLocation call
        manager.stopUpdatingLocation()
        manager.delegate = null
        authorization = null
        location = null
        updates = null
    }

    private fun permissionFailure(): LocationResult? = when {
        manager.authorizationStatus != kCLAuthorizationStatusAuthorizedAlways &&
            manager.authorizationStatus != kCLAuthorizationStatusAuthorizedWhenInUse -> LocationResult.PermissionDenied
        manager.accuracyAuthorization == CLAccuracyAuthorizationReducedAccuracy -> LocationResult.ApproximateOnly
        else -> null
    }

    private fun complete(result: LocationResult) {
        updates?.invoke(result)
        val continuation = location
        // Clear location after reading it in
        location = null
        if (continuation?.isActive == true) {
            continuation.resume(result)
        }
    }
}
