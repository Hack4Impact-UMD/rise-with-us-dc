package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.Serializable

/** A WMATA bus stop. [lat] and [lng] are degrees, both set or both null. */
@Serializable
data class BusStop(val id: String, val name: String, val lat: Double? = null, val lng: Double? = null) {
    init {
        require((lat == null) == (lng == null)) { "Bus stop needs both lat and lng, or neither." }
        require(lat == null || lng == null || isValidCoordinate(lat, lng)) {
            "Bus stop coordinates must be valid degrees."
        }
    }

    /** Null when the stop has no coordinates. */
    val position: LatLng? get() = positionOf(lat, lng)
}
