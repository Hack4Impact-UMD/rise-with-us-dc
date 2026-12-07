package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.Serializable

/** A point in degrees. */
@Serializable
data class LatLng(val lat: Double, val lng: Double) {
    init {
        require(isValidCoordinate(lat, lng)) { "Coordinates must be valid degrees." }
    }
}

internal fun positionOf(lat: Double?, lng: Double?) = if (lat != null && lng != null) LatLng(lat, lng) else null
