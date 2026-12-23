package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.Station

/**
 * The closest station and its straight-line distance from the user, in meters. This is the distance as the crow
 * flies, not walking distance, which is longer. WMATA does not provide it; we compute it from coordinates.
 *
 * At a transfer station [Station.lines] holds the lines of both platform codes (e.g. Metro Center A01 and C01:
 * RD, BL, OR, SV), while [Station.code] stays the code that was closest and [Station.transferCode] the other one.
 */
data class NearestStation(val station: Station, val distanceMeters: Double)

/** What [StationRepository.nearest] found, or why it couldn't say. */
sealed interface NearestStationResult {
    data class Found(val nearest: NearestStation) : NearestStationResult

    /** The position asked about isn't valid degrees. */
    data object InvalidCoordinates : NearestStationResult

    /** No station list from any source, or none of its stations has coordinates. */
    data class Unavailable(val reason: String) : NearestStationResult
}

/**
 * The station closest to ([lat], [lng]), or null if no station has coordinates. At a transfer station both
 * platform codes sit at the same spot, so either may win; its lines are merged with the other code's.
 */
internal fun List<Station>.nearestTo(lat: Double, lng: Double): NearestStation? = mapNotNull { station ->
    val stationLat = station.lat
    val stationLng = station.lng
    if (stationLat == null || stationLng == null) {
        null
    } else {
        NearestStation(station, distanceMeters(lat, lng, stationLat, stationLng))
    }
}.minByOrNull { it.distanceMeters }?.let { it.copy(station = withTransferLines(it.station)) }

/** [station] with its [Station.transferCode] partner's lines appended, keeping order and dropping repeats. */
private fun List<Station>.withTransferLines(station: Station): Station {
    val partner = station.transferCode?.let { code -> firstOrNull { it.code == code } } ?: return station
    return station.copy(lines = (station.lines + partner.lines).distinct())
}
