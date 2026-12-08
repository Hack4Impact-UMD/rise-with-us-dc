package org.hack4impact.risedc.transit

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.TripCheckpointStore
import org.hack4impact.risedc.core.data.transit.TripStore
import org.hack4impact.risedc.transit.photos.PlacePhotoStore
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/**
 * Housekeeping once per app start (not per screen): nothing is kept longer than it should be.
 *
 * - A "Keep going" checkpoint older than [KEEP_GOING_FOR] is dropped: a trip from yesterday isn't resumed.
 * - Planned trips nothing points at are deleted (an app closed mid-trip, a plan left before it opened).
 * - Photo files no place or trip (cover or landmark) uses are deleted, and any camera file left behind.
 */
class TransitStartup(
    private val places: PlaceStore,
    private val photos: PlacePhotoStore,
    private val trips: TripStore,
    private val checkpoints: TripCheckpointStore,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val lock = Mutex()

    /** True once this app start's housekeeping is done; the app shows Home only after, so nothing races it. */
    var done = false
        private set

    suspend fun runOnce() = lock.withLock {
        if (done) return@withLock
        val at = now()
        val savedAt = checkpoints.savedAtMillis()
        if (checkpoints.get() != null && (savedAt == null || at - savedAt > KEEP_GOING_FOR.inWholeMilliseconds)) {
            checkpoints.clear()
        }
        trips.deletePlanned(keep = checkpoints.get()?.tripId)
        val trips = trips.observeAll().first()
        val used: Set<PhotoRef> = (
            places.observeAll().first().mapNotNull { it.photo } +
                trips.mapNotNull { it.coverPhoto } +
                trips.flatMap { trip -> trip.steps.mapNotNull { (it as? TripStep.Walk)?.photo } }
            ).toSet()
        photos.keepOnly(used)
        // Only now: cancelled part way (the screen went away), the next try does it all again.
        done = true
    }

    companion object {
        /** Long enough for a trip interrupted by a dead battery; short enough that it isn't tomorrow's. */
        val KEEP_GOING_FOR = 12.hours
    }
}
