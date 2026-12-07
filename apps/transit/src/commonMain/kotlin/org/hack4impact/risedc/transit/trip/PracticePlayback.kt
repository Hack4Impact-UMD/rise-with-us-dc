package org.hack4impact.risedc.transit.trip

import org.hack4impact.risedc.core.data.transit.progress.TripEvent

/**
 * Plays [events] into [send] on a pretend clock moved by [advance]. While [paused] no events are sent, and the
 * rest of the track is shifted by the time spent paused.
 */
class PracticePlayback(private val events: List<TimedEvent>, private val send: (TripEvent) -> Unit) {
    private var clockMillis = 0L
    var paused = false
    private var shiftMillis = 0L
    private var next = 0

    val finished get() = next == events.size

    fun advance(millis: Long) {
        clockMillis += millis
        if (paused) {
            shiftMillis += millis
        } else {
            while (next < events.size && events[next].atMillis + shiftMillis <= clockMillis) {
                send(events[next].event.shiftedBy(shiftMillis))
                next++
            }
        }
        send(TripEvent.Tick(clockMillis))
    }

    private fun TripEvent.shiftedBy(millis: Long) = when (this) {
        is TripEvent.Position -> TripEvent.Position(fix.copy(timeMillis = fix.timeMillis + millis))
        else -> this
    }
}
