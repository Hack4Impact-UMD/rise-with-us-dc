package org.hack4impact.risedc.core.data.transit

/**
 * Whether a train sign's [destination] is short for [stationName]: "New Crlton" for New Carrollton, "Mt Vern Sq" for
 * Mt Vernon Sq 7th St-Convention Center. WMATA often leaves out a train's destination code, and then only this
 * name says where it goes. Each word must shorten the station's word in the same place: the same first letter, and
 * the rest of its letters in order.
 */
internal fun isShortFor(destination: String, stationName: String): Boolean {
    val short = destination.words()
    val full = stationName.words()
    return short.isNotEmpty() && short.size <= full.size && short.zip(full).all { (s, f) -> shortens(s, f) }
}

private fun String.words() = lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

private fun shortens(short: String, full: String): Boolean {
    if (short.first() != full.first()) return false
    val rest = full.iterator()
    return short.all { letter ->
        var found = false
        while (!found && rest.hasNext()) found = rest.next() == letter
        found
    }
}
