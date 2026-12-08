package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.Serializable

private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0

/**
 * Coordinates are in degrees. [photo] is a staff photo on this device. [address] is the street address shown under
 * the name in Settings (OpenStreetMap's, from address search), and [mealType] the meal staff tied the place to (a
 * pinned location, Figma "Add Pinned Location"); both are null for places saved before they existed.
 */
@Serializable
data class Place(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val photo: PhotoRef? = null,
    val address: String? = null,
    val mealType: MealType? = null,
) {
    init {
        require(lat in -MAX_LATITUDE..MAX_LATITUDE && lng in -MAX_LONGITUDE..MAX_LONGITUDE) {
            "Place coordinates must be valid degrees."
        }
    }
}
