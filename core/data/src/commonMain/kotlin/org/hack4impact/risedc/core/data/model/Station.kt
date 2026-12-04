package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.Serializable

private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0

/**
 * A WMATA rail station.
 *
 * [lat] and [lng] are degrees. Both are null for stations that did not come from WMATA's station list.
 * [lines] holds every line code WMATA lists for this station (LineCode1 to LineCode4).
 *
 * WMATA lists a transfer station once per platform code, e.g. Metro Center as A01 and C01. [transferCode] is the
 * other code (StationTogether1), or null if the station has no second platform code. [lines] covers only [code].
 */
@Serializable
data class Station(
    val code: String,
    val name: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val lines: List<RailLine> = emptyList(),
    val transferCode: String? = null,
) {
    init {
        require((lat == null) == (lng == null)) { "Station needs both lat and lng, or neither." }
        require((lat ?: 0.0) in -MAX_LATITUDE..MAX_LATITUDE && (lng ?: 0.0) in -MAX_LONGITUDE..MAX_LONGITUDE) {
            "Station coordinates must be valid degrees."
        }
    }
}
