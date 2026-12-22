package org.hack4impact.risedc.core.data.model

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private const val NOON = 12

/** The timetable's time for this bus or train, on this device's clock, like "3:05 PM"; null if none. */
fun TripStep.WaitOther.departureClock(): String? = departureClock(TimeZone.currentSystemDefault())

/** [departureClock] in [zone] (tests). */
internal fun TripStep.WaitOther.departureClock(zone: TimeZone): String? = departsAtMillis?.let { clockTime(it, zone) }

/** [epochMillis] on this device's clock, like "3:05 PM". */
fun clockTime(epochMillis: Long): String = clockTime(epochMillis, TimeZone.currentSystemDefault())

private fun clockTime(epochMillis: Long, zone: TimeZone): String {
    val time = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(zone)
    val hour = (time.hour % NOON).let { if (it == 0) NOON else it }
    val half = if (time.hour < NOON) "AM" else "PM"
    return "$hour:${time.minute.toString().padStart(2, '0')} $half"
}
