package org.hack4impact.risedc.transit.photos

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Which picked files [FilePlacePhotoStore.keep] deletes. The bytes here are synthetic and not a picture, so nothing
 * is kept; what matters is what happens to the original. Robolectric, for FileKit's real Android file handling.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FilePlacePhotoStoreTest {
    private val original = File.createTempFile("picked", ".jpg").apply { writeBytes(ByteArray(32) { it.toByte() }) }

    @AfterTest
    fun cleanUp() {
        original.delete()
    }

    @Test
    fun aGalleryPickIsNeverDeleted() = runTest {
        FilePlacePhotoStore.keep(PlatformFile(original), temporary = false)
        assertTrue(original.exists())
    }

    @Test
    fun theCamerasOwnFileIsDeleted() = runTest {
        FilePlacePhotoStore.keep(PlatformFile(original), temporary = true)
        assertFalse(original.exists())
    }
}
