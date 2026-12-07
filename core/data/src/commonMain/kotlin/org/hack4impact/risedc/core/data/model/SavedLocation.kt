package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.Serializable

@Serializable
data class SavedLocation(
    val id: String,
    val name: String,
    val mealType: String,
    val address: String,
    val photo: PhotoRef,
)
