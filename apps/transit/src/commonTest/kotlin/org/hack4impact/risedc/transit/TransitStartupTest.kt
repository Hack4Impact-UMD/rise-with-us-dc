package org.hack4impact.risedc.transit

import com.russhwolf.settings.MapSettings
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.TripCheckpoint
import org.hack4impact.risedc.core.data.transit.TripCheckpointStore
import org.hack4impact.risedc.core.data.transit.TripStore
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.transit.photos.PlacePhotoStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class TransitStartupTest {
    private val settings = MapSettings()
    private val places = PlaceStore(settings, RiseJson)
    private val trips = TripStore(settings, RiseJson)
    private var clockNow = Instant.fromEpochMilliseconds(0)
    private val clock = object : Clock {
        override fun now() = clockNow
    }
    private val checkpoints = TripCheckpointStore(settings, RiseJson, clock)

    private class Photos : PlacePhotoStore {
        override val canKeep = true
        var kept: Set<PhotoRef>? = null

        override suspend fun keep(picked: PlatformFile, temporary: Boolean): PhotoRef? = null

        override suspend fun bytes(ref: PhotoRef): ByteArray? = null

        override suspend fun delete(ref: PhotoRef) = Unit

        override suspend fun keepOnly(used: Set<PhotoRef>) {
            kept = used
        }
    }

    private fun planned(id: String, photo: PhotoRef? = null) = Trip(
        id,
        "Somewhere",
        listOf(TripStep.Walk(Maneuver.DEPART, 1, end = LatLng(38.9, -77.0))),
        TripSource.AD_HOC,
        photo,
    )

    private fun startup(photos: PlacePhotoStore, atMillis: Long) =
        TransitStartup(places, photos, trips, checkpoints, now = { atMillis })

    @Test
    fun onlyTheTripKeepGoingResumesIsKeptAndOnlyUsedPhotos() = runTest {
        trips.save(planned("left-behind"))
        trips.save(planned("in-progress", PhotoRef("place-photos/trip.jpg")))
        places.save(Place("p", "Place", 38.9, -77.0, PhotoRef("place-photos/place.jpg")))
        checkpoints.save(TripCheckpoint("in-progress", 1, Phase.WALK))
        val photos = Photos()
        startup(photos, atMillis = 1.hours.inWholeMilliseconds).runOnce()
        assertEquals(listOf("in-progress"), trips.observeAllIds())
        assertEquals(setOf(PhotoRef("place-photos/place.jpg"), PhotoRef("place-photos/trip.jpg")), photos.kept)
    }

    @Test
    fun aKeepGoingFromOverTwelveHoursAgoIsDroppedWithItsTrip() = runTest {
        trips.save(planned("yesterday"))
        checkpoints.save(TripCheckpoint("yesterday", 1, Phase.WALK))
        startup(Photos(), atMillis = 13.hours.inWholeMilliseconds).runOnce()
        assertNull(checkpoints.get())
        assertEquals(emptyList(), trips.observeAllIds())
    }

    @Test
    fun itRunsOncePerAppStart() = runTest {
        val photos = Photos()
        val startup = startup(photos, atMillis = 0)
        startup.runOnce()
        photos.kept = null
        startup.runOnce()
        assertNull(photos.kept)
    }

    private suspend fun TripStore.observeAllIds() = observeAll().first().map { it.id }

    @Test
    fun aSavedTripsLandmarkPhotosAreKept() = runTest {
        val landmark = PhotoRef("place-photos/landmark.jpg")
        val saved = Trip(
            "saved",
            "Saved",
            listOf(TripStep.Walk(Maneuver.DEPART, 1, landmark, end = LatLng(38.9, -77.0))),
            TripSource.SAVED,
        )
        trips.save(saved)
        val photos = Photos()
        startup(photos, atMillis = 0).runOnce()
        assertEquals(setOf(landmark), photos.kept)
    }
}
