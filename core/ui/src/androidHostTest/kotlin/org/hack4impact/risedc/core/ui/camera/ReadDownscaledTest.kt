package org.hack4impact.risedc.core.ui.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The shared camera's resize, with real decoding (Robolectric's native graphics) on synthetic pictures only. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
@Suppress("MagicNumber")
class ReadDownscaledTest {
    private val files = mutableListOf<File>()

    @AfterTest
    fun cleanUp() {
        files.forEach { it.delete() }
    }

    /** A noise picture, so the JPEG can't compress much: a 4000x3000 one is well over 10 MB at quality 100. */
    private fun noiseJpeg(width: Int, height: Int): File {
        val random = Random(seed = 7)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val row = IntArray(width)
        for (y in 0 until height) {
            for (x in 0 until width) row[x] = random.nextInt() or OPAQUE
            bitmap.setPixels(row, 0, width, 0, y, width, 1)
        }
        val bytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 100, out)
            out.toByteArray()
        }
        bitmap.recycle()
        return File.createTempFile("synthetic", ".jpg").also {
            it.writeBytes(bytes)
            files += it
        }
    }

    @Test
    fun aPhotoOverTenMegabytesComesOutUnderOneMegabyteAndAtMost1024Px() = runTest {
        val big = noiseJpeg(4000, 3000)
        assertTrue(big.length() > 10L * 1024 * 1024, "the synthetic photo is ${big.length()} bytes")

        val out = assertNotNull(PlatformFile(big).readDownscaled(deleteAfter = false))

        assertTrue(out.size < 1024 * 1024, "came out at ${out.size} bytes")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(out, 0, out.size, bounds)
        assertEquals(1024, maxOf(bounds.outWidth, bounds.outHeight))
    }

    @Test
    fun deleteAfterFalseLeavesTheFileAndTrueDeletesIt() = runTest {
        val picked = noiseJpeg(200, 100)
        assertNotNull(PlatformFile(picked).readDownscaled(deleteAfter = false))
        assertTrue(picked.exists())

        assertNotNull(PlatformFile(picked).readDownscaled(deleteAfter = true))
        assertFalse(picked.exists())
    }

    @Test
    fun somethingThatIsntAPictureIsNullAndStillDeletedWhenAsked() = runTest {
        val junk = File.createTempFile("junk", ".jpg").also {
            it.writeBytes(ByteArray(64) { index -> index.toByte() })
            files += it
        }
        assertNull(PlatformFile(junk).readDownscaled(deleteAfter = false))
        assertTrue(junk.exists())
        assertNull(PlatformFile(junk).readDownscaled(deleteAfter = true))
        assertFalse(junk.exists())
    }

    @Test
    fun noSizeToShrinkToIsNullNotAHang() = runTest {
        val picture = noiseJpeg(200, 100)
        assertNull(downscaled(picture.readBytes(), maxSide = 0))
        assertNull(downscaled(picture.readBytes(), maxSide = -1))
        assertNull(PlatformFile(picture).readDownscaled(maxSide = 0, deleteAfter = true))
        assertFalse(picture.exists())
    }

    @Test
    fun aSmallMaxSideShrinksThePictureKeepingItsShape() = runTest {
        val bytes = noiseJpeg(400, 200).readBytes()
        val out = assertNotNull(downscaled(bytes, maxSide = 100))
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(out, 0, out.size, bounds)
        assertEquals(100 to 50, bounds.outWidth to bounds.outHeight)
    }

    private companion object {
        const val OPAQUE = 0xFF shl 24
    }
}
