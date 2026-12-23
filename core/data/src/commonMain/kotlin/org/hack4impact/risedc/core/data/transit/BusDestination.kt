package org.hack4impact.risedc.core.data.transit

/** WMATA's "North to ..." in front of a destination, in arrivals and in older timetables. */
private val COMPASS = Regex("""^(north|south|east|west)(?:bound)? to (.+)$""")
private val NOT_WORDS = Regex("[^a-z0-9]+")

/** The timetable shortens these on the bus's sign ("Friendship Hts", "Wash Hospital Ctr", "N Bethesda"). */
private val SHORTENED = mapOf(
    "av" to "avenue",
    "ave" to "avenue",
    "ctr" to "center",
    "ft" to "fort",
    "hts" to "heights",
    "mt" to "mount",
    "n" to "north",
    "rd" to "road",
    "s" to "south",
    "sq" to "square",
    "st" to "street",
    "wash" to "washington",
)

private class Destination(text: String) {
    private val lower = text.trim().lowercase()
    private val match = COMPASS.find(lower)
    val compass = match?.groupValues?.get(1)

    /** Without "Station": WMATA adds it to some names and leaves it off others. */
    val words = (match?.groupValues?.get(2) ?: lower).split(NOT_WORDS)
        .filter { it.isNotEmpty() && it != "station" }
        .map { SHORTENED[it] ?: it }
}

/**
 * Whether a timetable's [headsign] ("Friendship Hts") and WMATA's [directionText] ("North to Friendship Heights
 * Station") name the same destination. Strict on purpose: a name that only partly matches ("Takoma" and "Takoma
 * Langley") may be another place, and staying quiet about the right bus is safer than announcing a wrong one.
 */
internal fun sameDestination(headsign: String, directionText: String): Boolean {
    val planned = Destination(headsign)
    val coming = Destination(directionText)
    val opposed = planned.compass != null && coming.compass != null && planned.compass != coming.compass
    return !opposed && planned.words.isNotEmpty() && planned.words == coming.words
}
