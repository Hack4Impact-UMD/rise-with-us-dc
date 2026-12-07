package org.hack4impact.risedc.core.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** [minutes] and [meters] are this step's own time and distance, when the route gives them. */
@Serializable
sealed interface TripStep {
    val minutes: Int?
    val meters: Int?

    /** [street] is copied exactly from the route. */
    @Serializable
    @SerialName("walk")
    data class Walk(
        val maneuver: Maneuver,
        val blocks: Int,
        val photo: PhotoRef? = null,
        val street: String? = null,
        val end: LatLng? = null,
        override val minutes: Int? = null,
        override val meters: Int? = null,
    ) : TripStep {
        init {
            require(blocks >= 0) { "Blocks must not be negative." }
            requireTimeAndDistance()
        }
    }

    @Serializable
    @SerialName("waitRail")
    data class WaitRail(
        val station: Station,
        val line: RailLine,
        val toward: Station,
        override val minutes: Int? = null,
        override val meters: Int? = null,
    ) : TripStep {
        init {
            requireTimeAndDistance()
        }
    }

    /** Stations in travel order, from the boarding station to [exitAt]. */
    @Serializable
    @SerialName("rideRail")
    data class RideRail(
        val stops: List<Station>,
        val exitAt: Station,
        override val minutes: Int? = null,
        override val meters: Int? = null,
    ) : TripStep {
        init {
            require(stops.lastOrNull()?.code == exitAt.code) { "The last station must match the exit station." }
            requireTimeAndDistance()
        }
    }

    @Serializable
    @SerialName("waitBus")
    data class WaitBus(
        val stop: BusStop,
        val route: String,
        override val minutes: Int? = null,
        override val meters: Int? = null,
    ) : TripStep {
        init {
            requireTimeAndDistance()
        }
    }

    /** Stops in travel order, from the boarding stop to [exitAt]. */
    @Serializable
    @SerialName("rideBus")
    data class RideBus(
        val stops: List<BusStop>,
        val exitAt: BusStop,
        override val minutes: Int? = null,
        override val meters: Int? = null,
    ) : TripStep {
        init {
            require(stops.lastOrNull()?.id == exitAt.id) { "The last stop must match the exit stop." }
            requireTimeAndDistance()
        }
    }
}

private fun TripStep.requireTimeAndDistance() {
    require((minutes ?: 0) >= 0 && (meters ?: 0) >= 0) { "Time and distance must not be negative." }
}

/**
 * Turns name the street with "at", starting and going straight with "on".
 * UNKNOWN gives distance only (no street), or an empty string for zero blocks.
 */
fun TripStep.Walk.instruction(): String {
    val (phrase, preposition) = maneuver.wording()
    val direction = when {
        phrase.isEmpty() -> ""
        street.isNullOrBlank() -> "$phrase."
        else -> "$phrase $preposition $street."
    }
    val distance = when (blocks) {
        0 -> ""
        1 -> "Walk 1 block."
        else -> "Walk $blocks blocks."
    }
    return listOf(direction, distance).filter { it.isNotEmpty() }.joinToString(" ")
}

/** The direction without its period, and the word that comes before a street. */
private fun Maneuver.wording(): Pair<String, String> = when (this) {
    Maneuver.DEPART -> "Start walking" to "on"
    Maneuver.STRAIGHT -> "Go straight" to "on"
    Maneuver.TURN_LEFT -> "Turn left" to "at"
    Maneuver.TURN_RIGHT -> "Turn right" to "at"
    Maneuver.TURN_SLIGHT_LEFT -> "Turn a little to the left" to "at"
    Maneuver.TURN_SLIGHT_RIGHT -> "Turn a little to the right" to "at"
    Maneuver.TURN_SHARP_LEFT -> "Make a sharp left turn" to "at"
    Maneuver.TURN_SHARP_RIGHT -> "Make a sharp right turn" to "at"
    Maneuver.UTURN_LEFT, Maneuver.UTURN_RIGHT -> "Turn around" to "at"
    Maneuver.UNKNOWN -> "" to ""
}
