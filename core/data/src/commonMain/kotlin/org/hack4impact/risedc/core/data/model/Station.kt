package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.Serializable

private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0

/** Whether ([lat], [lng]) are valid degrees. NaN and infinities are not. */
internal fun isValidCoordinate(lat: Double, lng: Double): Boolean =
    lat in -MAX_LATITUDE..MAX_LATITUDE && lng in -MAX_LONGITUDE..MAX_LONGITUDE

/**
 * A WMATA rail station.
 *
 * [lat] and [lng] are degrees. Both are null for stations that did not come from WMATA's station list.
 * [lines] holds every line code WMATA lists for this station (LineCode1 to LineCode4).
 *
 * WMATA lists a transfer station once per platform code, e.g. Metro Center as A01 (RD) and C01 (BL, OR, SV).
 * [transferCode] is the other code (StationTogether1), or null if the station has no second platform code. In the
 * station list [lines] covers only [code]; a nearest-station result also includes the [transferCode] platform's
 * lines, so it lists every line that stops there.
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
        require(lat == null || lng == null || isValidCoordinate(lat, lng)) {
            "Station coordinates must be valid degrees."
        }
    }

    /** Null when the station has no coordinates. */
    val position: LatLng? get() = positionOf(lat, lng)
}
