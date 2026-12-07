package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.Station

/**
 * The first of these stations that Google's [headsign] names, or null. A headsign may be a station's name or its
 * start ("Grosvenor" for "Grosvenor-Strathmore"); case and punctuation don't count.
 */
internal fun List<Station>.namedBy(headsign: String?): Station? {
    val sign = headsign?.let(::plain)?.takeIf { it.isNotEmpty() } ?: return null
    return firstOrNull { station -> plain(station.name).let { it == sign || it.startsWith("$sign ") } }
}

private fun plain(text: String) = text.lowercase().split(Regex("""\W+""")).filter { it.isNotEmpty() }.joinToString(" ")
