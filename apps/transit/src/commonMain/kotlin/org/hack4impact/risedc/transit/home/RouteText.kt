package org.hack4impact.risedc.transit.home

import kotlin.math.roundToInt

private const val METERS_PER_MILE = 1609.344
private const val MINUTES_PER_HOUR = 60
private const val TENTHS = 10

/** How a trip's time and distance read on the sheet ("26 min (4.2 mi)") and to screen readers. */
data class RouteText(val shown: String, val spoken: String)

/** English, like the rest of the app. Distances under 0.1 mile read "less than 0.1 mi". */
fun routeText(minutes: Int, distanceMeters: Int): RouteText {
    val tenths = (distanceMeters / METERS_PER_MILE * TENTHS).roundToInt()
    val miles = "${tenths / TENTHS}.${tenths % TENTHS}"
    val shownMiles = if (tenths < 1) "less than 0.1 mi" else "$miles mi"
    val spokenMiles = when {
        tenths < 1 -> "less than 0.1 miles"
        tenths == TENTHS -> "1 mile"
        else -> "$miles miles"
    }
    return RouteText(shown = "${shownTime(minutes)} ($shownMiles)", spoken = "${spokenTime(minutes)}, $spokenMiles")
}

private fun shownTime(minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> "$minutes min"
        rest == 0 -> "$hours hr"
        else -> "$hours hr $rest min"
    }
}

private fun spokenTime(minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
    return when {
        hours == 0 -> plural(minutes, "minute")
        rest == 0 -> plural(hours, "hour")
        else -> "${plural(hours, "hour")} ${plural(rest, "minute")}"
    }
}
