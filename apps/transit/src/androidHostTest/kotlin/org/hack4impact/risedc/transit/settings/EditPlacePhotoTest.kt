package org.hack4impact.risedc.transit.settings

import com.russhwolf.settings.MapSettings
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.PlaceSuggestion
import org.hack4impact.risedc.transit.photos.PlacePhotoStore
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// A public place only (task 19): never anyone's home.
private val castle = PlaceSuggestion("castle", "Smithsonian Castle", "1000 Jefferson Dr SW", 38.8888, -77.026)

/** Adding a photo needs a real file, so this runs on the Android host only. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditPlacePhotoTest {
    private val store = PlaceStore(MapSettings(), RiseJson)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun edit(placeId: String? = null, photos: PlacePhotoStore) =
        EditPlaceViewModel(placeId = placeId, store = store, newId = { "new-id" }, photos = photos)

    @Test
    fun aPhotoIsRequiredWhereThisDeviceCanKeepOne() = runTest {
        val photos = FakePhotos(keeps = PhotoRef("place-photos/a.jpg"))
        val vm = edit(photos = photos)
        vm.setName("Lunch spot")
        vm.pickAddress(castle)
        assertFalse(vm.state.value.canSave)
        vm.addPhoto(PlatformFile("/tmp/picked.jpg"))
        assertEquals(PhotoRef("place-photos/a.jpg"), vm.state.first { it.photo != null }.photo)
        assertTrue(vm.state.value.canSave)
    }

    @Test
    fun replacedPhotosAreDeletedTheStoredOneOnlyOnSave() = runTest {
        val old = PhotoRef("place-photos/old.jpg")
        store.save(Place("saved", "Saved place", castle.lat, castle.lng, old))
        val photos = FakePhotos(keeps = PhotoRef("place-photos/a.jpg"))
        val vm = edit(placeId = "saved", photos = photos)
        vm.state.first { !it.loading }

        vm.addPhoto(PlatformFile("/tmp/a.jpg"))
        vm.state.first { it.photo == PhotoRef("place-photos/a.jpg") }
        photos.keeps = PhotoRef("place-photos/b.jpg")
        vm.addPhoto(PlatformFile("/tmp/b.jpg"))
        vm.state.first { it.photo == PhotoRef("place-photos/b.jpg") }
        // The one picked here and replaced goes at once; the stored one waits for Save.
        assertEquals(listOf(PhotoRef("place-photos/a.jpg")), photos.deleted.first { it.isNotEmpty() })

        vm.save()
        vm.state.first { it.saved }
        assertEquals(PhotoRef("place-photos/b.jpg"), store.get("saved")?.photo)
        assertEquals(old, photos.deleted.first { it.size == 2 }.last())
    }

    /** Keeps [keeps] for every pick; records deletions (they run off the test's thread: wait with [deleted]). */
    private class FakePhotos(var keeps: PhotoRef?) : PlacePhotoStore {
        override val canKeep = true
        val deleted = MutableStateFlow(emptyList<PhotoRef>())

        override suspend fun keep(picked: PlatformFile, temporary: Boolean): PhotoRef? = keeps

        override suspend fun bytes(ref: PhotoRef): ByteArray? = null

        override suspend fun delete(ref: PhotoRef) {
            deleted.update { it + ref }
        }

        override suspend fun keepOnly(used: Set<PhotoRef>) = Unit
    }
}
