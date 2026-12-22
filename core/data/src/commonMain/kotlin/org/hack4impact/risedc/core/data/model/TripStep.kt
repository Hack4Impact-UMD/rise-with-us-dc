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

    /**
     * [headsign] is where the timetable says the bus is heading ("Friendship Hts"), which tells it from the same
     * route's bus going the other way. Null in trips saved before it existed: then no bus is announced.
     */
    @Serializable
    @SerialName("waitBus")
    data class WaitBus(
        val stop: BusStop,
        val route: String,
        val headsign: String? = null,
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

    /**
     * A wait for a bus or train WMATA doesn't run (Ride On, DASH, ...): no live arrivals, so [departsAtMillis] is
     * the timetable's time for it (epoch milliseconds), when given.
     */
    @Serializable
    @SerialName("waitOther")
    data class WaitOther(
        val stop: TransitStop,
        /** The line's short name ("104"), or its long name. */
        val line: String,
        val vehicle: Vehicle,
        val headsign: String? = null,
        val agency: String? = null,
        val departsAtMillis: Long? = null,
        override val minutes: Int? = null,
        override val meters: Int? = null,
    ) : TripStep {
        init {
            requireTimeAndDistance()
        }
    }

    /**
     * A train or streetcar WMATA doesn't run, followed along [path] (its line, from the boarding stop to
     * [exitAt]) rather than stop by stop. [stopCount] leaves out the boarding stop.
     */
    @Serializable
    @SerialName("rideOther")
    data class RideOther(
        val board: TransitStop,
        val exitAt: TransitStop,
        val path: List<LatLng>,
        val vehicle: Vehicle,
        val stopCount: Int? = null,
        override val minutes: Int? = null,
        override val meters: Int? = null,
    ) : TripStep {
        init {
            require(path.size >= 2) { "A ride's path needs at least its two ends." }
            requireTimeAndDistance()
        }
    }
}

/** A stop by name and position, for rides WMATA doesn't run. */
@Serializable
data class TransitStop(val name: String, val position: LatLng)

enum class Vehicle { BUS, TRAIN }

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
