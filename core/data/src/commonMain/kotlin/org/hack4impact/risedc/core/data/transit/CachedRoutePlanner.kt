package org.hack4impact.risedc.core.data.transit

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.hack4impact.risedc.core.data.model.Place
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Keeps each place's answer for [ttl], because every planner call costs money (task 19). Keyed by place: a
 * participant who moves a little in five minutes still sees the same summary. Unavailable answers aren't
 * kept, so Try again really tries again.
 */
class CachedRoutePlanner(
    private val inner: RoutePlanner,
    private val clock: Clock = Clock.System,
    private val ttl: Duration = 5.minutes,
) : RoutePlanner {
    private class Entry(val result: RouteSummaryResult, val at: Instant)

    private val mutex = Mutex()
    private val entries = mutableMapOf<String, Entry>()

    override suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult {
        mutex.withLock {
            entries[destination.id]?.takeIf { clock.now() - it.at < ttl }?.let { return it.result }
        }
        val result = inner.summary(origin, destination)
        if (result !is RouteSummaryResult.Unavailable) {
            mutex.withLock { entries[destination.id] = Entry(result, clock.now()) }
        }
        return result
    }
}
