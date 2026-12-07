package org.hack4impact.risedc.transit

import kotlinx.coroutines.flow.first
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.transit.GooglePositions
import org.hack4impact.risedc.core.data.transit.PlaceSearch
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
 * - Saved places' Google coordinates are refreshed or cleared (Google's 30-day limit).
 * - Photo files no place or trip uses are deleted.
 */
class TransitStartup(
    private val places: PlaceStore,
    private val search: PlaceSearch?,
    private val photos: PlacePhotoStore,
    private val trips: TripStore,
    private val checkpoints: TripCheckpointStore,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private var ran = false

    suspend fun runOnce() {
        if (ran) return
        ran = true
        val at = now()
        val savedAt = checkpoints.savedAtMillis()
        if (checkpoints.get() != null && (savedAt == null || at - savedAt > KEEP_GOING_FOR.inWholeMilliseconds)) {
            checkpoints.clear()
        }
        trips.deletePlanned(keep = checkpoints.get()?.tripId)
        GooglePositions.refreshSaved(places, search, at)
        val used: Set<PhotoRef> = (
            places.observeAll().first().mapNotNull { it.photo } +
                trips.observeAll().first().mapNotNull { it.coverPhoto }
            ).toSet()
        photos.keepOnly(used)
    }

    companion object {
        /** Long enough for a trip interrupted by a dead battery; short enough that it isn't tomorrow's. */
        val KEEP_GOING_FOR = 12.hours
    }
}
