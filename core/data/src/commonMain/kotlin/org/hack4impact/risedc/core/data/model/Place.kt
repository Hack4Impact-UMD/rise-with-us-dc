package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.Serializable

private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0

/**
 * Coordinates are in degrees. [photo] is a staff photo on this device. [googlePlaceId] is Google's id for a
 * place found by address search, kept so its Google photo and position can be looked up again (Google allows
 * keeping ids, not photos). Such a place's coordinates are Google's, which may be kept 30 days at most:
 * [positionFetchedAtMillis] is when they were fetched (see GooglePositions).
 */
@Serializable
data class Place(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val photo: PhotoRef? = null,
    val googlePlaceId: String? = null,
    val positionFetchedAtMillis: Long? = null,
) {
    init {
        require(lat in -MAX_LATITUDE..MAX_LATITUDE && lng in -MAX_LONGITUDE..MAX_LONGITUDE) {
            "Place coordinates must be valid degrees."
        }
    }
}
