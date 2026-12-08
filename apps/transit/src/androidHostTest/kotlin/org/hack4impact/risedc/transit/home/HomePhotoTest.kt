package org.hack4impact.risedc.transit.home

import com.russhwolf.settings.MapSettings
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.PlaceSource
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.RoutePlanner
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult
import org.hack4impact.risedc.transit.photos.PlacePhotoStore
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Adding a photo needs a real file, so this runs on the Android host only. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomePhotoTest {
    private val store = PlaceStore(MapSettings(), RiseJson)
    private val picked = PlatformFile("/tmp/picked.jpg")

    private class Photos(var answer: PhotoRef?) : PlacePhotoStore {
        override val canKeep = true
        val kept = mutableListOf<PlatformFile>()
        val temporary = mutableListOf<Boolean>()
        val deleted = mutableListOf<PhotoRef>()

        override suspend fun keep(picked: PlatformFile, temporary: Boolean): PhotoRef? = answer.also {
            kept += picked
            this.temporary += temporary
        }

        override suspend fun bytes(ref: PhotoRef): ByteArray? = null

        override suspend fun delete(ref: PhotoRef) {
            deleted += ref
        }

        override suspend fun keepOnly(used: Set<PhotoRef>) = Unit
    }

    private object NoLocation : LocationProvider {
        override fun locationUpdates() = emptyFlow<LocationResult>()

        override suspend fun currentLocation(): LocationResult = LocationResult.PermissionDenied
    }

    private fun home(photos: PlacePhotoStore) = HomeViewModel(
        PlaceSource(store, emptyList()),
        store,
        NoLocation,
        RoutePlanner { _, _ -> RouteSummaryResult.Ready(1, 1) },
        newId = { "id" },
        photos = photos,
    )

    @BeforeTest
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun aNewPhotoReplacesTheOldOneAndIsSavedWithASavedPlace() = runTest {
        val old = PhotoRef("place-photos/old.jpg")
        val new = PhotoRef("place-photos/new.jpg")
        val place = Place("saved", "Saved place", 38.9, -77.0, old)
        store.save(place)
        val photos = Photos(new)
        val vm = home(photos)
        vm.select(place)
        vm.addPhoto(picked)
        assertEquals(new, vm.state.first { it.selected?.photo == new }.selected?.photo)
        assertEquals(new, store.get("saved")?.photo)
        assertEquals(listOf(picked), photos.kept)
        assertEquals(listOf(old), photos.deleted)
    }

    @Test
    fun aPhotoThatCantBeKeptSaysSoAndChangesNothing() = runTest {
        val place = Place("saved", "Saved place", 38.9, -77.0)
        store.save(place)
        val vm = home(Photos(answer = null))
        vm.select(place)
        vm.addPhoto(picked)
        assertTrue(vm.state.first { it.photoFailed }.photoFailed)
        assertEquals(place, store.get("saved"))
    }

    @Test
    fun aCameraPhotosFileIsMarkedTemporaryAndAFailureOnlyShowsOnItsPlace() = runTest {
        val placeA = Place("a", "A", 38.9, -77.0)
        val placeB = Place("b", "B", 38.9, -77.0)
        store.save(placeA)
        store.save(placeB)
        val photos = Photos(answer = null)
        val vm = home(photos)
        vm.select(placeA)
        vm.addPhoto(picked, fromCamera = true)
        assertTrue(vm.state.first { it.photoFailed }.photoFailed)
        assertEquals(listOf(true), photos.temporary)
        // A failure for a place that's no longer open isn't shown on the next one.
        vm.select(placeB)
        assertEquals(false, vm.state.first { it.selected == placeB }.photoFailed)
    }
}
