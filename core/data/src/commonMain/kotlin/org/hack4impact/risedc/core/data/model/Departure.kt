package org.hack4impact.risedc.core.data.model

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private const val NOON = 12

/** Google's time for this bus or train, on this device's clock, like "3:05 PM"; null if Google gave none. */
fun TripStep.WaitOther.departureClock(zone: TimeZone = TimeZone.currentSystemDefault()): String? {
    val time = departsAtMillis?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone) } ?: return null
    val hour = (time.hour % NOON).let { if (it == 0) NOON else it }
    val half = if (time.hour < NOON) "AM" else "PM"
    return "$hour:${time.minute.toString().padStart(2, '0')} $half"
}
