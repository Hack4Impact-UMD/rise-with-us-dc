package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.Station

/**
 * The closest station and its straight-line distance from the user, in meters. This is the distance as the crow
 * flies, not walking distance, which is longer. WMATA does not provide it; we compute it from coordinates.
 */
data class NearestStation(val station: Station, val distanceMeters: Double)

/**
 * The station closest to ([lat], [lng]), or null if no station has coordinates. At a transfer station both
 * platform codes sit at nearly the same spot, so either may win; the other is kept in [Station.transferCode].
 */
internal fun List<Station>.nearestTo(lat: Double, lng: Double): NearestStation? = mapNotNull { station ->
    val stationLat = station.lat
    val stationLng = station.lng
    if (stationLat == null || stationLng == null) {
        null
    } else {
        NearestStation(station, distanceMeters(lat, lng, stationLat, stationLng))
    }
}.minByOrNull { it.distanceMeters }
