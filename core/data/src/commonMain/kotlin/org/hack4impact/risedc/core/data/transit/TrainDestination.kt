package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.Station

/**
 * The one station among [stations] that a train sign's [destination] names, or null when it names none, or could name
 * more than one. WMATA often leaves out a train's destination code, and then only this name says where it goes. A name
 * written in full wins over names it could be short for: "Pentagon" isn't Pentagon City.
 */
internal fun stationNamed(destination: String, stations: List<Station>): Station? {
    val distinct = stations.distinctBy { it.code }
    val exact = distinct.filter { station -> namesOf(station.name).any { it.letters() == destination.letters() } }
    return exact.ifEmpty { distinct.filter { isShortFor(destination, it.name) } }.singleOrNull()
}

/**
 * Whether a train sign's [destination] is short for [stationName]: "New Crlton" or "NewCrlton" for New Carrollton,
 * "Mt Vern Sq" for Mt Vernon Sq 7th St-Convention Center. The sign's words must shorten the station's words in order
 * from the first, each with the same first letter and the rest of its letters in order. Later station words may be
 * missing. One sign word may be several station words run together, with at least two letters of each. A sign under
 * [MIN_LETTERS] letters says too little to trust, and a lone "East" is a direction, not Eastern Market.
 */
internal fun isShortFor(destination: String, stationName: String): Boolean =
    destination.letters().length >= MIN_LETTERS &&
        destination.letters() !in DIRECTIONS &&
        namesOf(stationName).any { shortenInOrder(destination.words(), it.words()) }

private const val MIN_LETTERS = 4
private const val MIN_JOINED_LETTERS = 2
private val DIRECTIONS = setOf("north", "south", "east", "west")

/** A station's old name, which signs may still use, or shorten: "Largo". */
private val OTHER_NAMES = mapOf("Downtown Largo" to "Largo Town Center")

private fun namesOf(stationName: String) = listOfNotNull(stationName, OTHER_NAMES[stationName])

private fun String.words() = lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

private fun String.letters() = words().joinToString("")

private fun shortenInOrder(short: List<String>, full: List<String>): Boolean {
    if (short.isEmpty()) return true
    return (1..full.size).any { count ->
        shortensTogether(short.first(), full.take(count)) && shortenInOrder(short.drop(1), full.drop(count))
    }
}

/** Whether [short] is all the words of [full] shortened and run together. */
private fun shortensTogether(short: String, full: List<String>): Boolean = if (full.size == 1) {
    shortens(short, full.single())
} else {
    (MIN_JOINED_LETTERS..short.length - MIN_JOINED_LETTERS).any { end ->
        shortens(short.take(end), full.first()) && shortensTogether(short.drop(end), full.drop(1))
    }
}

private fun shortens(short: String, full: String): Boolean {
    if (short.first() != full.first()) return false
    val rest = full.iterator()
    return short.all { letter ->
        var found = false
        while (!found && rest.hasNext()) found = rest.next() == letter
        found
    }
}
