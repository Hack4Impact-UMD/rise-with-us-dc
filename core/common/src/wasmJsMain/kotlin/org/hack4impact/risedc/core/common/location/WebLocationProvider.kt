package org.hack4impact.risedc.core.common.location

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.hack4impact.risedc.core.common.location.LocationResult.Unavailable.Reason

internal class WebLocationProvider : LocationProvider {
    override suspend fun currentLocation(): LocationResult = LocationResult.Unavailable(Reason.NotSupported)

    // No position updates on web yet, so a trip there shows its location message.
    override fun locationUpdates(): Flow<LocationResult> = flowOf(LocationResult.Unavailable(Reason.NotSupported))
}
